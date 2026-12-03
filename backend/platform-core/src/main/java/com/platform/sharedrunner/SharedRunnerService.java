package com.platform.sharedrunner;

import com.platform.auth.JwtProvider;
import com.platform.config.PlatformSettingsService;
import com.platform.domain.master.AppSharedRunnerEntity;
import com.platform.domain.master.AppSharedRunnerEntityId;
import com.platform.domain.master.TenantEntity;
import com.platform.llm.adapter.ClaudeCliRunnerClient;
import com.platform.llm.adapter.RunnerCompany;
import com.platform.repository.master.AppSharedRunnerRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.service.AgentEndpoint;
import com.platform.tenant.TenantDataSourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.platform.api.ErrorCodeException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * CR-217 PRD-676, BIZ-322: 소비앱 공용 실행기.
 *
 * <p>회사 테넌트의 CLI 연결이 {@code agent_name} 실행기를 자기 테넌트에 갖고 있지 않으면, 그 테넌트의 소비앱에 지정된
 * 공용 실행기(host 테넌트에 등록된 같은 이름의 실행기)를 쓴다. 이때 실행기에 회사 ID 와 그 회사에 묶인 도구 토큰을 실어
 * 실행기가 회사 계정 폴더를 쓰고 CLI 의 서버 도구가 회사 테넌트를 보게 한다.</p>
 */
@Service
public class SharedRunnerService {

    private static final Logger log = LoggerFactory.getLogger(SharedRunnerService.class);

    public static final String TTL_HOURS_KEY = "cli.shared-runner.mcp-token-ttl-hours";
    static final int DEFAULT_TTL_HOURS = 24;

    private static final String ACTIVE_RUNNER_SQL = """
            SELECT id, runner_endpoint, runner_api_key_hash FROM agent_registry
            WHERE agent_name = ? AND status = 'ACTIVE' AND runner_capability = TRUE
              AND runner_endpoint IS NOT NULL AND runner_endpoint <> ''
            ORDER BY last_heartbeat_at DESC LIMIT 1""";

    /** 공용 경로로 실행기를 부를 때 쓸 값. 실행기 키는 연결 설정이 아니라 공용 실행기 지정의 키다. */
    public record Route(AgentEndpoint endpoint, String runnerApiKey, RunnerCompany company, String hostTenantId) {}

    private final AppSharedRunnerRepository repository;
    private final TenantRepository tenants;
    private final TenantDataSourceManager dataSources;
    private final JwtProvider jwtProvider;
    private final PlatformSettingsService settings;
    private final ClaudeCliRunnerClient runnerClient;

    public SharedRunnerService(AppSharedRunnerRepository repository, TenantRepository tenants,
                               TenantDataSourceManager dataSources, JwtProvider jwtProvider,
                               PlatformSettingsService settings, ClaudeCliRunnerClient runnerClient) {
        this.repository = repository;
        this.tenants = tenants;
        this.dataSources = dataSources;
        this.jwtProvider = jwtProvider;
        this.settings = settings;
        this.runnerClient = runnerClient;
    }

    public List<Map<String, Object>> list() {
        return repository.findAll().stream().map(SharedRunnerService::toView).toList();
    }

