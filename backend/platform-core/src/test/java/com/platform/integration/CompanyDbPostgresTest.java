package com.platform.integration;

import com.platform.companydb.CompanyDbConnectionTester;
import com.platform.companydb.CompanyDbConnector;
import com.platform.companydb.CompanyDbScopes;
import com.platform.companydb.CompanyDbTestReasonCode;
import com.platform.config.PlatformSettingsService;
import com.platform.domain.ConnectionEntity;
import com.platform.repository.ConnectionRepository;
import com.platform.tool.ApprovalState;
import com.platform.tool.PermissionLevel;
import com.platform.tool.ToolContext;
import com.platform.tool.ToolResult;
import com.platform.tool.builtin.CompanyDbQueryTool;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.net.ServerSocket;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@Testcontainers(disabledWithoutDocker = true)
@DisplayName("회사 시스템 DB 연결 시험과 company_db_query 를 실제 PostgreSQL 로 (CR-215)")
class CompanyDbPostgresTest {

    private static final String TENANT = "bp_office";
    private static final String RUN = "run-1";

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
            .withDatabaseName("erp")
            .withUsername("owner")
            .withPassword("owner-pass");

    private final Map<String, Integer> settings = new HashMap<>();
    private final Map<String, ConnectionEntity> connections = new HashMap<>();
    private CompanyDbConnectionTester tester;
    private CompanyDbScopes scopes;
    private CompanyDbQueryTool tool;

    @BeforeAll
    static void createCompanyData() throws Exception {
        try (Connection db = owner(); Statement st = db.createStatement()) {
            st.execute("CREATE TABLE public.orders (id int PRIMARY KEY, status text, created date, amount numeric(10,2), "
                    + "ts timestamptz, data bytea, note text)");
            st.execute("INSERT INTO public.orders VALUES "
                    + "(1, 'DONE', DATE '2026-12-01', 12.50, TIMESTAMPTZ '2026-12-01 09:00:00+09', '\\x010203', NULL), "
                    + "(2, 'OPEN', DATE '2026-12-02', 3.00, NULL, NULL, 'x'), "
                    + "(3, 'OPEN', DATE '2026-12-03', 4.00, NULL, NULL, 'y')");
            st.execute("CREATE ROLE ro_user LOGIN PASSWORD 'ro-pass'");
            st.execute("GRANT SELECT ON public.orders TO ro_user");
            st.execute("CREATE ROLE rw_user LOGIN PASSWORD 'rw-pass'");
            st.execute("GRANT SELECT, INSERT, DELETE ON public.orders TO rw_user");
            st.execute("CREATE ROLE schema_user LOGIN PASSWORD 'sc-pass'");
            st.execute("GRANT CREATE ON SCHEMA public TO schema_user");
            st.execute("CREATE ROLE nologin_user NOLOGIN PASSWORD 'nl-pass'");
            st.execute("CREATE DATABASE erp_locked");
            st.execute("REVOKE CONNECT ON DATABASE erp_locked FROM PUBLIC");
            st.execute("CREATE DATABASE erp_catalog_locked");
        }
        // 권한 조회가 실패하는 DB: 일반 계정이 pg_roles 를 읽지 못하게 막는다
        try (Connection db = DriverManager.getConnection(jdbcUrl("erp_catalog_locked"), postgres.getUsername(), postgres.getPassword());
             Statement st = db.createStatement()) {
            st.execute("REVOKE SELECT ON pg_catalog.pg_roles FROM PUBLIC");
        }
    }

    private static String jdbcUrl(String database) {
        return "jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getFirstMappedPort() + "/" + database;
    }

    private static Connection owner() throws Exception {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }

    @BeforeEach
    void setUp() {
        PlatformSettingsService platformSettings = mock(PlatformSettingsService.class);
        when(platformSettings.getInt(anyString(), anyInt()))
                .thenAnswer(inv -> settings.getOrDefault(inv.<String>getArgument(0), inv.<Integer>getArgument(1)));
        CompanyDbConnector connector = new CompanyDbConnector(platformSettings);
        tester = new CompanyDbConnectionTester(connector);
        scopes = new CompanyDbScopes();
        ConnectionRepository repository = mock(ConnectionRepository.class);
        when(repository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(connections.get(inv.<String>getArgument(0))));
        tool = new CompanyDbQueryTool(repository, scopes, connector);
        connections.put("ro", connection("ro", postgres.getHost(), postgres.getFirstMappedPort(), "ro_user", "ro-pass"));
        connections.put("rw", connection("rw", postgres.getHost(), postgres.getFirstMappedPort(), "rw_user", "rw-pass"));
        connections.put("sc", connection("sc", postgres.getHost(), postgres.getFirstMappedPort(), "schema_user", "sc-pass"));
        connections.put("su", connection("su", postgres.getHost(), postgres.getFirstMappedPort(), "owner", "owner-pass"));
    }

