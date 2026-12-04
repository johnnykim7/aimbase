package com.platform.auth;

import java.util.Locale;
import java.util.Set;

/**
 * 플랫폼이 정하는 역할 이름.
 * 회사 사용자 토큰의 역할은 그 회사가 정한 역할 번호라, 같은 이름을 회사 역할로 만들면 플랫폼 역할을 흉내 낸다(CR-220 BIZ-327).
 * 권한은 역할 이름을 대문자로 바꿔 만들므로 대소문자를 가리지 않고 본다.
 */
public final class PlatformRoles {

    public static final String SUPER_ADMIN = "super_admin";

    private static final Set<String> RESERVED = Set.of(SUPER_ADMIN, AppPrepareKeys.ROLE);

    private PlatformRoles() {}

    public static boolean isReserved(String roleId) {
        return roleId != null && RESERVED.contains(roleId.toLowerCase(Locale.ROOT));
    }
}
