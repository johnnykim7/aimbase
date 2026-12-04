package com.platform.tenant;

import java.util.regex.Pattern;

/**
 * CR-217 BIZ-322: 테넌트 ID 형식.
 *
 * <p>테넌트 DB 이름은 {@code aimbase_<ID>} 이고 만들기와 삭제 때 SQL 에 붙는다. 형식을 막아야 이름이 PostgreSQL 한계(63바이트)
 * 안에 들고 따옴표를 깨지 못한다. 플랫폼 창구는 이미 있는 대문자, 하이픈 ID 를 받아야 해서 회사 준비 창구보다 넓다.</p>
 */
public final class TenantIdFormat {

    private static final Pattern APP_PREPARE = Pattern.compile("^[a-z][a-z0-9_]{2,49}$");
    private static final Pattern PLATFORM = Pattern.compile("^[A-Za-z][A-Za-z0-9_-]{2,49}$");

    private TenantIdFormat() {}

    /** 회사 준비 창구와 실행기 회사 계정 폴더 이름. */
    public static boolean isAppPrepareId(String id) {
        return id != null && APP_PREPARE.matcher(id).matches();
    }

    /** 플랫폼 창구. */
    public static boolean isPlatformId(String id) {
        return id != null && PLATFORM.matcher(id).matches();
    }
}
