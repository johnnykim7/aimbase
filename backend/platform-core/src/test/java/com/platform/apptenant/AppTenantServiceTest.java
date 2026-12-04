package com.platform.apptenant;

import com.platform.auth.ApiKeyIssuer;
import com.platform.domain.master.ApiKeyEntity;
import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.ApiKeyRepository;
import com.platform.repository.master.SubscriptionRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.sharedrunner.SharedRunnerService;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.onboarding.TenantOnboardingRequest;
import com.platform.tenant.onboarding.TenantOnboardingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-217 TC-APPT-001, 002, 005: 소비앱 회사 준비 창구. */
@DisplayName("회사 준비 창구 (CR-217, PRD-675)")
class AppTenantServiceTest {

    private static final String APP = "bp-office";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-04T03:00:00Z"), ZoneId.of("Asia/Seoul"));

    private TenantRepository tenants;
    private ApiKeyRepository keys;
    private ApiKeyIssuer issuer;
    private TenantOnboardingService onboarding;
    private TenantDataSourceManager dataSources;
    private SharedRunnerService sharedRunners;
    private AppTenantService service;

    @BeforeEach
    void setUp() {
        tenants = mock(TenantRepository.class);
        keys = mock(ApiKeyRepository.class);
        issuer = mock(ApiKeyIssuer.class);
        onboarding = mock(TenantOnboardingService.class);
        dataSources = mock(TenantDataSourceManager.class);
        sharedRunners = mock(SharedRunnerService.class);
        SubscriptionRepository subs = mock(SubscriptionRepository.class);
        when(subs.findByTenantId(anyString())).thenReturn(Optional.empty());
        service = new AppTenantService(tenants, subs, keys, issuer, onboarding, dataSources, sharedRunners, CLOCK);
    }

    private static TenantEntity tenant(String id, String app, String status) {
        TenantEntity t = new TenantEntity();
        t.setId(id);
        t.setName(id);
        t.setDomainApp(app);
        t.setStatus(status);
        return t;
    }

    @Test
    @DisplayName("TC-APPT-001 새로 만들면 created=true 이고 관리자 사용자 없이 소비앱을 달아 만든다")
    void create_new() {
        when(tenants.findById("acme_co")).thenReturn(Optional.empty(), Optional.of(tenant("acme_co", APP, "active")));

        AppTenantService.Created out = service.create(APP, "acme_co", "에이씨엠이", null, "actor");

        assertThat(out.created()).isTrue();
        assertThat(out.tenant()).containsEntry("tenant_id", "acme_co").containsEntry("domain_app", APP);
        ArgumentCaptor<TenantOnboardingRequest> req = ArgumentCaptor.forClass(TenantOnboardingRequest.class);
        verify(onboarding).provision(req.capture());
        assertThat(req.getValue().domainApp()).isEqualTo(APP);
        assertThat(req.getValue().adminEmail()).isNull();
    }

