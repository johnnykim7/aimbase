package com.platform.api;

import com.platform.auth.JwtProvider;
import com.platform.auth.UserPrincipal;
import com.platform.domain.master.SubscriptionEntity;
import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.SubscriptionRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.repository.master.TenantUsageSummaryRepository;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.migration.TenantMigrationInfo;
import com.platform.tenant.migration.TenantMigrationResult;
import com.platform.tenant.migration.TenantMigrationRunner;
import com.platform.tenant.onboarding.TenantOnboardingRequest;
import com.platform.tenant.onboarding.TenantOnboardingResult;
import com.platform.tenant.onboarding.TenantOnboardingService;
import com.platform.tenant.plan.SubscriptionPlanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 슈퍼어드민 전용 플랫폼 관리 API.
 * 테넌트 생성/수정/삭제, 구독 쿼터 관리, 전체 사용량 대시보드.
 *
 * /api/v1/platform/** — SecurityConfig에서 ROLE_SUPER_ADMIN 전용으로 설정 예정 (Phase 5)
 * TenantResolver가 이 경로는 TenantContext 설정을 건너뜀 → Master DB만 사용.
 */
@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Platform Admin", description = "슈퍼어드민 전용 플랫폼 관리 API")
public class PlatformController {

    private static final Logger log = LoggerFactory.getLogger(PlatformController.class);

    private final TenantRepository tenantRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final TenantUsageSummaryRepository usageSummaryRepository;
    private final TenantOnboardingService onboardingService;
    private final TenantDataSourceManager dataSourceManager;
    private final TenantMigrationRunner migrationRunner;
    private final JwtProvider jwtProvider;
    private final SubscriptionPlanService planService;

    @Value("${platform.impersonation.ttl-seconds:1800}")
    private long impersonationTtlSeconds;

    @Value("${platform.default-db-host:localhost}")
    private String defaultDbHost;

    @Value("${platform.default-db-port:5432}")
    private int defaultDbPort;

    @Value("${platform.default-db-username:platform}")
    private String defaultDbUsername;

    @Value("${platform.default-db-password:platform}")
    private String defaultDbPassword;

    public PlatformController(TenantRepository tenantRepository,
                               SubscriptionRepository subscriptionRepository,
                               TenantUsageSummaryRepository usageSummaryRepository,
                               TenantOnboardingService onboardingService,
                               TenantDataSourceManager dataSourceManager,
                               TenantMigrationRunner migrationRunner,
                               JwtProvider jwtProvider,
                               SubscriptionPlanService planService) {
        this.tenantRepository = tenantRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.usageSummaryRepository = usageSummaryRepository;
        this.onboardingService = onboardingService;
        this.dataSourceManager = dataSourceManager;
        this.migrationRunner = migrationRunner;
        this.jwtProvider = jwtProvider;
        this.planService = planService;
    }

    // ─── Tenant CRUD ─────────────────────────────────────────────────

    @GetMapping("/tenants")
    @Operation(summary = "테넌트 목록 조회")
    public ApiResponse<List<TenantEntity>> listTenants(
            @RequestParam(required = false) String status,
            @RequestParam(required = false, name = "domain_app") String domainApp) {
        // CR-023: 소비앱별 필터링
        if (domainApp != null) {
            return ApiResponse.ok(tenantRepository.findByDomainApp(domainApp));
        }
        if (status != null) {
            return ApiResponse.ok(tenantRepository.findByStatus(status));
        }
        return ApiResponse.ok(tenantRepository.findAll());
    }

