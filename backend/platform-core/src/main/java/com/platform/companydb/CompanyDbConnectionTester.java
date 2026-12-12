package com.platform.companydb;

import com.platform.domain.ConnectionEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CR-215: 회사 시스템 DB 연결 시험(PRD-673, BIZ-317). 실제로 접속하고 그 계정의 쓰기 권한을 카탈로그로 조사한다.
 *
 * <p>조사는 읽기 전용 트랜잭션 안에서 카탈로그를 읽기만 하고 되돌린다. 회사 자료에는 아무것도 쓰지 않는다.
 */
@Component
public class CompanyDbConnectionTester {

    private static final Logger log = LoggerFactory.getLogger(CompanyDbConnectionTester.class);

    static final String SYSTEM_SCHEMA_FILTER = "%1$s NOT IN ('pg_catalog', 'information_schema') "
            + "AND %1$s NOT LIKE 'pg\\_toast%%' AND %1$s NOT LIKE 'pg\\_temp%%'";
    static final String ROLE_SQL = "SELECT rolsuper, rolcreaterole, rolcreatedb FROM pg_roles WHERE rolname = current_user";
    static final String SCHEMA_CREATE_SQL = "SELECT nspname FROM pg_namespace WHERE "
            + String.format(SYSTEM_SCHEMA_FILTER, "nspname")
            + " AND has_schema_privilege(oid, 'CREATE') ORDER BY nspname";
    private static final String TABLE_PRIVILEGE_FROM = " FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace "
            + "CROSS JOIN (VALUES ('INSERT'), ('UPDATE'), ('DELETE'), ('TRUNCATE')) AS p(priv) "
            + "WHERE c.relkind IN ('r', 'p', 'v', 'f') AND " + String.format(SYSTEM_SCHEMA_FILTER, "n.nspname")
            + " AND has_table_privilege(c.oid, p.priv)";
    static final String TABLE_PRIVILEGE_COUNT_SQL = "SELECT count(*)" + TABLE_PRIVILEGE_FROM;
    static final String TABLE_PRIVILEGE_LIST_SQL = "SELECT p.priv, n.nspname, c.relname" + TABLE_PRIVILEGE_FROM
            + " ORDER BY n.nspname, c.relname, p.priv LIMIT ?";

    private final CompanyDbConnector connector;

    public CompanyDbConnectionTester(CompanyDbConnector connector) {
        this.connector = connector;
    }

    public Result test(ConnectionEntity connection) {
        CompanyDbConfig config;
        try {
            config = CompanyDbConfig.of(connection);
        } catch (CompanyDbConfig.InvalidCompanyDbConfig e) {
            return Result.failed(CompanyDbTestReasonCode.CONFIG_INVALID, e.getMessage());
        }
        long start = System.currentTimeMillis();
        try (Connection db = connector.open(config)) {
            db.setAutoCommit(false);
            db.setReadOnly(true);
            try (Statement st = db.createStatement()) {
                st.setQueryTimeout(connector.queryTimeoutSeconds());
                st.execute("SET TRANSACTION READ ONLY");
                st.execute("SELECT 1");
            }
            long latency = System.currentTimeMillis() - start;
            try {
                Privileges privileges = writePrivileges(db, connector.maxListedWritePrivileges());
                return Result.connected(latency, privileges);
            } catch (SQLException e) {
                log.warn("Company DB {} write privilege check failed (SQLState {}): {}",
                        connection.getId(), e.getSQLState(), config.redact(e.getMessage()));
                return Result.uncheckedPrivileges(latency, "write privilege check failed: " + config.redact(firstLine(e)));
            } finally {
                db.rollback();
            }
        } catch (SQLException e) {
            CompanyDbTestReasonCode code = CompanyDbTestReasonCode.ofConnectFailure(e);
            log.info("Company DB {} connection test failed ({}, SQLState {}): {}",
                    connection.getId(), code, e.getSQLState(), config.redact(e.getMessage()));
            return Result.failed(code, config.redact(firstLine(e)));
        }
    }

    private Privileges writePrivileges(Connection db, int maxListed) throws SQLException {
        List<String> found = new ArrayList<>();
        int total = 0;
        try (Statement st = db.createStatement()) {
            st.setQueryTimeout(connector.queryTimeoutSeconds());
            try (ResultSet rs = st.executeQuery(ROLE_SQL)) {
                if (rs.next()) {
                    if (rs.getBoolean(1)) found.add("SUPERUSER");
                    if (rs.getBoolean(2)) found.add("CREATEROLE");
                    if (rs.getBoolean(3)) found.add("CREATEDB");
                }
            }
            try (ResultSet rs = st.executeQuery(SCHEMA_CREATE_SQL)) {
                while (rs.next()) found.add("CREATE ON SCHEMA " + rs.getString(1));
            }
            total = found.size();
            try (ResultSet rs = st.executeQuery(TABLE_PRIVILEGE_COUNT_SQL)) {
                if (rs.next()) total += rs.getInt(1);
            }
        }
        if (found.size() < maxListed && total > found.size()) {
            try (PreparedStatement ps = db.prepareStatement(TABLE_PRIVILEGE_LIST_SQL)) {
                ps.setQueryTimeout(connector.queryTimeoutSeconds());
                ps.setInt(1, maxListed - found.size());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) found.add(rs.getString(1) + " ON " + rs.getString(2) + "." + rs.getString(3));
                }
            }
        }
        List<String> listed = found.size() > maxListed ? List.copyOf(found.subList(0, maxListed)) : List.copyOf(found);
        return new Privileges(listed, total);
    }

    private static String firstLine(SQLException e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        int nl = message.indexOf('\n');
        String line = nl >= 0 ? message.substring(0, nl) : message;
        return line.length() > 500 ? line.substring(0, 500) : line;
    }

    record Privileges(List<String> listed, int total) {}

    /**
     * 연결 시험 결과. {@link #toResponse()} 가 bp-office 계약 v1.1 의 응답 모양이다(CR-215 5-4, CR-241 6절).
     * {@code reasonCode} 는 {@link #ok()} 면 null 이고 아니면 늘 값이 있다.
     */
    public record Result(boolean connected, Boolean writable, long latencyMs, List<String> writePrivileges,
                         int writePrivilegeCount, String reason, CompanyDbTestReasonCode reasonCode,
                         OffsetDateTime testedAt) {

        static Result connected(long latencyMs, Privileges privileges) {
            boolean writable = privileges.total() > 0;
            return new Result(true, writable, latencyMs, privileges.listed(), privileges.total(),
                    null, writable ? CompanyDbTestReasonCode.WRITABLE : null, OffsetDateTime.now());
        }

        static Result uncheckedPrivileges(long latencyMs, String reason) {
            return new Result(true, null, latencyMs, List.of(), 0, reason,
                    CompanyDbTestReasonCode.PRIVILEGE_CHECK_FAILED, OffsetDateTime.now());
        }

        static Result failed(CompanyDbTestReasonCode reasonCode, String reason) {
            return new Result(false, null, -1, List.of(), 0, reason, reasonCode, OffsetDateTime.now());
        }

        public boolean ok() {
            return connected && Boolean.FALSE.equals(writable);
        }

        public Map<String, Object> toResponse() {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", ok());
            body.put("latencyMs", latencyMs);
            body.put("connected", connected);
            body.put("writable", writable);
            body.put("write_privileges", writePrivileges);
            body.put("write_privilege_count", writePrivilegeCount);
            body.put("reason", reason);
            body.put("reason_code", reasonCode == null ? null : reasonCode.name());
            body.put("tested_at", testedAt.toString());
            return body;
        }
    }
}