    private static ConnectionEntity connection(String id, String host, int port, String user, String password) {
        return connection(id, host, port, "erp", user, password);
    }

    private static ConnectionEntity connection(String id, String host, int port, String database, String user,
                                               String password) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("host", host);
        config.put("port", port);
        config.put("database", database);
        config.put("username", user);
        config.put("password", password);
        ConnectionEntity e = new ConnectionEntity();
        e.setId(id);
        e.setName(id);
        e.setAdapter("postgresql");
        e.setType("DATABASE");
        e.setConfig(config);
        return e;
    }

    private static ToolContext ctx(String tenant, String sessionId) {
        return new ToolContext(tenant, null, null, sessionId, null, null, null, null, null,
                PermissionLevel.READ_ONLY, ApprovalState.NOT_REQUIRED, null, false, 0);
    }

    private ToolResult query(String connectionId, String sql) {
        return tool.execute(Map.of("connection_id", connectionId, "sql", sql), ctx(TENANT, RUN));
    }

    @Test
    void tc_cdb_004_readAccountIsOkAndWriteAccountsAreFound() {
        CompanyDbConnectionTester.Result ro = tester.test(connections.get("ro"));
        assertThat(ro.ok()).isTrue();
        assertThat(ro.writable()).isFalse();
        assertThat(ro.latencyMs()).isGreaterThanOrEqualTo(0);
        assertThat(ro.writePrivileges()).isEmpty();

        CompanyDbConnectionTester.Result rw = tester.test(connections.get("rw"));
        assertThat(rw.ok()).isFalse();
        assertThat(rw.writable()).isTrue();
        assertThat(rw.writePrivileges()).contains("INSERT ON public.orders", "DELETE ON public.orders");
        assertThat(rw.writePrivilegeCount()).isEqualTo(2);

        assertThat(tester.test(connections.get("sc")).writePrivileges()).containsExactly("CREATE ON SCHEMA public");

        settings.put(CompanyDbConnector.MAX_LISTED_WRITE_PRIVILEGES_KEY, 3);
        CompanyDbConnectionTester.Result su = tester.test(connections.get("su"));
        assertThat(su.writePrivileges()).hasSize(3).contains("SUPERUSER");
        assertThat(su.writePrivilegeCount()).isGreaterThan(3);
        assertThat(su.toResponse()).containsEntry("ok", false).containsEntry("writable", true);
    }

    @Test
    void tc_cdb_005_failuresComeBackAsResultsWithoutThePassword() throws Exception {
        ConnectionEntity wrong = connection("bad", postgres.getHost(), postgres.getFirstMappedPort(), "ro_user", "wrong-pass-77");
        CompanyDbConnectionTester.Result bad = tester.test(wrong);
        assertThat(bad.connected()).isFalse();
        assertThat(bad.latencyMs()).isEqualTo(-1);
        assertThat(bad.reason()).contains("password authentication failed").doesNotContain("wrong-pass-77");
        assertThat(bad.reasonCode()).isEqualTo(CompanyDbTestReasonCode.AUTH_FAILED);

        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        settings.put(CompanyDbConnector.CONNECT_TIMEOUT_KEY, 2);
        long start = System.currentTimeMillis();
        CompanyDbConnectionTester.Result closed = tester.test(connection("closed", "127.0.0.1", closedPort, "ro_user", "ro-pass"));
        assertThat(closed.connected()).isFalse();
        assertThat(closed.reason()).isNotBlank();
        assertThat(closed.reasonCode()).isEqualTo(CompanyDbTestReasonCode.UNREACHABLE);
        assertThat(System.currentTimeMillis() - start).isLessThan(10_000);
    }

    @Test
    void tc_cdb_014_eachFailureComesBackWithItsReasonCode() {
        String host = postgres.getHost();
        int port = postgres.getFirstMappedPort();
        assertThat(tester.test(connections.get("ro")).toResponse()).containsEntry("ok", true).containsEntry("reason_code", null);
        assertThat(tester.test(connections.get("rw")).toResponse()).containsEntry("reason_code", "WRITABLE");
        assertThat(tester.test(connection("nl", host, port, "nologin_user", "nl-pass")).reasonCode())
                .isEqualTo(CompanyDbTestReasonCode.AUTH_FAILED);
        assertThat(tester.test(connection("nodb", host, port, "no_such_db", "ro_user", "ro-pass")).reasonCode())
                .isEqualTo(CompanyDbTestReasonCode.DB_NOT_FOUND);
        assertThat(tester.test(connection("locked", host, port, "erp_locked", "ro_user", "ro-pass")).reasonCode())
                .isEqualTo(CompanyDbTestReasonCode.NO_CONNECT_PRIVILEGE);

        CompanyDbConnectionTester.Result unchecked = tester.test(
                connection("catalog", host, port, "erp_catalog_locked", "ro_user", "ro-pass"));
        assertThat(unchecked.connected()).isTrue();
        assertThat(unchecked.writable()).isNull();
        assertThat(unchecked.reasonCode()).isEqualTo(CompanyDbTestReasonCode.PRIVILEGE_CHECK_FAILED);
        assertThat(unchecked.reason()).startsWith("write privilege check failed: ");
    }

    @Test
    void tc_cdb_008_writeAccountCannotChangeDataThroughTheTool() throws Exception {
        try (CompanyDbScopes.Opened ignored = scopes.open(TENANT, RUN, "s1", List.of("rw"))) {
            ToolResult result = query("rw", "WITH d AS (DELETE FROM public.orders RETURNING 1) SELECT count(*) FROM d");
            assertThat(result.success()).isFalse();
            assertThat(result.summary()).contains("read-only transaction");
            assertThat(query("rw", "INSERT INTO public.orders (id) VALUES (9)").success()).isFalse();
        }
        try (Connection db = owner(); Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM public.orders")) {
            rs.next();
            assertThat(rs.getInt(1)).isEqualTo(3);
        }
    }

    @Test
    void tc_cdb_009_onlyConnectionsInTheOpenScopeRun() {
        CompanyDbScopes.Opened opened = scopes.open(TENANT, RUN, "s1", List.of("ro"));
        assertThat(query("ro", "SELECT 1 AS one").success()).isTrue();
        assertThat(query("rw", "SELECT 1").summary()).startsWith("connection is not in this step's company system scope");
        assertThat(tool.execute(Map.of("connection_id", "ro", "sql", "SELECT 1"), ctx(TENANT, "chat-session")).success()).isFalse();
        assertThat(tool.execute(Map.of("connection_id", "ro", "sql", "SELECT 1"), ctx("other_tenant", RUN)).success()).isFalse();
        opened.close();
        assertThat(query("ro", "SELECT 1").success()).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void tc_cdb_010_resultShapeAndRowLimit() {
        try (CompanyDbScopes.Opened ignored = scopes.open(TENANT, RUN, "s1", List.of("ro", "gone"))) {
            Map<String, Object> empty = (Map<String, Object>) query("ro", "SELECT id FROM public.orders WHERE id < 0").output();
            assertThat(empty).containsEntry("connection_id", "ro").containsEntry("rows", List.of())
                    .containsEntry("row_count", 0).containsEntry("truncated", false);

            settings.put(CompanyDbConnector.MAX_ROWS_KEY, 2);
            Map<String, Object> cut = (Map<String, Object>) query("ro", "SELECT id FROM public.orders ORDER BY id;").output();
            assertThat(cut).containsEntry("row_count", 2).containsEntry("truncated", true);

            Map<String, Object> typed = (Map<String, Object>) query("ro",
                    "SELECT status, created, amount, ts, data, note FROM public.orders WHERE id = 1").output();
            assertThat(typed.get("columns")).isEqualTo(List.of("status", "created", "amount", "ts", "data", "note"));
            List<Object> row = ((List<List<Object>>) typed.get("rows")).get(0);
            assertThat(row.get(0)).isEqualTo("DONE");
            assertThat(row.get(1)).isEqualTo("2026-12-01");
            assertThat(row.get(2)).isEqualTo(new java.math.BigDecimal("12.50"));
            assertThat((String) row.get(3)).startsWith("2026-12-01");
            assertThat(row.get(4)).isEqualTo("(binary 3 bytes)");
            assertThat(row.get(5)).isNull();

            assertThat(query("gone", "SELECT 1").summary()).startsWith("connection not found");
        }
    }

    @Test
    void tc_cdb_010_slowQueryStopsAtTheStatementTimeout() {
        settings.put(CompanyDbConnector.QUERY_TIMEOUT_KEY, 1);
        try (CompanyDbScopes.Opened ignored = scopes.open(TENANT, RUN, "s1", List.of("ro"))) {
            ToolResult slow = query("ro", "SELECT pg_sleep(5)");
            assertThat(slow.success()).isFalse();
            assertThat(slow.summary()).contains("timed out");
        }
    }
}
