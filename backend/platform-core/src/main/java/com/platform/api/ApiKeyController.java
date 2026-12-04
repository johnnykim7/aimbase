package com.platform.api;

import com.platform.auth.ApiKeyIssuer;
import com.platform.auth.AppPrepareKeys;
import com.platform.auth.UserPrincipal;
import com.platform.domain.master.ApiKeyEntity;
import com.platform.repository.master.ApiKeyRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/v1/platform/api-keys")
@Tag(name = "Platform API Keys", description = "시스템 API Key 관리 — Master DB (CR-025)")
public class ApiKeyController {

    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyIssuer apiKeyIssuer;

    public ApiKeyController(ApiKeyRepository apiKeyRepository, ApiKeyIssuer apiKeyIssuer) {
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyIssuer = apiKeyIssuer;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "API Key 생성 (테넌트 바인딩)")
    public ApiResponse<Map<String, Object>> create(
            @Valid @RequestBody CreateApiKeyRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {

        // CR-217 BIZ-321: 회사 준비 키는 테넌트가 없어야 한다. 테넌트가 있으면 그 테넌트 키가 소비앱 전체를 다루게 된다.
        if (AppPrepareKeys.isPrepareScope(request.scope())
                && request.tenantId() != null && !request.tenantId().isBlank()) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "tenant_prepare_key_has_tenant");
        }
        ApiKeyIssuer.Issued issued = apiKeyIssuer.issue(request.name(), request.domainApp(), request.tenantId(),
                request.scope(), request.expiresAt(), principal != null ? principal.getEmail() : null);
        ApiKeyEntity entity = issued.entity();
        String rawKey = issued.rawKey();
        String prefix = entity.getKeyPrefix();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entity.getId());
        result.put("name", entity.getName());
        result.put("apiKey", rawKey);
        result.put("keyPrefix", prefix);
        result.put("tenantId", entity.getTenantId());
        result.put("domainApp", entity.getDomainApp());
        result.put("scope", entity.getScope());
        result.put("expiresAt", entity.getExpiresAt());
        result.put("createdAt", entity.getCreatedAt());
        result.put("note", "이 키는 다시 조회할 수 없습니다. 안전한 곳에 저장하세요.");

        return ApiResponse.ok(result);
    }

    @GetMapping
    @Operation(summary = "API Key 목록 조회")
    public ApiResponse<List<Map<String, Object>>> list(
            @RequestParam(required = false) String tenantId) {
        List<ApiKeyEntity> keys = tenantId != null
                ? apiKeyRepository.findAllByTenantIdAndIsActiveTrueOrderByCreatedAtDesc(tenantId)
                : apiKeyRepository.findAllByIsActiveTrueOrderByCreatedAtDesc();
        List<Map<String, Object>> result = keys.stream().map(this::toListItem).toList();
        return ApiResponse.ok(result);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "API Key 폐기")
    public void revoke(@PathVariable String id) {
        ApiKeyEntity entity = apiKeyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "API Key not found: " + id));
        entity.setActive(false);
        apiKeyRepository.save(entity);
    }

    @PostMapping("/{id}/regenerate")
    @Operation(summary = "API Key 재발급")
    public ApiResponse<Map<String, Object>> regenerate(
            @PathVariable String id,
            @AuthenticationPrincipal UserPrincipal principal) {

        ApiKeyEntity entity = apiKeyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "API Key not found: " + id));

        // 기존 키 폐기
        entity.setActive(false);
        apiKeyRepository.save(entity);

        // 동일 설정으로 새 키 발급
        ApiKeyIssuer.Issued issued = apiKeyIssuer.issue(entity.getName(), entity.getDomainApp(), entity.getTenantId(),
                entity.getScope(), entity.getExpiresAt(), principal != null ? principal.getEmail() : null);
        ApiKeyEntity newEntity = issued.entity();
        String rawKey = issued.rawKey();
        String prefix = newEntity.getKeyPrefix();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", newEntity.getId());
        result.put("name", newEntity.getName());
        result.put("apiKey", rawKey);
        result.put("keyPrefix", prefix);
        result.put("tenantId", newEntity.getTenantId());
        result.put("domainApp", newEntity.getDomainApp());
        result.put("scope", newEntity.getScope());
        result.put("expiresAt", newEntity.getExpiresAt());
        result.put("createdAt", newEntity.getCreatedAt());
        result.put("note", "이 키는 다시 조회할 수 없습니다. 안전한 곳에 저장하세요.");

        return ApiResponse.ok(result);
    }

    private Map<String, Object> toListItem(ApiKeyEntity k) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", k.getId());
        map.put("name", k.getName());
        map.put("keyPrefix", k.getKeyPrefix());
        map.put("tenantId", k.getTenantId());
        map.put("domainApp", k.getDomainApp());
        map.put("scope", k.getScope());
        map.put("lastUsedAt", k.getLastUsedAt());
        map.put("expiresAt", k.getExpiresAt());
        map.put("isActive", k.isActive());
        map.put("createdBy", k.getCreatedBy());
        map.put("createdAt", k.getCreatedAt());
        return map;
    }

    public record CreateApiKeyRequest(
            @NotBlank String name,
            @NotBlank String domainApp,
            String tenantId,
            Map<String, Object> scope,
            OffsetDateTime expiresAt
    ) {}
}
