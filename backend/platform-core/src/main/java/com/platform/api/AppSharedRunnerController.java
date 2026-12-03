package com.platform.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.platform.auth.UserPrincipal;
import com.platform.sharedrunner.SharedRunnerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * CR-217 PRD-676: 소비앱 공용 실행기 지정. 플랫폼 관리자만 부른다(/api/v1/platform/**). 실행기 키는 응답에 싣지 않는다.
 */
@RestController
@RequestMapping("/api/v1/platform/app-shared-runners")
@Tag(name = "App Shared Runners", description = "소비앱 공용 실행기 지정 (CR-217)")
public class AppSharedRunnerController {

    private final SharedRunnerService service;

    public AppSharedRunnerController(SharedRunnerService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "공용 실행기 지정 목록")
    public ApiResponse<List<Map<String, Object>>> list() {
        return ApiResponse.ok(service.list());
    }

    @PutMapping("/{domainApp}/{agentName}")
    @Operation(summary = "공용 실행기 지정을 만들거나 바꾼다")
    public ApiResponse<Map<String, Object>> put(@PathVariable String domainApp, @PathVariable String agentName,
                                                @RequestBody PutRequest request,
                                                @AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(service.put(domainApp, agentName, request.hostTenantId(), request.runnerApiKey(),
                principal != null ? principal.getId() : null));
    }

    @DeleteMapping("/{domainApp}/{agentName}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "공용 실행기 지정을 지운다")
    public void delete(@PathVariable String domainApp, @PathVariable String agentName,
                       @AuthenticationPrincipal UserPrincipal principal) {
        service.delete(domainApp, agentName, principal != null ? principal.getId() : null);
    }

    public record PutRequest(
            @JsonProperty("host_tenant_id") String hostTenantId,
            @JsonProperty("runner_api_key") String runnerApiKey) {}
}
