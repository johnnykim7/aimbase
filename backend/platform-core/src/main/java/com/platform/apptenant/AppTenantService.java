package com.platform.apptenant;

import com.platform.auth.ApiKeyIssuer;
import com.platform.domain.master.ApiKeyEntity;
import com.platform.domain.master.SubscriptionEntity;
import com.platform.domain.master.TenantEntity;
import com.platform.repository.master.ApiKeyRepository;
import com.platform.repository.master.SubscriptionRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.sharedrunner.SharedRunnerService;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.tenant.TenantIdFormat;
import com.platform.tenant.onboarding.TenantOnboardingRequest;
import com.platform.tenant.onboarding.TenantOnboardingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import com.platform.api.ErrorCodeException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.sql.DataSource;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CR-217 PRD-675: 소비앱 회사 준비 창구.
 *
 * <p>회사 준비 키의 소비앱 테넌트만 다룬다(BIZ-321). 다른 소비앱 테넌트는 없는 것처럼 404 로 답해 있음을 드러내지 않는다.
 * 같은 ID 를 다시 만들면 이미 있음으로 받아 소비앱이 실패한 단계부터 다시 부를 수 있게 한다.</p>
 */
@Service
public class AppTenantService {

    private static final Logger log = LoggerFactory.getLogger(AppTenantService.class);
    private static final int MAX_USAGE_MONTHS = 12;

    private final TenantRepository tenantRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyIssuer apiKeyIssuer;
    private final TenantOnboardingService onboardingService;
    private final TenantDataSourceManager dataSourceManager;
    private final SharedRunnerService sharedRunners;
    private final Clock clock;

    @Value("${platform.default-db-host:localhost}")
    private String defaultDbHost;
    @Value("${platform.default-db-port:5432}")
    private int defaultDbPort;
    @Value("${platform.default-db-username:platform}")
    private String defaultDbUsername;
    @Value("${platform.default-db-password:platform}")
    private String defaultDbPassword;

    @org.springframework.beans.factory.annotation.Autowired
    public AppTenantService(TenantRepository tenantRepository,
                            SubscriptionRepository subscriptionRepository,
                            ApiKeyRepository apiKeyRepository,
                            ApiKeyIssuer apiKeyIssuer,
                            TenantOnboardingService onboardingService,
                            TenantDataSourceManager dataSourceManager,
                            SharedRunnerService sharedRunners) {
        this(tenantRepository, subscriptionRepository, apiKeyRepository, apiKeyIssuer,
                onboardingService, dataSourceManager, sharedRunners, Clock.system(ZoneId.systemDefault()));
    }

    /**
     * 시계의 시간대로 달의 경계를 정한다. 토큰과 실행 수가 같은 경계로 세어진다.
     */
    AppTenantService(TenantRepository tenantRepository,
                     SubscriptionRepository subscriptionRepository,
                     ApiKeyRepository apiKeyRepository,
                     ApiKeyIssuer apiKeyIssuer,
                     TenantOnboardingService onboardingService,
                     TenantDataSourceManager dataSourceManager,
                     SharedRunnerService sharedRunners,
                     Clock clock) {
        this.tenantRepository = tenantRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.apiKeyIssuer = apiKeyIssuer;
        this.onboardingService = onboardingService;
        this.dataSourceManager = dataSourceManager;
        this.sharedRunners = sharedRunners;
        this.clock = clock;
    }

    /** 만든 결과. {@code created=false} 면 같은 소비앱에 이미 있던 테넌트다. */
    public record Created(Map<String, Object> tenant, boolean created) {}

