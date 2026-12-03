package com.platform.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.platform.apptenant.AppTenantService;
import com.platform.auth.AppPrepareKeys;
import com.platform.auth.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * CR-217 PRD-675: 소비앱 회사 준비 창구. 회사 준비 키(BIZ-321)만 부른다. Master DB 만 본다(BIZ-024).
 */
@RestController
@RequestMapping(AppPrepareKeys.PATH_PREFIX)
@Tag(name = "App Tenants", description = "소비앱 회사 준비 창구 (CR-217)")
public class AppTenantController {

    private final AppTenantService service;

    public AppTenantController(AppTenantService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "회사 테넌트 만들기. 같은 소비앱에 이미 있으면 200 created=false")
    public ResponseEntity<ApiResponse<Map<String, Object>>> create(@RequestBody CreateRequest request,
                                                                   @AuthenticationPrincipal UserPrincipal principal) {
        AppTenantService.Created created = service.create(app(principal), request.tenantId(), request.name(),
                request.plan(), actor(principal));
        Map<String, Object> body = new java.util.LinkedHashMap<>(created.tenant());
        body.put("created", created.created());
        return ResponseEntity.status(created.created() ? HttpStatus.CREATED : HttpStatus.OK).body(ApiResponse.ok(body));
    }

    @GetMapping
    @Operation(summary = "이 소비앱의 회사 테넌트 목록")
    public ApiResponse<List<Map<String, Object>>> list(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.list(app(principal)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "회사 테넌트 하나")
    public ApiResponse<Map<String, Object>> get(@PathVariable String id,
                                                @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.get(app(principal), id));
    }

    @PostMapping("/{id}/suspend")
    @Operation(summary = "회사 테넌트 정지")
    public ApiResponse<Map<String, Object>> suspend(@PathVariable String id,
                                                    @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.suspend(app(principal), id, actor(principal)));
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "회사 테넌트 다시 사용")
    public ApiResponse<Map<String, Object>> activate(@PathVariable String id,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.activate(app(principal), id, actor(principal)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "회사 테넌트 삭제(테넌트 DB, 키, 실행기 회사 계정 폴더)")
    public void delete(@PathVariable String id, @AuthenticationPrincipal UserPrincipal principal) {
        service.delete(app(principal), id, actor(principal));
    }

    @PostMapping("/{id}/api-keys")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "회사 테넌트 키 발급. 원문은 이 응답에서 한 번만")
    public ApiResponse<Map<String, Object>> issueKey(@PathVariable String id, @RequestBody KeyRequest request,
                                                     @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.issueKey(app(principal), id, request.name(), request.expiresAt(), actor(principal)));
    }

    @GetMapping("/{id}/api-keys")
    @Operation(summary = "회사 테넌트 키 목록(원문 없음)")
    public ApiResponse<List<Map<String, Object>>> listKeys(@PathVariable String id,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.listKeys(app(principal), id));
    }

    @DeleteMapping("/{id}/api-keys/{keyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "회사 테넌트 키 폐기")
    public void revokeKey(@PathVariable String id, @PathVariable String keyId,
                          @AuthenticationPrincipal UserPrincipal principal) {
        service.revokeKey(app(principal), id, keyId, actor(principal));
    }

    @GetMapping("/{id}/usage")
    @Operation(summary = "회사 테넌트 월별 토큰 사용량과 워크플로우 실행, 실패 수")
    public ApiResponse<Map<String, Object>> usage(@PathVariable String id,
                                                  @RequestParam(required = false) String from,
                                                  @RequestParam(required = false) String to,
                                                  @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.usage(app(principal), id, from, to));
    }

    private static String app(UserPrincipal principal) {
        String domainApp = AppPrepareKeys.domainAppOf(principal);
        if (domainApp == null || domainApp.isBlank()) {
            throw new ErrorCodeException(HttpStatus.FORBIDDEN, "tenant_prepare_forbidden");
        }
        return domainApp;
    }

    private static String actor(UserPrincipal principal) {
        return principal != null ? principal.getId() : null;
    }

    public record CreateRequest(
            @JsonProperty("tenant_id") String tenantId,
            String name,
            String plan) {}

    public record KeyRequest(
            String name,
            @JsonProperty("expires_at") OffsetDateTime expiresAt) {}
}
