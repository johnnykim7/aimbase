package com.platform.api;

import com.platform.app.AppDataSourceManager;
import com.platform.app.onboarding.AppOnboardingService;
import com.platform.auth.JwtProvider;
import com.platform.config.PlatformSettingsService;
import com.platform.domain.master.AppEntity;
import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.AppRepository;
import com.platform.repository.master.SubscriptionRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.repository.master.TenantUsageSummaryRepository;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.migration.TenantMigrationRunner;
import com.platform.tenant.onboarding.TenantOnboardingService;
import com.platform.tenant.plan.SubscriptionPlanService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("TC-TENANT-254-001 테넌트와 App 응답에 DB 계정이 실리지 않는다 (CR-254, BIZ-372)")
class TenantDbAccountHiddenTest {

    private static final String DB_USER = "db-user-value";
    private static final String DB_HASH = "db-hash-value";

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        TenantEntity tenant = new TenantEntity();
        tenant.setId("t1");
        tenant.setName("회사");
        tenant.setAppId("shop");
        tenant.setDbHost("localhost");
        tenant.setDbName("aimbase_t1");
        tenant.setDbUsername(DB_USER);
        tenant.setDbPasswordEncrypted(DB_HASH);
        AppEntity app = new AppEntity();
        app.setId("shop");
        app.setName("앱");
        app.setDbHost("localhost");
        app.setDbName("aimbase_app_shop");
        app.setDbUsername(DB_USER);
        app.setDbPasswordEncrypted(DB_HASH);

        TenantRepository tenants = mock(TenantRepository.class);
        when(tenants.findAll()).thenReturn(List.of(tenant));
        when(tenants.findByAppId("shop")).thenReturn(List.of(tenant));
        when(tenants.findById("t1")).thenReturn(Optional.of(tenant));
        when(tenants.save(any(TenantEntity.class))).thenAnswer(call -> call.getArgument(0));
        AppRepository apps = mock(AppRepository.class);
        when(apps.findAll()).thenReturn(List.of(app));
        when(apps.findById("shop")).thenReturn(Optional.of(app));
        when(apps.existsById("shop")).thenReturn(true);
        when(apps.save(any(AppEntity.class))).thenAnswer(call -> call.getArgument(0));

        mvc = MockMvcBuilders.standaloneSetup(
                new PlatformController(tenants, mock(SubscriptionRepository.class), mock(TenantUsageSummaryRepository.class),
                        mock(TenantOnboardingService.class), mock(TenantDataSourceManager.class),
                        mock(TenantMigrationRunner.class), mock(JwtProvider.class),
                        new SubscriptionPlanService(mock(PlatformSettingsService.class))),
                new AppPlatformController(apps, tenants, mock(AppOnboardingService.class), mock(AppDataSourceManager.class)),
                new AppAdminController(apps, tenants, mock(TenantOnboardingService.class), mock(TenantDataSourceManager.class)))
                .build();
    }

    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({
            "GET, /api/v1/platform/tenants, aimbase_t1",
            "GET, /api/v1/platform/tenants/t1, aimbase_t1",
            "PUT, /api/v1/platform/tenants/t1, aimbase_t1",
            "GET, /api/v1/platform/apps, aimbase_app_shop",
            "GET, /api/v1/platform/apps/shop, aimbase_app_shop",
            "PUT, /api/v1/platform/apps/shop, aimbase_app_shop",
            "GET, /api/v1/platform/apps/shop/tenants, aimbase_t1",
            "GET, /api/v1/apps/shop/tenants, aimbase_t1",
            "GET, /api/v1/apps/shop/tenants/t1, aimbase_t1",
            "PUT, /api/v1/apps/shop/tenants/t1, aimbase_t1"})
    void dbAccountIsNotInResponse(String method, String path, String dbName) throws Exception {
        String body = mvc.perform(request(HttpMethod.valueOf(method), path)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body)
                .contains("\"dbName\":\"" + dbName + "\"", "\"dbHost\"", "\"status\"", "\"createdAt\"")
                .doesNotContain("dbUsername", "dbPasswordEncrypted", DB_USER, DB_HASH);
    }
}
