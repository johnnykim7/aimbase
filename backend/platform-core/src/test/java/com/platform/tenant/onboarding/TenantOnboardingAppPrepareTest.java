package com.platform.tenant.onboarding;

import com.platform.domain.master.SubscriptionEntity;
import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.SubscriptionRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.plan.SubscriptionPlanService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** CR-217 TC-APPT-003: 회사 준비 창구로 만든 테넌트는 관리자 사용자가 없고 소비앱이 달린다. */
@DisplayName("회사 준비 온보딩 (CR-217, PRD-675)")
class TenantOnboardingAppPrepareTest {

    @Test
    @DisplayName("관리자 없이 만들면 users 와 user_tenant_map 에 쓰지 않는다")
    void no_admin_user() {
        JdbcTemplate master = mock(JdbcTemplate.class);
        DataSource tenantDs = mock(DataSource.class);
        TenantOnboardingService service = new TenantOnboardingService(mock(TenantRepository.class),
                mock(SubscriptionRepository.class), mock(TenantDataSourceManager.class), master,
                mock(SubscriptionPlanService.class));

        service.seedInitialData(tenantDs, TenantOnboardingRequest.forAppPrepare("acme_co", "A", null, "bp-office",
                "localhost", 5432, "platform", "platform"));

        verifyNoInteractions(master, tenantDs);
    }

    @Test
    @DisplayName("만든 테넌트에 소비앱이 달린다")
    void domain_app_is_set() {
        TenantRepository tenants = mock(TenantRepository.class);
        SubscriptionRepository subs = mock(SubscriptionRepository.class);
        when(tenants.save(any(TenantEntity.class))).thenAnswer(c -> c.getArgument(0));
        when(subs.save(any(SubscriptionEntity.class))).thenAnswer(c -> c.getArgument(0));
        com.platform.config.PlatformSettingsService settings = mock(com.platform.config.PlatformSettingsService.class);
        java.util.Map<String, String> values = java.util.Map.of("plan.codes", "free,pro", "plan.default", "free",
                "plan.free.api-rpm-limit", "60", "plan.free.chat-rpm-limit", "60");
        when(settings.getString(anyString(), any())).thenAnswer(c ->
                values.getOrDefault(c.getArgument(0, String.class), c.getArgument(1, String.class)));
        SubscriptionPlanService plans = new SubscriptionPlanService(settings);
        TenantOnboardingService service = spy(new TenantOnboardingService(tenants, subs,
                mock(TenantDataSourceManager.class), mock(JdbcTemplate.class), plans));
        doNothing().when(service).prepareTenantDatabase(any(), anyString());

        service.provision(TenantOnboardingRequest.forAppPrepare("acme_co", "A", null, "bp-office",
                "localhost", 5432, "platform", "platform"));

        ArgumentCaptor<TenantEntity> saved = ArgumentCaptor.forClass(TenantEntity.class);
        verify(tenants, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        assertThat(saved.getAllValues().get(0).getDomainApp()).isEqualTo("bp-office");
    }
}
