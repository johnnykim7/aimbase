package com.platform.auth;

import com.platform.domain.master.ApiKeyEntity;

import java.util.Map;

/**
 * CR-217 BIZ-321: 소비앱 회사 준비 키.
 *
 * <p>테넌트가 없고 {@code scope.tenant_prepare=true} 인 API 키다. 이 키의 주체는 역할 {@link #ROLE} 이고
 * 권한 맵의 {@link #PERMISSION_DOMAIN_APP} 에 키의 소비앱을 싣는다. 회사 준비 창구({@link #PATH_PREFIX}) 밖은 부르지 못한다.</p>
 */
public final class AppPrepareKeys {

    public static final String SCOPE_KEY = "tenant_prepare";
    public static final String ROLE = "app_prepare";
    public static final String PERMISSION_DOMAIN_APP = "domain_app";
    public static final String PATH_PREFIX = "/api/v1/app-tenants";

    private AppPrepareKeys() {}

    public static boolean isPrepareScope(Map<String, Object> scope) {
        if (scope == null) return false;
        Object v = scope.get(SCOPE_KEY);
        return Boolean.TRUE.equals(v) || "true".equalsIgnoreCase(String.valueOf(v));
    }

    public static boolean isPrepareKey(ApiKeyEntity key) {
        return key != null && key.getTenantId() == null && isPrepareScope(key.getScope());
    }

    /** 요청 경로가 회사 준비 창구인가. */
    public static boolean isPreparePath(String path) {
        return path != null && (path.equals(PATH_PREFIX) || path.startsWith(PATH_PREFIX + "/"));
    }

    /** 회사 준비 키 주체의 소비앱. 회사 준비 키가 아니면 null. */
    public static String domainAppOf(UserPrincipal principal) {
        if (principal == null || !ROLE.equals(principal.getRole())) return null;
        Object v = principal.getPermissions().get(PERMISSION_DOMAIN_APP);
        return v != null ? v.toString() : null;
    }
}
