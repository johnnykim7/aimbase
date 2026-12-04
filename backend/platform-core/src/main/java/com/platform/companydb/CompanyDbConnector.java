package com.platform.companydb;

import com.platform.config.PlatformSettingsService;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/**
 * CR-215: 회사 시스템 DB 에 그 연결 계정으로 접속한다. 호출마다 새로 열고 닫는다.
 *
 * <p>모아 두는 접속이 없어 연결 수정 뒤 비울 것이 없고, 비밀번호가 메모리에 오래 남지 않는다.
 */
@Component
public class CompanyDbConnector {

    public static final String CONNECT_TIMEOUT_KEY = "company-db.connect-timeout-seconds";
    public static final String QUERY_TIMEOUT_KEY = "company-db.query-timeout-seconds";
    public static final String MAX_ROWS_KEY = "company-db.max-rows";
    public static final String MAX_LISTED_WRITE_PRIVILEGES_KEY = "company-db.max-listed-write-privileges";
    static final int DEFAULT_CONNECT_TIMEOUT_SECONDS = 5;
    static final int DEFAULT_QUERY_TIMEOUT_SECONDS = 30;
    static final int DEFAULT_MAX_ROWS = 500;
    static final int DEFAULT_MAX_LISTED_WRITE_PRIVILEGES = 20;
    /** 회사 DB 쪽 pg_stat_activity 에서 Aimbase 접속을 알아보게 한다. */
    static final String APPLICATION_NAME = "aimbase-company-db";
    /** 문장 시한이 DB 에서 먼저 끊기도록 소켓 시한은 그보다 넉넉히 둔다. */
    private static final int SOCKET_GRACE_SECONDS = 10;

    private final PlatformSettingsService settings;

    public CompanyDbConnector(PlatformSettingsService settings) {
        this.settings = settings;
    }

    public Connection open(CompanyDbConfig config) throws SQLException {
        Properties props = new Properties();
        props.setProperty("user", config.username());
        props.setProperty("password", config.password());
        props.setProperty("connectTimeout", String.valueOf(connectTimeoutSeconds()));
        props.setProperty("loginTimeout", String.valueOf(connectTimeoutSeconds()));
        props.setProperty("socketTimeout", String.valueOf(queryTimeoutSeconds() + SOCKET_GRACE_SECONDS));
        props.setProperty("ApplicationName", APPLICATION_NAME);
        return DriverManager.getConnection(config.jdbcUrl(), props);
    }

    public int connectTimeoutSeconds() {
        return Math.max(1, settings.getInt(CONNECT_TIMEOUT_KEY, DEFAULT_CONNECT_TIMEOUT_SECONDS));
    }

    public int queryTimeoutSeconds() {
        return Math.max(1, settings.getInt(QUERY_TIMEOUT_KEY, DEFAULT_QUERY_TIMEOUT_SECONDS));
    }

    public int maxRows() {
        return Math.max(1, settings.getInt(MAX_ROWS_KEY, DEFAULT_MAX_ROWS));
    }

    public int maxListedWritePrivileges() {
        return Math.max(1, settings.getInt(MAX_LISTED_WRITE_PRIVILEGES_KEY, DEFAULT_MAX_LISTED_WRITE_PRIVILEGES));
    }
}
