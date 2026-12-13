package com.platform.tool.builtin;

import com.platform.companydb.CompanyDbConfig;
import com.platform.companydb.CompanyDbConnector;
import com.platform.companydb.CompanyDbScopes;
import com.platform.companydb.CompanyDbSql;
import com.platform.domain.ConnectionEntity;
import com.platform.repository.ConnectionRepository;
import com.platform.tool.*;
import com.platform.tool.model.UnifiedToolDef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * CR-215: 워크플로우 단계가 연 조회 범위의 회사 시스템 DB 에 SQL 한 문장을 그 연결 계정으로 실행한다(PRD-674, BIZ-318).
 *
 * <p>AI 는 연결 번호와 SQL 만 준다. 비밀번호는 서버 안에서만 쓰고 입력, 결과, 기록에 싣지 않는다. 읽기 전용
 * 트랜잭션에서 실행하고 되돌리므로 계정에 쓰기 권한이 있어도 자료는 바뀌지 않는다.
 *
 * <p>노출 등급이 없어 기본 도구 목록과 /mcp 에 나오지 않는다. 범위를 연 LLM_CALL 단계의 CLI 에만 통로
 * aimbase-data 로 붙는다(DataChannelTools).
 */
@Component
public class CompanyDbQueryTool implements EnhancedToolExecutor {

    public static final String NAME = "company_db_query";
    static final String NOT_IN_SCOPE = "connection is not in this step's company system scope: ";
    /** CR-245: AI 가 그 시스템을 조회 실패로 적을 수 있게 끈 연결이라는 것을 글에 싣는다(BIZ-318). */
    static final String DISABLED = "CONNECTION_DISABLED: company system connection is turned off: ";
    /** PostgreSQL 문장 시한 초과 SQLSTATE */
    private static final String QUERY_CANCELED = "57014";

    private static final Logger log = LoggerFactory.getLogger(CompanyDbQueryTool.class);

    private final ConnectionRepository connectionRepository;
    private final CompanyDbScopes scopes;
    private final CompanyDbConnector connector;

    public CompanyDbQueryTool(ConnectionRepository connectionRepository, CompanyDbScopes scopes,
                              CompanyDbConnector connector) {
        this.connectionRepository = connectionRepository;
        this.scopes = scopes;
        this.connector = connector;
    }

    @Override
    public UnifiedToolDef getDefinition() {
        return new UnifiedToolDef(
                NAME,
                "Runs one read-only SQL statement on a company system database (PostgreSQL) through a registered "
                        + "connection and returns the exact result. Only connections opened for this step can be used. "
                        + "Find tables and columns with information_schema.tables and information_schema.columns. "
                        + "Writes are rejected by a read-only transaction.",
                Map.of(
                        "type", "object",
                        "properties", Map.of(
                                "connection_id", Map.of("type", "string",
                                        "description", "Connection id of the company system given in the instructions"),
                                "sql", Map.of("type", "string",
                                        "description", "One statement starting with SELECT or WITH, without other statements")
                        ),
                        "required", List.of("connection_id", "sql")
                )
        );
    }

    @Override
    public ToolContractMeta getContractMeta() {
        return ToolContractMeta.readOnlyNative(NAME, List.of("data"));
    }

    @Override
    public ToolResult execute(Map<String, Object> input, ToolContext ctx) {
        if (!(input.get("connection_id") instanceof String rawId) || rawId.isBlank()
                || !(input.get("sql") instanceof String rawSql) || rawSql.isBlank()) {
            return ToolResult.error("INVALID_INPUT: connection_id and sql are required");
        }
        String connectionId = rawId.trim();
        String runId = ctx != null ? ctx.sessionId() : null;
        if (!scopes.allowed(ctx != null ? ctx.tenantId() : null, runId).contains(connectionId)) {
            return ToolResult.error(NOT_IN_SCOPE + connectionId);
        }
        String statement;
        try {
            statement = CompanyDbSql.normalize(rawSql);
        } catch (CompanyDbSql.Rejected e) {
            return ToolResult.error(e.getMessage());
        }
        Optional<ConnectionEntity> connection = connectionRepository.findById(connectionId);
        if (connection.isEmpty()) {
            return ToolResult.error("connection not found: " + connectionId);
        }
        if (!CompanyDbConfig.isCompanyDb(connection.get())) {
            return ToolResult.error("connection is not a company system database: " + connectionId);
        }
        // CR-245: 조회마다 연결을 저장소에서 다시 읽으므로, 이미 돌고 있는 단계도 끈 다음 조회부터 막힌다
        if (!connection.get().isEnabled()) {
            return ToolResult.error(DISABLED + connectionId);
        }
        CompanyDbConfig config;
        try {
            config = CompanyDbConfig.of(connection.get());
        } catch (CompanyDbConfig.InvalidCompanyDbConfig e) {
            return ToolResult.error("connection settings are incomplete: " + connectionId);
        }
        int maxRows = connector.maxRows();
        int timeout = connector.queryTimeoutSeconds();
        long start = System.currentTimeMillis();
        try (Connection db = connector.open(config)) {
            try {
                Map<String, Object> result = query(db, statement, maxRows, timeout);
                result.put("connection_id", connectionId);
                long elapsed = System.currentTimeMillis() - start;
                String summary = NAME + " " + connectionId + ": " + result.get("row_count") + " rows"
                        + (Boolean.TRUE.equals(result.get("truncated")) ? " (truncated)" : "") + ", " + elapsed + " ms";
                return ToolResult.ok(reorder(result), summary);
            } finally {
                db.rollback();
            }
        } catch (SQLException e) {
            if (QUERY_CANCELED.equals(e.getSQLState())) {
                return ToolResult.error("query timed out after " + timeout + " seconds");
            }
            String message = config.redact(firstLine(e));
            log.info("company_db_query {} failed (run {}): {}", connectionId, runId, message);
            return ToolResult.error("SQL error: " + message);
        }
    }

