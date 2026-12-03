package com.platform.tenant.onboarding;

import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.SubscriptionRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.plan.SubscriptionPlanService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 테넌트 삭제가 tenants 를 가리키는 master 표(지움 연쇄 없음)를 먼저 지워 테넌트 행까지 지우는지 본다.
 * master 표는 H2 에 같은 외래키로 두고, JPA 저장소의 삭제는 그 표에 SQL 로 흘린다.
 */
@DisplayName("테넌트 삭제의 master 정리 (CR-217 TC-APPT-006)")
class TenantOnboardingDeprovisionTest {

    private JdbcTemplate master;
    private TenantOnboardingService service;

    @BeforeEach
    void setUp() {
        org.h2.jdbcx.JdbcDataSource ds = new org.h2.jdbcx.JdbcDataSource();
        ds.setURL("jdbc:h2:mem:cr217deprovision;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        master = new JdbcTemplate(ds);
        master.execute("CREATE TABLE tenants (id VARCHAR(100) PRIMARY KEY)");
        master.execute("CREATE TABLE subscriptions (tenant_id VARCHAR(100) PRIMARY KEY REFERENCES tenants(id))");
        master.execute("CREATE TABLE api_keys (id VARCHAR(100) PRIMARY KEY, tenant_id VARCHAR(100) REFERENCES tenants(id), is_active BOOLEAN)");
        master.execute("CREATE TABLE tenant_usage_summary (id BIGINT PRIMARY KEY, tenant_id VARCHAR(100) REFERENCES tenants(id))");
        master.update("INSERT INTO tenants VALUES ('acme_co'), ('other_co')");
        master.update("INSERT INTO api_keys VALUES ('k1', 'acme_co', TRUE), ('k2', 'acme_co', FALSE), ('k3', 'other_co', TRUE)");
        master.update("INSERT INTO tenant_usage_summary VALUES (1, 'acme_co'), (2, 'other_co')");

        TenantRepository tenants = mock(TenantRepository.class);
        SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
        TenantEntity tenant = new TenantEntity();
        tenant.setId("acme_co");
        when(tenants.findById("acme_co")).thenReturn(Optional.of(tenant));
        doAnswer(call -> master.update("DELETE FROM tenants WHERE id = ?", call.getArgument(0, String.class)))
                .when(tenants).deleteById("acme_co");
        doAnswer(call -> master.update("DELETE FROM subscriptions WHERE tenant_id = ?", call.getArgument(0, String.class)))
                .when(subscriptions).deleteById("acme_co");

        service = new TenantOnboardingService(tenants, subscriptions, mock(TenantDataSourceManager.class),
                master, mock(SubscriptionPlanService.class));
    }

    @AfterEach
    void tearDown() {
        master.execute("DROP ALL OBJECTS");
    }

    @Test
    @DisplayName("키(꺼진 키 포함), 구독, 사용량 요약을 먼저 지워 테넌트 행까지 지운다. 다른 테넌트 것은 그대로")
    void deprovision_removesRowsThatBlockTenantDelete() {
        master.update("INSERT INTO subscriptions VALUES ('acme_co')");

        service.deprovision("acme_co");

        assertThat(master.queryForList("SELECT id FROM tenants", String.class)).containsExactly("other_co");
        assertThat(master.queryForList("SELECT id FROM api_keys", String.class)).containsExactly("k3");
        assertThat(master.queryForObject("SELECT COUNT(*) FROM tenant_usage_summary WHERE tenant_id = 'other_co'", Long.class))
                .isEqualTo(1L);
        assertThat(master.queryForObject("SELECT COUNT(*) FROM subscriptions", Long.class)).isZero();
    }

    @Test
    @DisplayName("앞 삭제가 중간에 멈춰 구독과 테넌트 DB 가 이미 없는 테넌트도 다시 부르면 지워진다")
    void deprovision_retryOnHalfDeletedTenant() {
        service.deprovision("acme_co");

        assertThat(master.queryForList("SELECT id FROM tenants", String.class)).containsExactly("other_co");
    }
}