    @Test
    @DisplayName("TC-APPT-001 같은 소비앱에 있으면 200 created=false, 다른 소비앱이면 409, 형식 밖이면 400")
    void create_existing_conflict_invalid() {
        when(tenants.findById("acme_co")).thenReturn(Optional.of(tenant("acme_co", APP, "active")));
        when(tenants.findById("lex_co")).thenReturn(Optional.of(tenant("lex_co", "lexflow", "active")));

        assertThat(service.create(APP, "acme_co", "A", null, "actor").created()).isFalse();
        assertThatThrownBy(() -> service.create(APP, "lex_co", "L", null, "actor"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("tenant_id_taken");
        assertThatThrownBy(() -> service.create(APP, "Acme-Co", "A", null, "actor"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("tenant_id_invalid");
        verify(onboarding, never()).provision(any());
    }

    @Test
    @DisplayName("TC-APPT-001 동시에 두 번 와서 늦은 쪽이 실패해도 먼저 만든 것이 있으면 created=false")
    void create_race() {
        when(tenants.findById("acme_co")).thenReturn(Optional.empty(), Optional.of(tenant("acme_co", APP, "active")));
        when(onboarding.provision(any())).thenThrow(new RuntimeException("duplicate key"));

        assertThat(service.create(APP, "acme_co", "A", null, "actor").created()).isFalse();
    }

    @Test
    @DisplayName("TC-APPT-002 다른 소비앱 테넌트는 조회, 정지, 삭제, 키 발급이 404 이고 목록은 자기 소비앱만")
    void other_app_is_hidden() {
        when(tenants.findById("lex_co")).thenReturn(Optional.of(tenant("lex_co", "lexflow", "active")));
        when(tenants.findByDomainApp(APP)).thenReturn(List.of(tenant("acme_co", APP, "active")));

        for (Runnable call : List.<Runnable>of(
                () -> service.get(APP, "lex_co"),
                () -> service.suspend(APP, "lex_co", "a"),
                () -> service.delete(APP, "lex_co", "a"),
                () -> service.issueKey(APP, "lex_co", "k", null, "a"),
                () -> service.usage(APP, "lex_co", null, null))) {
            assertThatThrownBy(call::run).isInstanceOf(ResponseStatusException.class)
                    .hasMessageContaining("tenant_not_found");
        }
        assertThat(service.list(APP)).extracting(m -> m.get("tenant_id")).containsExactly("acme_co");
        verify(onboarding, never()).deprovision(anyString());
    }

    @Test
    @DisplayName("정지는 두 번 불러도 상태 그대로이고 DB 연결은 한 번만 뗀다")
    void suspend_idempotent() {
        TenantEntity t = tenant("acme_co", APP, "active");
        when(tenants.findById("acme_co")).thenReturn(Optional.of(t));

        service.suspend(APP, "acme_co", "a");
        Map<String, Object> again = service.suspend(APP, "acme_co", "a");

        assertThat(again).containsEntry("status", "suspended");
        verify(dataSources).removeTenantDataSource("acme_co");
    }

    @Test
    @DisplayName("삭제하면 키를 끄고 테넌트를 지우고 공용 실행기의 회사 계정 폴더를 지우라고 넘긴다")
    void delete_cleans_keys_and_runner_folders() {
        when(tenants.findById("acme_co")).thenReturn(Optional.of(tenant("acme_co", APP, "active")));
        ApiKeyEntity k = new ApiKeyEntity();
        k.setActive(true);
        when(keys.findAllByTenantIdAndIsActiveTrueOrderByCreatedAtDesc("acme_co")).thenReturn(List.of(k));

        service.delete(APP, "acme_co", "a");

        assertThat(k.isActive()).isFalse();
        org.mockito.InOrder order = org.mockito.Mockito.inOrder(sharedRunners, onboarding);
        order.verify(sharedRunners).deleteCompanyAccounts(APP, "acme_co");
        order.verify(onboarding).deprovision("acme_co");
    }

    @Test
    @DisplayName("TC-APPT-005 기간이 없으면 이번 달 한 줄, 12달 넘으면 400, 정지한 테넌트는 테넌트 DB 를 읽지 않아 네 칸이 null")
    void usage_rules() {
        when(tenants.findById("acme_co")).thenReturn(Optional.of(tenant("acme_co", APP, "suspended")));

        Map<String, Object> out = service.usage(APP, "acme_co", null, null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> months = (List<Map<String, Object>>) out.get("months");
        assertThat(months).hasSize(1);
        assertThat(months.get(0)).containsEntry("year_month", "2026-12").containsEntry("input_tokens", null)
                .containsEntry("workflow_runs", null).containsEntry("workflow_failed", null);
        verify(dataSources, never()).getTenantDataSource(anyString());

        assertThatThrownBy(() -> service.usage(APP, "acme_co", "2025-01", "2026-01"))
                .hasMessageContaining("usage_period_too_long");
        assertThat(((List<?>) service.usage(APP, "acme_co", "2025-02", "2026-01").get("months"))).hasSize(12);
        assertThatThrownBy(() -> service.usage(APP, "acme_co", "2026-05", "2026-01"))
                .hasMessageContaining("usage_period_invalid");
    }

    @Test
    @DisplayName("TC-APPT-005 토큰은 그 달 사용 기록 합, 실행은 소비앱이 시작한 워크플로우만(대화 실행, 하위 실행 제외)")
    void usage_countsTokensAndTopLevelWorkflowRunsOfTheMonth() {
        org.h2.jdbcx.JdbcDataSource ds = new org.h2.jdbcx.JdbcDataSource();
        ds.setURL("jdbc:h2:mem:cr217usage;MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        org.springframework.jdbc.core.JdbcTemplate jdbc = new org.springframework.jdbc.core.JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE usage_logs (input_tokens INT, output_tokens INT, created_at TIMESTAMP WITH TIME ZONE)");
        jdbc.execute("CREATE TABLE workflow_runs (workflow_id VARCHAR(50), parent_run_id VARCHAR(50), status VARCHAR(20), "
                + "started_at TIMESTAMP WITH TIME ZONE)");
        jdbc.update("INSERT INTO usage_logs VALUES (10, 100, TIMESTAMP WITH TIME ZONE '2026-12-01 00:30:00+09:00')");
        jdbc.update("INSERT INTO usage_logs VALUES (5, 50, TIMESTAMP WITH TIME ZONE '2026-12-31 23:30:00+09:00')");
        jdbc.update("INSERT INTO usage_logs VALUES (7, 70, TIMESTAMP WITH TIME ZONE '2026-11-30 23:30:00+09:00')");
        jdbc.update("INSERT INTO workflow_runs VALUES ('wf1', NULL, 'completed', TIMESTAMP WITH TIME ZONE '2026-12-02 10:00:00+09:00')");
        jdbc.update("INSERT INTO workflow_runs VALUES ('wf1', NULL, 'failed', TIMESTAMP WITH TIME ZONE '2026-12-03 10:00:00+09:00')");
        jdbc.update("INSERT INTO workflow_runs VALUES ('wf2', 'r1', 'failed', TIMESTAMP WITH TIME ZONE '2026-12-03 10:00:00+09:00')");
        jdbc.update("INSERT INTO workflow_runs VALUES (NULL, NULL, 'FAILED', TIMESTAMP WITH TIME ZONE '2026-12-04 10:00:00+09:00')");
        when(tenants.findById("acme_co")).thenReturn(Optional.of(tenant("acme_co", APP, "active")));
        when(dataSources.getTenantDataSource("acme_co")).thenReturn(ds);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> months = (List<Map<String, Object>>) service.usage(APP, "acme_co", null, null).get("months");

        assertThat(months.get(0)).containsEntry("input_tokens", 15L).containsEntry("output_tokens", 150L)
                .containsEntry("workflow_runs", 2L).containsEntry("workflow_failed", 1L);
    }
}
