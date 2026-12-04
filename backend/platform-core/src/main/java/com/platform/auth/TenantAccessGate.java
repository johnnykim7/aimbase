package com.platform.auth;

import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.TenantRepository;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * CR-217 BIZ-323: 테넌트에 묶인 자격(API 키, 공용 실행기 도구 토큰)으로 온 요청을 인증 단계에서 끊는다.
 *
 * <p>정지하면 테넌트 DB 연결을 캐시에서 빼므로, 걸러내지 않으면 요청이 테넌트 DB 를 찾다 {@code Unknown tenant} 로 실패한다.
 * 그 실패는 정지와 구분되지 않아 소비앱이 다시 시도할지 판단하지 못한다.</p>
 */
public final class TenantAccessGate {

    public static final String SUSPENDED = "tenant_suspended";
    public static final String UNKNOWN = "tenant_not_found";

    private TenantAccessGate() {}

    /** 거절 사유. 통과면 null. */
    public record Rejection(int status, String message) {}

    public static Rejection check(TenantRepository tenants, String tenantId) {
        if (tenantId == null) return null;
        TenantEntity tenant = tenants.findById(tenantId).orElse(null);
        if (tenant == null) {
            return new Rejection(HttpServletResponse.SC_UNAUTHORIZED, UNKNOWN);
        }
        if (!"active".equals(tenant.getStatus())) {
            return new Rejection(HttpServletResponse.SC_FORBIDDEN, SUSPENDED);
        }
        return null;
    }

    public static void write(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"status\":\"ERROR\",\"message\":\"" + message + "\"}");
    }
}