    public Created create(String domainApp, String tenantId, String name, String plan, String actor) {
        if (!TenantIdFormat.isAppPrepareId(tenantId)) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "tenant_id_invalid");
        }
        if (name == null || name.isBlank()) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "name_required");
        }
        TenantEntity existing = tenantRepository.findById(tenantId).orElse(null);
        if (existing != null) {
            if (!domainApp.equals(existing.getDomainApp())) {
                throw new ErrorCodeException(HttpStatus.CONFLICT, "tenant_id_taken");
            }
            return new Created(view(existing), false);
        }
        try {
            onboardingService.provision(TenantOnboardingRequest.forAppPrepare(
                    tenantId, name, plan, domainApp,
                    defaultDbHost, defaultDbPort, defaultDbUsername, defaultDbPassword));
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            // 동시에 같은 ID 로 두 번 오면 늦은 쪽은 키 충돌로 실패한다. 그 사이 먼저 온 쪽이 만들었으면 이미 있음으로 답한다.
            TenantEntity raced = tenantRepository.findById(tenantId).orElse(null);
            if (raced != null && domainApp.equals(raced.getDomainApp()) && "active".equals(raced.getStatus())) {
                return new Created(view(raced), false);
            }
            log.error("[CR-217] 회사 테넌트 만들기 실패: tenant={}, {}", tenantId, e.getMessage());
            throw new ErrorCodeException(HttpStatus.INTERNAL_SERVER_ERROR, "tenant_provision_failed");
        }
        audit(actor, domainApp, "CREATE", tenantId);
        return new Created(view(owned(domainApp, tenantId)), true);
    }

    public List<Map<String, Object>> list(String domainApp) {
        return tenantRepository.findByDomainApp(domainApp).stream().map(this::view).toList();
    }

    public Map<String, Object> get(String domainApp, String tenantId) {
        return view(owned(domainApp, tenantId));
    }

    public Map<String, Object> suspend(String domainApp, String tenantId, String actor) {
        TenantEntity tenant = owned(domainApp, tenantId);
        if (!"suspended".equals(tenant.getStatus())) {
            tenant.setStatus("suspended");
            tenantRepository.save(tenant);
            dataSourceManager.removeTenantDataSource(tenantId);
            audit(actor, domainApp, "SUSPEND", tenantId);
        }
        return Map.of("tenant_id", tenantId, "status", tenant.getStatus());
    }

    public Map<String, Object> activate(String domainApp, String tenantId, String actor) {
        TenantEntity tenant = owned(domainApp, tenantId);
        if (!"active".equals(tenant.getStatus())) {
            tenant.setStatus("active");
            tenantRepository.save(tenant);
            dataSourceManager.addTenantDataSource(tenantId, tenant.getDbHost(), tenant.getDbPort(),
                    tenant.getDbName(), tenant.getDbUsername(), tenant.getDbPasswordEncrypted());
            audit(actor, domainApp, "ACTIVATE", tenantId);
        }
        return Map.of("tenant_id", tenantId, "status", tenant.getStatus());
    }

    public void delete(String domainApp, String tenantId, String actor) {
        owned(domainApp, tenantId);
        for (ApiKeyEntity key : apiKeyRepository.findAllByTenantIdAndIsActiveTrueOrderByCreatedAtDesc(tenantId)) {
            key.setActive(false);
            apiKeyRepository.save(key);
        }
        // 지운 회사의 계정(1년 토큰, Codex 로그인)이 실행기에 남지 않게 한다. 실행기가 꺼져 있어도 테넌트는 지운다.
        // 테넌트 삭제보다 먼저 불러, 삭제가 중간에 실패해 다시 부를 때도 폴더가 남지 않게 한다.
        sharedRunners.deleteCompanyAccounts(domainApp, tenantId);
        onboardingService.deprovision(tenantId);
        audit(actor, domainApp, "DELETE", tenantId);
    }

    public Map<String, Object> issueKey(String domainApp, String tenantId, String name, OffsetDateTime expiresAt,
                                        String actor) {
        owned(domainApp, tenantId);
        if (name == null || name.isBlank()) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "name_required");
        }
        ApiKeyIssuer.Issued issued = apiKeyIssuer.issue(name, domainApp, tenantId, null, expiresAt, actor);
        Map<String, Object> out = keyView(issued.entity());
        out.put("key", issued.rawKey());
        out.put("tenant_id", tenantId);
        audit(actor, domainApp, "ISSUE_KEY:" + issued.entity().getKeyPrefix(), tenantId);
        return out;
    }

    public List<Map<String, Object>> listKeys(String domainApp, String tenantId) {
        owned(domainApp, tenantId);
        return apiKeyRepository.findAllByTenantIdAndIsActiveTrueOrderByCreatedAtDesc(tenantId).stream()
                .map(this::keyView).toList();
    }

    public void revokeKey(String domainApp, String tenantId, String keyId, String actor) {
        owned(domainApp, tenantId);
        ApiKeyEntity key = apiKeyRepository.findById(keyId)
                .filter(k -> tenantId.equals(k.getTenantId()) && k.isActive())
                .orElseThrow(() -> new ErrorCodeException(HttpStatus.NOT_FOUND, "api_key_not_found"));
        key.setActive(false);
        apiKeyRepository.save(key);
        audit(actor, domainApp, "REVOKE_KEY:" + key.getKeyPrefix(), tenantId);
    }

    public Map<String, Object> usage(String domainApp, String tenantId, String from, String to) {
        TenantEntity tenant = owned(domainApp, tenantId);
        YearMonth now = YearMonth.now(clock);
        YearMonth start = parseMonth(from, now);
        YearMonth end = parseMonth(to, from == null ? now : start);
        if (end.isBefore(start)) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "usage_period_invalid");
        }
        if (start.plusMonths(MAX_USAGE_MONTHS - 1L).isBefore(end)) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "usage_period_too_long");
        }
        // 토큰과 실행 기록은 테넌트 DB 에 있다. 정지하면 그 DB 연결을 내려 두므로 읽지 않는다.
        DataSource tenantDs = "active".equals(tenant.getStatus()) ? dataSourceManager.getTenantDataSource(tenantId) : null;
        List<Map<String, Object>> months = new ArrayList<>();
        for (YearMonth m = start; !m.isAfter(end); m = m.plusMonths(1)) {
            long[] used = tenantDs != null ? monthUsage(tenantDs, m) : null;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("year_month", m.toString());
            row.put("input_tokens", used != null ? used[0] : null);
            row.put("output_tokens", used != null ? used[1] : null);
            row.put("workflow_runs", used != null ? used[2] : null);
            row.put("workflow_failed", used != null ? used[3] : null);
            months.add(row);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("tenant_id", tenantId);
        out.put("months", months);
        return out;
    }

    /**
     * 그 달의 입력, 출력 토큰(usage_logs, 모델 호출마다 한 줄)과 소비앱이 시작한 워크플로우 실행 수, 실패 수.
     * 대화 실행(workflow_id 없음)과 단계가 띄운 하위 실행(parent_run_id 있음)은 세지 않는다.
     */
    long[] monthUsage(DataSource ds, YearMonth month) {
        ZoneId zone = clock.getZone();
        OffsetDateTime from = month.atDay(1).atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toOffsetDateTime();
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        long[] tokens = jdbc.queryForObject(
                "SELECT COALESCE(SUM(input_tokens), 0), COALESCE(SUM(output_tokens), 0) FROM usage_logs "
                        + "WHERE created_at >= ? AND created_at < ?",
                (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)}, from, to);
        long[] runs = jdbc.queryForObject(
                "SELECT COUNT(*), COUNT(*) FILTER (WHERE status = 'failed') FROM workflow_runs "
                        + "WHERE workflow_id IS NOT NULL AND parent_run_id IS NULL "
                        + "AND started_at >= ? AND started_at < ?",
                (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)}, from, to);
        return new long[]{tokens[0], tokens[1], runs[0], runs[1]};
    }

    private static YearMonth parseMonth(String value, YearMonth fallback) {
        if (value == null || value.isBlank()) return fallback;
        try {
            return YearMonth.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "usage_period_invalid");
        }
    }

    /** 이 소비앱의 테넌트. 없거나 다른 소비앱 것이면 있는지 드러내지 않고 404. */
    private TenantEntity owned(String domainApp, String tenantId) {
        return tenantRepository.findById(tenantId)
                .filter(t -> domainApp.equals(t.getDomainApp()))
                .orElseThrow(() -> new ErrorCodeException(HttpStatus.NOT_FOUND, "tenant_not_found"));
    }

    private Map<String, Object> view(TenantEntity t) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tenant_id", t.getId());
        m.put("name", t.getName());
        m.put("domain_app", t.getDomainApp());
        m.put("status", t.getStatus());
        m.put("plan", subscriptionRepository.findByTenantId(t.getId()).map(SubscriptionEntity::getPlan).orElse(null));
        m.put("created_at", t.getCreatedAt());
        return m;
    }

    private Map<String, Object> keyView(ApiKeyEntity k) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", k.getId());
        m.put("name", k.getName());
        m.put("key_prefix", k.getKeyPrefix());
        m.put("expires_at", k.getExpiresAt());
        m.put("last_used_at", k.getLastUsedAt());
        m.put("created_at", k.getCreatedAt());
        return m;
    }

    /** BIZ-020. 플랫폼 경로라 테넌트 DB 감사표 대신 구조화 기록으로 남긴다(CR-096 과 같은 방식). */
    private static void audit(String actor, String domainApp, String action, String tenantId) {
        log.warn("[AUDIT][APP_TENANT] actor='{}' app='{}' action={} tenant='{}'", actor, domainApp, action, tenantId);
    }
}
