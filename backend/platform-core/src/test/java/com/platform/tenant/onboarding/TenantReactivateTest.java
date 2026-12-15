package com.platform.tenant.onboarding;

import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.SubscriptionRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.plan.SubscriptionPlanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("정지한 테넌트 다시 켜기 (CR-250)")
class TenantReactivateTest {

    private TenantRepository tenants;
    private TenantDataSourceManager connections;
    private TenantOnboardingService service;

    @BeforeEach
    void setUp() {
        tenants = mock(TenantRepository.class);
        connections = mock(TenantDataSourceManager.class);
        service = new TenantOnboardingService(tenants, mock(SubscriptionRepository.class), connections,
                mock(JdbcTemplate.class), mock(SubscriptionPlanService.class));
    }

    @Test
    @DisplayName("TC-APPT-007 연결을 만든 뒤에 active 로 저장한다")
    void connectsBeforeSaving() {
        TenantEntity tenant = tenant("suspended");
        connects(true);

        assertThat(service.reactivate(tenant)).isTrue();

        assertThat(tenant.getStatus()).isEqualTo("active");
        InOrder order = inOrder(connections, tenants);
        order.verify(connections).connectIfAbsent(anyString(), anyString(), anyInt(), anyString(), anyString(), any());
        order.verify(tenants).save(tenant);
    }

    @Test
    @DisplayName("TC-APPT-008 연결하지 못하면 상태를 저장하지 않는다")
    void staysSuspendedWithoutConnection() {
        TenantEntity tenant = tenant("suspended");
        when(connections.connectIfAbsent(anyString(), anyString(), anyInt(), anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("refused"));

        assertThatThrownBy(() -> service.reactivate(tenant)).hasMessage("refused");

        assertThat(tenant.getStatus()).isEqualTo("suspended");
        verify(tenants, never()).save(any());
    }

    @Test
    @DisplayName("TC-APPT-008 상태를 저장하지 못하면 이번에 만든 연결을 닫는다")
    void closesConnectionWhenSaveFails() {
        connects(true);
        when(tenants.save(any())).thenThrow(new IllegalStateException("master down"));

        assertThatThrownBy(() -> service.reactivate(tenant("suspended"))).hasMessage("master down");

        verify(connections).removeTenantDataSource("acme_co");
    }

    @Test
    @DisplayName("TC-APPT-009 이미 active 면 연결만 확인하고, 다시 만들었을 때만 바뀐 것으로 본다")
    void activeTenantOnlyReconnects() {
        connects(true);
        assertThat(service.reactivate(tenant("active"))).isTrue();

        connects(false);
        assertThat(service.reactivate(tenant("active"))).isFalse();

        verify(tenants, never()).save(any());
    }

    private void connects(boolean created) {
        when(connections.connectIfAbsent(anyString(), anyString(), anyInt(), anyString(), anyString(), any()))
                .thenReturn(created);
    }

    private static TenantEntity tenant(String status) {
        TenantEntity tenant = new TenantEntity();
        tenant.setId("acme_co");
        tenant.setStatus(status);
        tenant.setDbHost("localhost");
        tenant.setDbPort(5432);
        tenant.setDbName("aimbase_acme_co");
        tenant.setDbUsername("platform");
        return tenant;
    }
}