    public Map<String, Object> put(String domainApp, String agentName, String hostTenantId, String runnerApiKey,
                                   String actor) {
        if (isBlank(domainApp) || isBlank(agentName)) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "shared_runner_key_required");
        }
        if (isBlank(hostTenantId) || !tenants.existsById(hostTenantId)) {
            throw new ErrorCodeException(HttpStatus.NOT_FOUND, "tenant_not_found");
        }
        if (isBlank(runnerApiKey)) {
            throw new ErrorCodeException(HttpStatus.BAD_REQUEST, "runner_api_key_required");
        }
        AppSharedRunnerEntityId id = new AppSharedRunnerEntityId(domainApp, agentName);
        AppSharedRunnerEntity row = repository.findById(id).orElseGet(() -> {
            AppSharedRunnerEntity e = new AppSharedRunnerEntity();
            e.setPk(id);
            return e;
        });
        row.setHostTenantId(hostTenantId);
        row.setRunnerApiKey(runnerApiKey);
        AppSharedRunnerEntity saved = repository.save(row);
        log.warn("[AUDIT][SHARED_RUNNER] actor='{}' action=PUT app='{}' agent='{}' host='{}'",
                actor, domainApp, agentName, hostTenantId);
        return toView(saved);
    }

    public void delete(String domainApp, String agentName, String actor) {
        AppSharedRunnerEntityId id = new AppSharedRunnerEntityId(domainApp, agentName);
        if (repository.existsById(id)) {
            repository.deleteById(id);
            log.warn("[AUDIT][SHARED_RUNNER] actor='{}' action=DELETE app='{}' agent='{}'", actor, domainApp, agentName);
        }
    }

    /**
     * 공용 경로. 자기 테넌트에 그 이름의 활성 실행기가 없을 때 부른다. 소비앱에 지정이 없으면 비어 있다.
     * 지정은 있는데 host 실행기가 꺼져 있으면 자기 테넌트 경로와 같은 {@code cli_agent_offline} 으로 끊는다.
     */
    public Optional<Route> resolve(String tenantId, String agentName) {
        if (isBlank(tenantId) || isBlank(agentName)) return Optional.empty();
        String domainApp = tenants.findById(tenantId).map(TenantEntity::getDomainApp).orElse(null);
        if (isBlank(domainApp)) return Optional.empty();
        Optional<AppSharedRunnerEntity> row = repository.findById(new AppSharedRunnerEntityId(domainApp, agentName));
        if (row.isEmpty() || tenantId.equals(row.get().getHostTenantId())) return Optional.empty();
        String host = row.get().getHostTenantId();
        AgentEndpoint endpoint = findActiveRunner(host, agentName).orElseThrow(() -> new RuntimeException(
                "cli_agent_offline:agent-name=" + agentName + " (공용 실행기 host=" + host + " 에 활성 실행기가 없음)"));
        String token = jwtProvider.generateRunnerMcpToken(tenantId, agentName, ttlHours() * 3600L);
        return Optional.of(new Route(endpoint, row.get().getRunnerApiKey(), new RunnerCompany(tenantId, token), host));
    }

    /**
     * 회사 테넌트를 지울 때 그 소비앱의 공용 실행기마다 회사 계정 폴더를 지우라고 넘긴다. 실행기가 꺼져 있거나 실패하면 기록만 남기고
     * 테넌트 삭제는 이어 간다. 폴더에는 그 회사 관리자의 로그인 정보가 있어 남은 폴더는 운영자가 지운다.
     */
    public void deleteCompanyAccounts(String domainApp, String tenantId) {
        if (isBlank(domainApp) || isBlank(tenantId)) return;
        for (AppSharedRunnerEntity row : repository.findByPkDomainApp(domainApp)) {
            if (tenantId.equals(row.getHostTenantId())) continue;
            Optional<AgentEndpoint> endpoint = findActiveRunner(row.getHostTenantId(), row.getAgentName());
            if (endpoint.isEmpty()) {
                log.warn("[SHARED_RUNNER] 회사 계정 폴더 삭제 못 함: 실행기 꺼짐 app='{}' agent='{}' tenant='{}'",
                        domainApp, row.getAgentName(), tenantId);
                continue;
            }
            try {
                ClaudeCliRunnerClient.AccountTokenReply reply =
                        runnerClient.deleteCompanyAccount(endpoint.get(), tenantId, row.getRunnerApiKey());
                if (!reply.ok()) {
                    log.warn("[SHARED_RUNNER] 회사 계정 폴더 삭제 실패 agent='{}' tenant='{}' status={} error={}",
                            row.getAgentName(), tenantId, reply.status(), reply.error());
                }
            } catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                log.warn("[SHARED_RUNNER] 회사 계정 폴더 삭제 호출 실패 agent='{}' tenant='{}': {}",
                        row.getAgentName(), tenantId, e.getMessage());
            }
        }
    }

    /** host 테넌트 등록에서 그 이름의 활성 실행기. host 테넌트 DB 가 붙어 있지 않으면(정지 등) 비어 있다. */
    Optional<AgentEndpoint> findActiveRunner(String hostTenantId, String agentName) {
        DataSource ds = dataSources.getTenantDataSource(hostTenantId);
        if (ds == null) return Optional.empty();
        List<AgentEndpoint> rows = new JdbcTemplate(ds).query(ACTIVE_RUNNER_SQL,
                (rs, i) -> new AgentEndpoint(rs.getString("id"), rs.getString("runner_endpoint"),
                        rs.getString("runner_api_key_hash")),
                agentName);
        return rows.stream().findFirst();
    }

    int ttlHours() {
        int hours = settings.getInt(TTL_HOURS_KEY, DEFAULT_TTL_HOURS);
        return hours > 0 ? hours : DEFAULT_TTL_HOURS;
    }

    private static Map<String, Object> toView(AppSharedRunnerEntity e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("domain_app", e.getDomainApp());
        m.put("agent_name", e.getAgentName());
        m.put("host_tenant_id", e.getHostTenantId());
        m.put("created_at", e.getCreatedAt());
        m.put("updated_at", e.getUpdatedAt());
        return m;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
