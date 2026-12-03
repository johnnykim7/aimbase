package com.platform.tenant.onboarding;

/**
 * 테넌트 생성 요청 DTO.
 */
public record TenantOnboardingRequest(
    String tenantId,
    String appId,       // 소속 App(소비앱) ID — nullable for legacy tenants
    String name,
    String adminEmail,
    String initialAdminPassword,
    String plan,        // free, starter, pro, enterprise
    String dbHost,
    int dbPort,
    String dbUsername,
    String dbPassword,
    String domainApp
) {
    public TenantOnboardingRequest(String tenantId, String appId, String name, String adminEmail,
                                   String initialAdminPassword, String plan, String dbHost, int dbPort,
                                   String dbUsername, String dbPassword) {
        this(tenantId, appId, name, adminEmail, initialAdminPassword, plan, dbHost, dbPort, dbUsername, dbPassword, null);
    }

    /** 관리자 사용자를 두지 않는 소비앱 회사 테넌트(CR-217 PRD-675). domain_app 은 처음부터 넣어 다시 부르기에서 주인을 가린다. */
    public static TenantOnboardingRequest forAppPrepare(
            String tenantId, String name, String plan, String domainApp,
            String dbHost, int dbPort, String dbUsername, String dbPassword) {
        return new TenantOnboardingRequest(
            tenantId, null, name, null, null, plan, dbHost, dbPort, dbUsername, dbPassword, domainApp);
    }

    public static TenantOnboardingRequest withLocalDb(
            String tenantId, String appId, String name, String adminEmail,
            String initialAdminPassword, String plan,
            String dbHost, int dbPort, String dbUsername, String dbPassword) {
        return new TenantOnboardingRequest(
            tenantId, appId, name, adminEmail, initialAdminPassword, plan,
            dbHost, dbPort, dbUsername, dbPassword
        );
    }
}
