package com.platform.companydb;

import java.sql.SQLException;

/**
 * CR-241: 회사 시스템 DB 연결 시험의 실패 구분(BIZ-317). 응답 {@code reason_code} 에 이름 그대로 싣는다.
 *
 * <p>bp-office 가 이 이름으로 화면과 알림 문구를 고른다(계약 v1.1). 이름을 바꾸거나 빼면 계약 판을 올린다.
 */
public enum CompanyDbTestReasonCode {
    CONFIG_INVALID,
    UNREACHABLE,
    AUTH_FAILED,
    DB_NOT_FOUND,
    NO_CONNECT_PRIVILEGE,
    PRIVILEGE_CHECK_FAILED,
    WRITABLE,
    UNKNOWN;

    /** SQLState 분류 08(connection exception). 드라이버는 거절, 시한 초과, 주소 못 찾음을 모두 08001 로 준다. */
    private static final String CONNECTION_EXCEPTION_CLASS = "08";
    /** SQLState 분류 28(invalid authorization specification). 틀린 비밀번호 28P01, 로그인 불가 계정 28000. */
    private static final String INVALID_AUTHORIZATION_CLASS = "28";
    private static final String INVALID_CATALOG_NAME = "3D000";
    private static final String INSUFFICIENT_PRIVILEGE = "42501";

    /**
     * 접속에서 {@code SELECT 1} 까지의 실패를 가른다. 42501 은 이 단계에서는 DB 의 CONNECT 권한이 없을 때만 난다.
     * 같은 분류 안에서 드라이버나 서버 판에 따라 번호가 달라도 같은 구분이 되도록 08, 28 은 앞 두 글자로 본다.
     */
    static CompanyDbTestReasonCode ofConnectFailure(SQLException e) {
        String state = e.getSQLState();
        if (state == null) return UNKNOWN;
        if (state.startsWith(CONNECTION_EXCEPTION_CLASS)) return UNREACHABLE;
        if (state.startsWith(INVALID_AUTHORIZATION_CLASS)) return AUTH_FAILED;
        if (INVALID_CATALOG_NAME.equals(state)) return DB_NOT_FOUND;
        if (INSUFFICIENT_PRIVILEGE.equals(state)) return NO_CONNECT_PRIVILEGE;
        return UNKNOWN;
    }
}