    private static Map<String, Object> query(Connection db, String statement, int maxRows, int timeoutSeconds)
            throws SQLException {
        db.setAutoCommit(false);
        db.setReadOnly(true);
        try (Statement st = db.createStatement()) {
            st.execute("SET TRANSACTION READ ONLY");
            st.execute("SET LOCAL statement_timeout = " + (timeoutSeconds * 1000L));
        }
        try (PreparedStatement ps = db.prepareStatement(statement)) {
            ps.setQueryTimeout(timeoutSeconds);
            ps.setMaxRows(maxRows + 1);
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int width = meta.getColumnCount();
                List<String> columns = new ArrayList<>(width);
                for (int i = 1; i <= width; i++) columns.add(meta.getColumnLabel(i));
                List<List<Object>> rows = new ArrayList<>();
                boolean truncated = false;
                while (rs.next()) {
                    if (rows.size() == maxRows) {
                        truncated = true;
                        break;
                    }
                    List<Object> row = new ArrayList<>(width);
                    for (int i = 1; i <= width; i++) row.add(value(rs, meta, i));
                    rows.add(row);
                }
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("columns", columns);
                result.put("rows", rows);
                result.put("row_count", rows.size());
                result.put("truncated", truncated);
                return result;
            }
        }
    }

    /** 날짜와 시각은 ISO-8601 글, 숫자와 참거짓은 그대로, 이진 값은 크기만, 그 밖은 DB 의 글 표현이다. */
    static Object value(ResultSet rs, ResultSetMetaData meta, int i) throws SQLException {
        String typeName = meta.getColumnTypeName(i) == null ? "" : meta.getColumnTypeName(i).toLowerCase(Locale.ROOT);
        try {
            Object iso = switch (typeName) {
                case "date" -> rs.getObject(i, LocalDate.class);
                case "timestamp" -> rs.getObject(i, LocalDateTime.class);
                case "timestamptz" -> rs.getObject(i, OffsetDateTime.class);
                case "time" -> rs.getObject(i, LocalTime.class);
                case "timetz" -> rs.getObject(i, OffsetTime.class);
                default -> null;
            };
            if (iso != null) return iso.toString();
        } catch (SQLException | RuntimeException e) {
            // infinity 같은 값은 자바 시각으로 바꿀 수 없어 DB 글 표현으로 돌려준다
            return rs.getString(i);
        }
        Object raw = rs.getObject(i);
        if (raw == null) return null;
        if (raw instanceof Boolean || raw instanceof Integer || raw instanceof Long || raw instanceof Short
                || raw instanceof java.math.BigDecimal) {
            return raw;
        }
        if (raw instanceof Double d) return d.isNaN() || d.isInfinite() ? d.toString() : d;
        if (raw instanceof Float f) return f.isNaN() || f.isInfinite() ? f.toString() : f;
        if (raw instanceof byte[] bytes) return "(binary " + bytes.length + " bytes)";
        return rs.getString(i);
    }

    private static Map<String, Object> reorder(Map<String, Object> result) {
        Map<String, Object> ordered = new LinkedHashMap<>();
        ordered.put("connection_id", result.get("connection_id"));
        ordered.put("columns", result.get("columns"));
        ordered.put("rows", result.get("rows"));
        ordered.put("row_count", result.get("row_count"));
        ordered.put("truncated", result.get("truncated"));
        return ordered;
    }

    private static String firstLine(SQLException e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        int nl = message.indexOf('\n');
        String line = nl >= 0 ? message.substring(0, nl) : message;
        return line.length() > 500 ? line.substring(0, 500) : line;
    }
}
