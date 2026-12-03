package com.platform.companydb;

import com.platform.domain.ConnectionEntity;

import java.util.Map;
import java.util.Objects;

/**
 * CR-215: 회사 시스템 DB 연결(type DATABASE)의 config 다섯 칸(BIZ-316).
 *
 * <p>비밀번호는 이 값으로만 옮기고 로그와 응답에 싣지 않는다. {@link #toString()} 도 가린다.
 */
public record CompanyDbConfig(String host, int port, String database, String username, String password) {

    public static final String TYPE = "DATABASE";
    public static final String ADAPTER = "postgresql";
    public static final String PASSWORD = "password";
    static final String HOST = "host";
    static final String PORT = "port";
    static final String DATABASE = "database";
    static final String USERNAME = "username";

    public static final String MISSING_FIELDS = "회사 시스템 DB 연결은 host, port, database, username, password 가 "
            + "모두 필요하고 port 는 1 에서 65535 사이의 정수여야 합니다";
    public static final String PASSWORD_REQUIRED_FOR_NEW_TARGET = "host, port, database, username 중 하나를 바꾸면 "
            + "새 비밀번호가 필요합니다";

    public static boolean isCompanyDb(ConnectionEntity connection) {
        return connection != null && TYPE.equals(connection.getType());
    }

    /** 생성과 수정 요청의 검사. 틀리면 사람이 읽을 이유를 담아 던진다. */
    public static CompanyDbConfig parse(String adapter, Map<String, Object> config) {
        if (!ADAPTER.equals(adapter)) {
            throw new InvalidCompanyDbConfig("회사 시스템 DB 연결의 어댑터는 postgresql 만 받습니다");
        }
        String host = text(config, HOST);
        String database = text(config, DATABASE);
        String username = text(config, USERNAME);
        String password = text(config, PASSWORD);
        Integer port = port(config == null ? null : config.get(PORT));
        if (host == null || database == null || username == null || password == null || port == null) {
            throw new InvalidCompanyDbConfig(MISSING_FIELDS);
        }
        return new CompanyDbConfig(host, port, database, username, password);
    }

    /** 저장된 연결에서 읽는다. 저장값은 생성 때 검사를 거쳤다. */
    public static CompanyDbConfig of(ConnectionEntity connection) {
        return parse(connection.getAdapter(), connection.getConfig());
    }

    /** 비밀번호를 빼고 접속 대상이 같은지. 다르면 수정 요청에 새 비밀번호가 있어야 한다. */
    public static boolean sameTarget(Map<String, Object> a, Map<String, Object> b) {
        return Objects.equals(text(a, HOST), text(b, HOST))
                && Objects.equals(port(a == null ? null : a.get(PORT)), port(b == null ? null : b.get(PORT)))
                && Objects.equals(text(a, DATABASE), text(b, DATABASE))
                && Objects.equals(text(a, USERNAME), text(b, USERNAME));
    }

    public String jdbcUrl() {
        return "jdbc:postgresql://" + host + ":" + port + "/" + database;
    }

    /** DB 오류 글에 비밀번호가 섞여 나오는 경우를 가린다. */
    public String redact(String message) {
        if (message == null || password.isEmpty()) return message;
        return message.replace(password, "***");
    }

    @Override
    public String toString() {
        return "CompanyDbConfig[" + username + "@" + host + ":" + port + "/" + database + "]";
    }

    private static String text(Map<String, Object> config, String key) {
        if (config == null || !(config.get(key) instanceof String s) || s.isBlank()) return null;
        return s.trim();
    }

    private static Integer port(Object value) {
        long n;
        if (value instanceof Integer || value instanceof Long || value instanceof Short) {
            n = ((Number) value).longValue();
        } else if (value instanceof String s && s.trim().matches("\\d{1,5}")) {
            n = Long.parseLong(s.trim());
        } else {
            return null;
        }
        return n >= 1 && n <= 65535 ? (int) n : null;
    }

    public static class InvalidCompanyDbConfig extends IllegalArgumentException {
        public InvalidCompanyDbConfig(String message) {
            super(message);
        }
    }
}
