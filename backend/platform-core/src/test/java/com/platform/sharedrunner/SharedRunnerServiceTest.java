package com.platform.sharedrunner;

import com.platform.auth.JwtProvider;
import com.platform.config.PlatformSettingsService;
import com.platform.domain.master.AppSharedRunnerEntity;
import com.platform.domain.master.AppSharedRunnerEntityId;
import com.platform.domain.master.TenantEntity;
import com.platform.llm.adapter.ClaudeCliRunnerClient;
import com.platform.repository.master.AppSharedRunnerRepository;
import com.platform.repository.master.TenantRepository;
import com.platform.service.AgentEndpoint;
import com.platform.tenant.TenantDataSourceManager;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-217 TC-RUNROUTE-001: 소비앱 공용 실행기 지정과 찾기. */
@DisplayName("소비앱 공용 실행기 (CR-217, BIZ-322)")
class SharedRunnerServiceTest {

    private static final String AGENT = "cli-runner-bp-office";
    private static final AgentEndpoint HOST_RUNNER = new AgentEndpoint("a-1", "http://aimbase-agent-bp-office:8290", "h");

    private final JwtProvider jwt = new JwtProvider("cr217-test-secret-cr217-test-secret-0123456789", 1_800_000, 604_800_000);
    private AppSharedRunnerRepository repo;
    private TenantRepository tenants;
    private PlatformSettingsService settings;
    private ClaudeCliRunnerClient runner;
    private SharedRunnerService service;

    @BeforeEach
    void setUp() {
        repo = mock(AppSharedRunnerRepository.class);
        tenants = mock(TenantRepository.class);
        settings = mock(PlatformSettingsService.class);
        when(settings.getInt(anyString(), anyInt())).thenAnswer(c -> c.getArgument(1));
        runner = mock(ClaudeCliRunnerClient.class);
        service = spy(new SharedRunnerService(repo, tenants, mock(TenantDataSourceManager.class), jwt, settings, runner));
        tenant("acme_co", "bp-office");
        tenant("bp_office", "bp-office");
        tenant("lone_co", null);
        AppSharedRunnerEntity row = row("bp-office", AGENT, "bp_office", "runner-secret");
        when(repo.findById(new AppSharedRunnerEntityId("bp-office", AGENT))).thenReturn(Optional.of(row));
        when(repo.findByPkDomainApp("bp-office")).thenReturn(List.of(row));
    }

    private void tenant(String id, String app) {
        TenantEntity t = new TenantEntity();
        t.setId(id);
        t.setDomainApp(app);
        t.setStatus("active");
        when(tenants.findById(id)).thenReturn(Optional.of(t));
        when(tenants.existsById(id)).thenReturn(true);
    }

    private static AppSharedRunnerEntity row(String app, String agent, String host, String key) {
        AppSharedRunnerEntity e = new AppSharedRunnerEntity();
        e.setPk(new AppSharedRunnerEntityId(app, agent));
        e.setHostTenantId(host);
        e.setRunnerApiKey(key);
        return e;
    }

    @Test
    @DisplayName("회사 테넌트는 공용 실행기 키, 회사 ID, 그 회사에 묶인 도구 토큰을 받는다")
    void resolves_company_route() {
        doReturn(Optional.of(HOST_RUNNER)).when(service).findActiveRunner("bp_office", AGENT);

        SharedRunnerService.Route r = service.resolve("acme_co", AGENT).orElseThrow();

        assertThat(r.endpoint()).isEqualTo(HOST_RUNNER);
        assertThat(r.runnerApiKey()).isEqualTo("runner-secret");
        assertThat(r.company().account()).isEqualTo("acme_co");
        assertThat(r.company().runId("s1")).isEqualTo("acme_co:s1");
        Claims c = jwt.extractClaims(r.company().mcpTenantToken());
        assertThat(c.get("type", String.class)).isEqualTo(JwtProvider.TYPE_RUNNER_MCP);
        assertThat(c.get("tenant_id", String.class)).isEqualTo("acme_co");
        long ttl = c.getExpiration().getTime() - c.getIssuedAt().getTime();
        assertThat(ttl).isEqualTo(24L * 3600 * 1000);
    }

    @Test
    @DisplayName("host 테넌트 자신, 소비앱 없는 테넌트, 지정 없는 이름은 공용 경로가 아니다")
    void not_shared() {
        assertThat(service.resolve("bp_office", AGENT)).isEmpty();
        assertThat(service.resolve("lone_co", AGENT)).isEmpty();
        assertThat(service.resolve("acme_co", "other-runner")).isEmpty();
        verify(service, never()).findActiveRunner(anyString(), anyString());
    }

    @Test
    @DisplayName("지정은 있는데 host 실행기가 꺼져 있으면 cli_agent_offline")
    void host_offline() {
        doReturn(Optional.empty()).when(service).findActiveRunner("bp_office", AGENT);

        assertThatThrownBy(() -> service.resolve("acme_co", AGENT)).hasMessageStartingWith("cli_agent_offline:agent-name=");
    }

    @Test
    @DisplayName("토큰 기한은 런타임 설정을 따르고 0 이하면 기본 24시간")
    void ttl_setting() {
        when(settings.getInt(eq(SharedRunnerService.TTL_HOURS_KEY), anyInt())).thenReturn(0);
        assertThat(service.ttlHours()).isEqualTo(24);
        when(settings.getInt(eq(SharedRunnerService.TTL_HOURS_KEY), anyInt())).thenReturn(6);
        assertThat(service.ttlHours()).isEqualTo(6);
    }

    @Test
    @DisplayName("지정 만들기: host 테넌트가 없으면 404, 키가 비면 400, 목록에 실행기 키가 없다")
    void put_and_list() {
        when(repo.findById(any())).thenReturn(Optional.empty());
        when(repo.save(any())).thenAnswer(c -> c.getArgument(0));
        assertThatThrownBy(() -> service.put("bp-office", AGENT, "nobody", "k", "admin"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("tenant_not_found");
        assertThatThrownBy(() -> service.put("bp-office", AGENT, "bp_office", " ", "admin"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("runner_api_key_required");

        Map<String, Object> view = service.put("bp-office", AGENT, "bp_office", "k", "admin");
        assertThat(view).containsEntry("host_tenant_id", "bp_office").doesNotContainKey("runner_api_key");
        when(repo.findAll()).thenReturn(List.of(row("bp-office", AGENT, "bp_office", "runner-secret")));
        assertThat(service.list().toString()).doesNotContain("runner-secret");
    }

    @Test
    @DisplayName("회사를 지우면 공용 실행기에 그 회사 폴더 삭제를 넘기고, 꺼져 있으면 넘기지 않고 이어 간다")
    void delete_company_accounts() throws Exception {
        doReturn(Optional.of(HOST_RUNNER)).when(service).findActiveRunner("bp_office", AGENT);
        when(runner.deleteCompanyAccount(any(), anyString(), anyString()))
                .thenReturn(new ClaudeCliRunnerClient.AccountTokenReply(204, Map.of()));

        service.deleteCompanyAccounts("bp-office", "acme_co");
        verify(runner).deleteCompanyAccount(HOST_RUNNER, "acme_co", "runner-secret");

        doReturn(Optional.empty()).when(service).findActiveRunner("bp_office", AGENT);
        service.deleteCompanyAccounts("bp-office", "beta_co");
        verify(runner, never()).deleteCompanyAccount(any(), eq("beta_co"), anyString());
    }
}