    @PostMapping("/tenants")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "테넌트 생성 (자동 프로비저닝)")
    public ApiResponse<TenantOnboardingResult> createTenant(@Valid @RequestBody TenantCreateRequest request) {
        // CR-217 BIZ-322: DB 이름에 그대로 붙으므로 형식을 먼저 막는다.
        if (!com.platform.tenant.TenantIdFormat.isPlatformId(request.tenantId())) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "tenant_id_invalid");
        }
        if (tenantRepository.existsById(request.tenantId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Tenant already exists: " + request.tenantId());
        }

        TenantOnboardingRequest onboardingRequest = TenantOnboardingRequest.withLocalDb(
            request.tenantId(),
            request.appId(),
            request.name(),
            request.adminEmail(),
            request.initialAdminPassword(),
            request.plan(),
            defaultDbHost, defaultDbPort, defaultDbUsername, defaultDbPassword
        );

        TenantOnboardingResult result = onboardingService.provision(onboardingRequest);

        // CR-023: 소비앱 메타데이터 설정
        if (request.domainApp() != null && !request.domainApp().isBlank()) {
            tenantRepository.findById(request.tenantId()).ifPresent(t -> {
                t.setDomainApp(request.domainApp());
                tenantRepository.save(t);
            });
        }

        return ApiResponse.ok(result);
    }

    @GetMapping("/tenants/{id}")
    @Operation(summary = "테넌트 상세 조회")
    public ApiResponse<Map<String, Object>> getTenant(@PathVariable String id) {
        TenantEntity tenant = tenantRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found: " + id));

        SubscriptionEntity subscription = subscriptionRepository.findByTenantId(id).orElse(null);
        List<?> usageHistory = usageSummaryRepository.findByPkTenantId(id);

        return ApiResponse.ok(Map.of(
            "tenant", tenant,
            "subscription", subscription != null ? subscription : Map.of(),
            "usageHistory", usageHistory
        ));
    }

    /**
     * CR-096: 테넌트 임퍼소네이션 — super admin 이 대상 테넌트로 '들어가서' 화면 전체를 본다.
     * 대상 tenant_id 를 claim 에 박은 단기(기본 30분) access 토큰을 발급한다.
     * 이 토큰은 일반 API 호출 시 X-Tenant-Id 헤더와 일치하므로 JwtAuthenticationFilter:118 의
     * cross-tenant 사칭 가드(CR-086)를 합법적으로 통과한다. 헤더 가드 자체는 무변경.
     * 본 엔드포인트는 SecurityConfig 에서 ROLE_SUPER_ADMIN 전용(/platform/**)으로 이미 보호된다.
     */
    @PostMapping("/tenants/{id}/impersonate")
    @Operation(summary = "테넌트 임퍼소네이션 — 대상 테넌트 access 토큰 발급 (Super Admin 전용)")
    public ApiResponse<Map<String, Object>> impersonateTenant(@PathVariable String id) {
        TenantEntity tenant = tenantRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found: " + id));

        if (!"active".equals(tenant.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Tenant is not active (status=" + tenant.getStatus() + ")");
        }

        UserPrincipal admin = currentPrincipal();

        String token = jwtProvider.generateImpersonationToken(
            admin.getId(), admin.getEmail(), tenant.getId(), impersonationTtlSeconds);

        // CR-096 감사: 누가/어느 테넌트로 임퍼소네이션했는지 구조화 로그로 추적 (BIZ-020).
        // platform 경로는 TenantContext 가 없어 테넌트 DB audit_logs 를 쓸 수 없으므로 SLF4J 로 남긴다.
        log.warn("[AUDIT][IMPERSONATE] admin='{}' (id={}) → tenant='{}' (name='{}') ttl={}s",
            admin.getEmail(), admin.getId(), tenant.getId(), tenant.getName(), impersonationTtlSeconds);

        Map<String, Object> response = new java.util.HashMap<>();
        response.put("access_token", token);
        response.put("token_type", "Bearer");
        response.put("tenant_id", tenant.getId());
        response.put("tenant_name", tenant.getName());
        response.put("impersonating", true);
        response.put("expires_in", impersonationTtlSeconds);
        return ApiResponse.ok(response);
    }

    private UserPrincipal currentPrincipal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof UserPrincipal principal)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        return principal;
    }

    @PutMapping("/tenants/{id}")
    @Operation(summary = "테넌트 정보 수정")
    public ApiResponse<TenantEntity> updateTenant(@PathVariable String id,
                                                    @RequestBody TenantUpdateRequest request) {
        TenantEntity tenant = tenantRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found: " + id));

        if (request.name() != null) tenant.setName(request.name());
        if (request.adminEmail() != null) tenant.setAdminEmail(request.adminEmail());
        if (request.domainApp() != null) tenant.setDomainApp(request.domainApp()); // CR-023
        return ApiResponse.ok(tenantRepository.save(tenant));
    }

    @PostMapping("/tenants/{id}/suspend")
    @Operation(summary = "테넌트 중지")
    public ApiResponse<Map<String, String>> suspendTenant(@PathVariable String id) {
        TenantEntity tenant = tenantRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found: " + id));

        tenant.setStatus("suspended");
        tenantRepository.save(tenant);

        // DataSource 캐시에서 제거 — 이후 요청 자동 거부
        dataSourceManager.removeTenantDataSource(id);

        return ApiResponse.ok(Map.of("status", "suspended", "tenantId", id));
    }

    @PostMapping("/tenants/{id}/activate")
    @Operation(summary = "테넌트 활성화")
    public ApiResponse<Map<String, String>> activateTenant(@PathVariable String id) {
        TenantEntity tenant = tenantRepository.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tenant not found: " + id));

        tenant.setStatus("active");
        tenantRepository.save(tenant);

        // DataSource 다시 등록
        dataSourceManager.addTenantDataSource(
            id,
            tenant.getDbHost(), tenant.getDbPort(), tenant.getDbName(),
            tenant.getDbUsername(), tenant.getDbPasswordEncrypted()
        );

        return ApiResponse.ok(Map.of("status", "active", "tenantId", id));
    }

    @DeleteMapping("/tenants/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "테넌트 삭제 (DB 포함 완전 삭제)")
    public void deleteTenant(@PathVariable String id) {
        onboardingService.deprovision(id);
    }

    // ─── Subscription / Quota ────────────────────────────────────────

    @GetMapping("/plans")
    @Operation(summary = "플랜 목록과 플랜별 분당 요청 한도, 채팅 분당 요청 한도 (CR-191, CR-205)")
    public ApiResponse<SubscriptionPlanService.PlanCatalog> listPlans() {
        return ApiResponse.ok(planService.catalog());
    }

    @GetMapping("/subscriptions")
    @Operation(summary = "구독 목록 조회")
    public ApiResponse<List<SubscriptionEntity>> listSubscriptions() {
        return ApiResponse.ok(subscriptionRepository.findAll());
    }

    @PutMapping("/subscriptions/{tenantId}")
    @Operation(summary = "테넌트 쿼터/플랜 변경")
    public ApiResponse<SubscriptionEntity> updateSubscription(
            @PathVariable String tenantId,
            @RequestBody SubscriptionUpdateRequest request) {
        if (request.apiRpmLimit() != null) requireRpmLimit(request.apiRpmLimit(), "apiRpmLimit");
        if (request.chatRpmLimit() != null) requireRpmLimit(request.chatRpmLimit(), "chatRpmLimit");
        String plan = request.plan() != null ? planService.requireKnown(request.plan()) : null;
        Integer planRpmLimit = plan != null ? planService.rpmLimit(plan) : null;
        Integer planChatRpmLimit = plan != null ? planService.chatRpmLimit(plan) : null;

        SubscriptionEntity sub = subscriptionRepository.findByTenantId(tenantId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                "Subscription not found for tenant: " + tenantId));

        if (plan != null) {
            // BIZ-153: 다른 플랜으로 옮길 때만 그 플랜의 한도로 바꾼다. 같은 플랜을 다시 보내면 손으로 맞춘 한도를 지킨다.
            if (!plan.equals(sub.getPlan())) {
                sub.setApiRpmLimit(planRpmLimit);
                sub.setChatRpmLimit(planChatRpmLimit);
            }
            sub.setPlan(plan);
        }
        if (request.llmMonthlyTokenQuota() != null) sub.setLlmMonthlyTokenQuota(request.llmMonthlyTokenQuota());
        if (request.maxConnections() != null) sub.setMaxConnections(request.maxConnections());
        if (request.maxKnowledgeSources() != null) sub.setMaxKnowledgeSources(request.maxKnowledgeSources());
        if (request.maxWorkflows() != null) sub.setMaxWorkflows(request.maxWorkflows());
        if (request.storageGb() != null) sub.setStorageGb(request.storageGb());
        if (request.apiRpmLimit() != null) sub.setApiRpmLimit(request.apiRpmLimit().intValue());
        if (request.chatRpmLimit() != null) sub.setChatRpmLimit(request.chatRpmLimit().intValue());

        return ApiResponse.ok(subscriptionRepository.save(sub));
    }

    /**
     * 0 은 무제한이라 받는다(BIZ-142). 정수 칸으로 받으면 요청 본문 해석이 소수의 뒷자리를 버려
     * 1.5 가 1 로 저장되므로 십진수로 받아 여기서 거른다.
     */
    private static void requireRpmLimit(BigDecimal value, String field) {
        boolean isInt = value.signum() >= 0
            && value.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) <= 0
            && value.stripTrailingZeros().scale() <= 0;
        if (!isInt) {
            throw new IllegalArgumentException(field + " must be an integer of 0 or greater.");
        }
    }

    // ─── Usage Dashboard ─────────────────────────────────────────────

    @GetMapping("/usage")
    @Operation(summary = "전체 플랫폼 사용량 대시보드")
    public ApiResponse<Map<String, Object>> getUsageDashboard() {
        long totalTenants = tenantRepository.count();
        long activeTenants = tenantRepository.findByStatus("active").size();
        long totalSubscriptions = subscriptionRepository.count();

        return ApiResponse.ok(Map.of(
            "totalTenants", totalTenants,
            "activeTenants", activeTenants,
            "suspendedTenants", totalTenants - activeTenants,
            "totalSubscriptions", totalSubscriptions
        ));
    }

    // ─── CR-066: Tenant Flyway 자동 재실행 ────────────────────────────

    @PostMapping("/tenants/migrate")
    @Operation(summary = "테넌트 DB Flyway 일괄 마이그레이션 (CR-066)",
            description = "활성 테넌트(기본) 또는 지정 테넌트 목록에 대해 Flyway.migrate() 를 일괄 실행한다. "
                    + "1개 테넌트 실패는 격리되어 나머지 진행. dryRun=true 면 pending 카운트만 반환.")
    public ApiResponse<TenantMigrationResult> migrateTenants(@RequestBody(required = false) TenantMigrateRequest request) {
        boolean dryRun = request != null && Boolean.TRUE.equals(request.dryRun());
        List<String> tenantIds = (request != null) ? request.tenantIds() : null;

        TenantMigrationResult result = (tenantIds == null || tenantIds.isEmpty())
                ? migrationRunner.migrateAll(dryRun)
                : migrationRunner.migrate(tenantIds, dryRun);
        return ApiResponse.ok(result);
    }

    @GetMapping("/tenants/{id}/migrations")
    @Operation(summary = "테넌트 DB Flyway 마이그레이션 현황 (CR-066)",
            description = "flyway_schema_history 기반 적용 이력 + 대기 중(pending) 버전 목록 조회.")
    public ApiResponse<TenantMigrationInfo> getTenantMigrations(@PathVariable String id) {
        try {
            return ApiResponse.ok(migrationRunner.describe(id));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    // ─── Request Records ─────────────────────────────────────────────

    public record TenantCreateRequest(
        @NotBlank String tenantId,
        String appId,
        @NotBlank String name,
        @NotBlank String adminEmail,
        @NotBlank String initialAdminPassword,
        String plan,
        String domainApp // CR-023
    ) {}

    public record TenantUpdateRequest(
        String name,
        String adminEmail,
        String domainApp // CR-023
    ) {}

    public record SubscriptionUpdateRequest(
        String plan,
        Long llmMonthlyTokenQuota,
        Integer maxConnections,
        Integer maxKnowledgeSources,
        Integer maxWorkflows,
        Integer storageGb,
        BigDecimal apiRpmLimit,
        BigDecimal chatRpmLimit
    ) {}

    /** CR-066: 테넌트 일괄 마이그레이션 요청. body 생략 시 활성 테넌트 전체, dryRun=false 적용. */
    public record TenantMigrateRequest(
        List<String> tenantIds,
        Boolean dryRun
    ) {}
}
