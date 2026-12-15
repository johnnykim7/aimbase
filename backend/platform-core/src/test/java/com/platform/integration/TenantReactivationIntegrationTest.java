package com.platform.integration;

import com.platform.app.AppDataSourceManager;
import com.platform.apptenant.AppTenantService;
import com.platform.domain.master.AppEntity;
import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.AppRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.onboarding.TenantOnboardingRequest;
import com.platform.tenant.onboarding.TenantOnboardingService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 비밀번호를 검사하는 실제 PostgreSQL 에 회사 DB 를 만들고 정지와 다시 켜기를 이어서 돈다.
 * 저장된 해시로 접속하던 결함은 비밀번호를 검사하지 않는 DB 나 모의 객체로는 드러나지 않는다.
 */
@SpringBootTest(properties = "security.enabled=false")
@AutoConfigureMockMvc
@Import(TestSecurityConfig.class)
@Testcontainers(disabledWithoutDocker = true)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("정지한 회사와 App 다시 켜기를 실제 PostgreSQL 로 (CR-250)")
class TenantReactivationIntegrationTest {

    private static final String DOMAIN_APP = "bp-office";
    private static final String APP = "reapp";

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("pgvector/pgvector:pg16")
            .withDatabaseName("platform_test_master")
            .withUsername("platform")
            .withPassword("platform123");

