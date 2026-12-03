package com.platform.api;

import com.platform.action.AdapterRegistry;
import com.platform.action.model.HealthStatus;
import com.platform.companydb.CompanyDbConfig;
import com.platform.companydb.CompanyDbConnectionTester;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.ConnectionManagementService;
import com.platform.repository.ConnectionRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/connections")
@Tag(name = "Connections", description = "외부 시스템 연결 관리")
public class ConnectionController {

    private final ConnectionRepository connectionRepository;
    private final AdapterRegistry adapterRegistry;
    private final ConnectionAdapterFactory connectionAdapterFactory;
    private final ConnectionManagementService connectionManagementService;
    private final CompanyDbConnectionTester companyDbTester;

    public ConnectionController(ConnectionRepository connectionRepository,
                                 AdapterRegistry adapterRegistry,
                                 ConnectionAdapterFactory connectionAdapterFactory,
                                 ConnectionManagementService connectionManagementService,
                                 CompanyDbConnectionTester companyDbTester) {
        this.connectionRepository = connectionRepository;
        this.adapterRegistry = adapterRegistry;
        this.connectionAdapterFactory = connectionAdapterFactory;
        this.connectionManagementService = connectionManagementService;
        this.companyDbTester = companyDbTester;
    }

    @GetMapping
    @Operation(summary = "연결 목록 조회")
    public ApiResponse<?> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String type
    ) {
        var pageable = PageRequest.of(page, size);
        if (type != null) {
            return ApiResponse.ok(connectionRepository.findByType(type).stream()
                    .map(ConnectionSecretMasker::masked)
                    .toList());
        }
        return ApiResponse.page(connectionRepository.findAll(pageable).map(ConnectionSecretMasker::masked));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "연결 생성")
    public ApiResponse<ConnectionEntity> create(@Valid @RequestBody ConnectionRequest request) {
        connectionManagementService.checkTenantCanModifyConnections();
        if (CompanyDbConfig.TYPE.equals(request.type())) {
            // CR-215 BIZ-316: 가린 값은 저장된 비밀번호를 쓰라는 뜻이라, 저장된 것이 없는 생성에서는 빠진 것과 같다
            if (ConnectionSecretMasker.isMasked(request.config())) {
                throw new CompanyDbConfig.InvalidCompanyDbConfig(CompanyDbConfig.MISSING_FIELDS);
            }
            CompanyDbConfig.parse(request.adapter(), request.config());
        }
        ConnectionEntity entity = new ConnectionEntity();
        entity.setId(request.id() != null && !request.id().isBlank()
                ? request.id()
                : java.util.UUID.randomUUID().toString());
        entity.setName(request.name());
        entity.setAdapter(request.adapter());
        entity.setType(request.type());
        entity.setConfig(request.config());
        entity.setStatus("disconnected");
        return ApiResponse.ok(ConnectionSecretMasker.masked(connectionRepository.save(entity)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "연결 상세 조회")
    public ApiResponse<ConnectionEntity> get(@PathVariable String id) {
        return connectionRepository.findById(id)
                .map(ConnectionSecretMasker::masked)
                .map(ApiResponse::ok)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connection not found: " + id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "연결 수정")
    public ApiResponse<ConnectionEntity> update(@PathVariable String id,
                                                  @Valid @RequestBody ConnectionRequest request) {
        connectionManagementService.checkTenantCanModifyConnections();
        ConnectionEntity entity = connectionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connection not found: " + id));
        entity.setName(request.name());
        entity.setConfig(CompanyDbConfig.isCompanyDb(entity)
                ? companyDbConfigForUpdate(entity, request.config())
                : ConnectionSecretMasker.keepStoredAuthValue(request.config(), entity.getConfig()));
        connectionAdapterFactory.evict(id);  // API Key 변경 시 캐시 무효화
        return ApiResponse.ok(ConnectionSecretMasker.masked(connectionRepository.save(entity)));
    }

    /**
     * CR-215 BIZ-316: 비밀번호가 없거나 가린 값이면 저장된 비밀번호를 쓴다. 접속 대상(host, port, database,
     * username)을 바꾸면서 새 비밀번호를 주지 않으면 거절한다. 저장된 비밀번호가 다른 대상으로 가지 않게 한다.
     */
    private static Map<String, Object> companyDbConfigForUpdate(ConnectionEntity entity, Map<String, Object> incoming) {
        boolean newPassword = ConnectionSecretMasker.hasNewPassword(incoming);
        Map<String, Object> config = newPassword
                ? incoming
                : ConnectionSecretMasker.withStoredPassword(incoming, entity.getConfig());
        CompanyDbConfig.parse(entity.getAdapter(), config);
        if (!newPassword && !CompanyDbConfig.sameTarget(incoming, entity.getConfig())) {
            throw new CompanyDbConfig.InvalidCompanyDbConfig(CompanyDbConfig.PASSWORD_REQUIRED_FOR_NEW_TARGET);
        }
        return config;
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "연결 삭제")
    public void delete(@PathVariable String id) {
        connectionManagementService.checkTenantCanModifyConnections();
        connectionRepository.deleteById(id);
    }

    @PostMapping("/{id}/test")
    @Operation(summary = "연결 테스트")
    public ApiResponse<Map<String, Object>> test(@PathVariable String id) {
        ConnectionEntity entity = connectionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connection not found: " + id));

        try {
            if (CompanyDbConfig.isCompanyDb(entity)) {
                // CR-215 BIZ-317: 접속 실패와 쓰기 권한도 HTTP 200 결과로 돌려준다(bp-office 계약 v1 5-4)
                CompanyDbConnectionTester.Result result = companyDbTester.test(entity);
                entity.setStatus(result.ok() ? "connected" : "error");
                connectionRepository.save(entity);
                return ApiResponse.ok(result.toResponse());
            }
            HealthStatus health;
            if ("llm".equals(entity.getType())) {
                // CR-008: LLM 연결은 실제 API 호출로 검증
                health = connectionAdapterFactory.ping(id);
            } else if ("write".equals(entity.getType()) && adapterRegistry.hasWriteAdapter(entity.getAdapter())) {
                health = adapterRegistry.getWriteAdapter(entity.getAdapter()).healthCheck();
            } else if ("notify".equals(entity.getType()) && adapterRegistry.hasNotifyAdapter(entity.getAdapter())) {
                health = adapterRegistry.getNotifyAdapter(entity.getAdapter()).healthCheck();
            } else {
                health = new HealthStatus(true, 0);
            }
            entity.setStatus(health.ok() ? "connected" : "error");
            connectionRepository.save(entity);
            return ApiResponse.ok(Map.of("ok", health.ok(), "latencyMs", health.latencyMs()));
        } catch (Exception e) {
            entity.setStatus("error");
            connectionRepository.save(entity);
            return ApiResponse.error(e.getMessage());
        }
    }

    public record ConnectionRequest(
            String id,
            @NotBlank String name,
            @NotBlank String adapter,
            @NotBlank String type,
            Map<String, Object> config
    ) {}
}