    @Container
    @SuppressWarnings("resource")
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    // PER_CLASS 에서는 Spring 이 컨테이너 시작보다 먼저 접속 값을 읽는다.
    static {
        postgres.start();
        redis.start();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.master.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.master.username", postgres::getUsername);
        registry.add("spring.datasource.master.password", postgres::getPassword);
        registry.add("spring.datasource.master.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("platform.default-db-host", postgres::getHost);
        registry.add("platform.default-db-port", () -> postgres.getMappedPort(5432).toString());
        registry.add("platform.default-db-username", postgres::getUsername);
        registry.add("platform.default-db-password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379).toString());
        registry.add("spring.ai.anthropic.api-key", () -> "test-key");
        registry.add("spring.ai.openai.api-key", () -> "test-key");
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private AppTenantService appTenants;
    @Autowired private TenantOnboardingService onboarding;
    @Autowired private TenantRepository tenants;
    @Autowired private AppRepository apps;
    @Autowired private TenantDataSourceManager tenantConnections;
    @Autowired private AppDataSourceManager appConnections;

    @BeforeAll
    void createApp() throws Exception {
        mockMvc.perform(post("/api/v1/platform/apps").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"" + APP + "\",\"name\":\"다시 켜기 시험\","
                                + "\"ownerEmail\":\"owner@reapp.test\",\"ownerPassword\":\"TestPass1!\"}"))
                .andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"app-tenants", "platform", "app-admin"})
    @DisplayName("TC-APPT-007 정지한 회사를 다시 켜면 200 이고 그 회사의 요청이 된다")
    void suspendThenActivate(String route) throws Exception {
        String id = company("cycle_" + route.replace('-', '_'));

        suspend(route, id);
        assertThat(statusOf(id)).isEqualTo("suspended");
        assertThat(tenantConnections.getTenantDataSource(id)).isNull();

        activate(route, id);
        assertThat(statusOf(id)).isEqualTo("active");
        workflowsAreReadable(id);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"app-tenants", "platform", "app-admin"})
    @DisplayName("TC-APPT-008 연결하지 못하면 실패로 답하고 suspended 로 남으며, 연결이 풀리면 같은 요청으로 켜진다")
    void staysSuspendedWhenDatabaseRefuses(String route) throws Exception {
        String id = company("refuse_" + route.replace('-', '_'));
        suspend(route, id);

        onServer("ALTER DATABASE \"aimbase_" + id + "\" WITH ALLOW_CONNECTIONS false");
        assertThatThrownBy(() -> activate(route, id)).hasStackTraceContaining("Failed to initialize pool");
        assertThat(statusOf(id)).isEqualTo("suspended");
        assertThat(tenantConnections.getTenantDataSource(id)).isNull();

        onServer("ALTER DATABASE \"aimbase_" + id + "\" WITH ALLOW_CONNECTIONS true");
        activate(route, id);
        assertThat(statusOf(id)).isEqualTo("active");
        workflowsAreReadable(id);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"app-tenants", "platform", "app-admin"})
    @DisplayName("TC-APPT-009 active 인데 연결이 없으면 다시 켜기를 부르면 풀린다")
    void reconnectsActiveCompanyWithoutConnection(String route) throws Exception {
        String id = company("lost_" + route.replace('-', '_'));
        tenantConnections.removeTenantDataSource(id);
        assertThatThrownBy(() -> workflowsAreReadable(id));

        activate(route, id);

        assertThat(statusOf(id)).isEqualTo("active");
        workflowsAreReadable(id);
    }

    @Test
    @DisplayName("TC-APPT-007 이미 켜져 있고 연결도 있으면 쓰던 연결을 그대로 둔다")
    void keepsLiveConnection() throws Exception {
        String id = company("live_co");
        var before = tenantConnections.getTenantDataSource(id);

        activate("platform", id);

        assertThat(tenantConnections.getTenantDataSource(id)).isSameAs(before);
        workflowsAreReadable(id);
    }

    @Test
    @DisplayName("TC-APPT-010 정지한 동안 나온 DB 판을 다시 켤 때 올린다")
    void migratesVersionsReleasedWhileSuspended() throws Exception {
        String id = company("behind_co");
        suspend("app-tenants", id);
        inCompanyDb(id, "ALTER TABLE connections DROP COLUMN enabled");
        inCompanyDb(id, "DELETE FROM flyway_schema_history WHERE version = '103'");

        activate("app-tenants", id);

        assertThat(exists(id, "SELECT 1 FROM information_schema.columns WHERE table_name = 'connections' AND column_name = 'enabled'")).isTrue();
        assertThat(exists(id, "SELECT 1 FROM flyway_schema_history WHERE version = '103' AND success")).isTrue();
    }

    @Test
    @DisplayName("TC-APPT-010 DB 판을 올리지 못하면 suspended 로 남고 연결도 남기지 않는다")
    void staysSuspendedWhenMigrationFails() throws Exception {
        String id = company("broken_co");
        suspend("app-tenants", id);
        inCompanyDb(id, "ALTER TABLE connections RENAME TO connections_moved");
        inCompanyDb(id, "DELETE FROM flyway_schema_history WHERE version = '103'");

        assertThatThrownBy(() -> activate("app-tenants", id)).hasStackTraceContaining("V103__cr245_connections_enabled.sql");

        assertThat(statusOf(id)).isEqualTo("suspended");
        assertThat(tenantConnections.getTenantDataSource(id)).isNull();
    }

    @Test
    @DisplayName("TC-APPT-011 App 도 정지, 연결 실패, 다시 켜기, 연결이 없는 active 를 같은 규칙으로 처리한다")
    void appFollowsTheSameRule() throws Exception {
        mockMvc.perform(post("/api/v1/platform/apps/" + APP + "/suspend")).andExpect(status().isOk());
        assertThat(appStatus()).isEqualTo("suspended");

        onServer("ALTER DATABASE \"aimbase_app_" + APP + "\" WITH ALLOW_CONNECTIONS false");
        assertThatThrownBy(this::activateApp).hasStackTraceContaining("Failed to initialize pool");
        assertThat(appStatus()).isEqualTo("suspended");

        onServer("ALTER DATABASE \"aimbase_app_" + APP + "\" WITH ALLOW_CONNECTIONS true");
        activateApp();
        assertThat(appStatus()).isEqualTo("active");
        appDbIsReadable();

        appConnections.removeAppDataSource(APP);
        activateApp();
        appDbIsReadable();
    }

    private String company(String id) {
        onboarding.provision(TenantOnboardingRequest.forAppPrepare(id, id, "starter", DOMAIN_APP,
                postgres.getHost(), postgres.getMappedPort(5432), postgres.getUsername(), postgres.getPassword()));
        TenantEntity tenant = tenants.findById(id).orElseThrow();
        tenant.setAppId(APP);
        tenants.save(tenant);
        return id;
    }

    private void suspend(String route, String id) throws Exception {
        if (route.equals("app-tenants")) {
            assertThat(appTenants.suspend(DOMAIN_APP, id, "test")).containsEntry("status", "suspended");
            return;
        }
        mockMvc.perform(post(path(route, id) + "/suspend")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("suspended"));
    }

    private void activate(String route, String id) throws Exception {
        if (route.equals("app-tenants")) {
            assertThat(appTenants.activate(DOMAIN_APP, id, "test")).containsEntry("status", "active");
            return;
        }
        mockMvc.perform(post(path(route, id) + "/activate")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("active"));
    }

    private static String path(String route, String id) {
        return route.equals("platform") ? "/api/v1/platform/tenants/" + id : "/api/v1/apps/" + APP + "/tenants/" + id;
    }

    private void activateApp() throws Exception {
        mockMvc.perform(post("/api/v1/platform/apps/" + APP + "/activate")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("active"));
    }

    private void workflowsAreReadable(String id) throws Exception {
        mockMvc.perform(get("/api/v1/workflows").header("X-Tenant-Id", id)).andExpect(status().isOk());
    }

    private void appDbIsReadable() throws Exception {
        try (Connection db = appConnections.getAppDataSource(APP).getConnection(); Statement st = db.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM connections")) {
            assertThat(rs.next()).isTrue();
        }
    }

    private String statusOf(String id) {
        return tenants.findById(id).map(TenantEntity::getStatus).orElseThrow();
    }

    private String appStatus() {
        return apps.findById(APP).map(AppEntity::getStatus).orElseThrow();
    }

    private static void onServer(String sql) throws Exception {
        execute("postgres", sql);
    }

    private static void inCompanyDb(String id, String sql) throws Exception {
        execute("aimbase_" + id, sql);
    }

    private static void execute(String database, String sql) throws Exception {
        try (Connection db = open(database); Statement st = db.createStatement()) {
            st.execute(sql);
        }
    }

    private static boolean exists(String id, String sql) throws Exception {
        try (Connection db = open("aimbase_" + id); Statement st = db.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next();
        }
    }

    private static Connection open(String database) throws Exception {
        return DriverManager.getConnection("jdbc:postgresql://" + postgres.getHost() + ":" + postgres.getFirstMappedPort()
                + "/" + database, postgres.getUsername(), postgres.getPassword());
    }
}
