package com.platform.clitoken;

import com.platform.auth.UserPrincipal;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.adapter.ClaudeCliRunnerClient;
import com.platform.llm.adapter.ClaudeCliRunnerClient.AccountTokenReply;
import com.platform.llm.adapter.RunnerCompany;
import com.platform.policy.AuditLogger;
import com.platform.repository.ConnectionRepository;
import com.platform.service.AgentEndpoint;
import com.platform.service.AgentRegistryService;
import com.platform.sharedrunner.SharedRunnerService;
import com.platform.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.ConnectException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-217 PRD-677: api 의 Codex 기기 코드 로그인 창구. */
class CodexLoginServiceTest {

    private static final AgentEndpoint OWN = new AgentEndpoint("a1", "http://runner-own:8290", "hash");
    private static final AgentEndpoint HOST = new AgentEndpoint("h1", "http://runner-host:8290", "hash");

    private ConnectionRepository connections;
    private AgentRegistryService agents;
    private ClaudeCliRunnerClient runner;
    private SharedRunnerService shared;
    private CodexLoginService service;
    private final UserPrincipal admin = new UserPrincipal("u1", "a@acme.test", "acme_co", "admin", Map.of());

    @BeforeEach
    void setUp() {
        connections = mock(ConnectionRepository.class);
        agents = mock(AgentRegistryService.class);
        runner = mock(ClaudeCliRunnerClient.class);
        shared = mock(SharedRunnerService.class);
        service = new CodexLoginService(connections, agents, runner, shared, mock(AuditLogger.class));
        TenantContext.setTenantId("acme_co");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private void connection(String adapter, Map<String, Object> config) {
        ConnectionEntity c = new ConnectionEntity();
        c.setId("c1");
        c.setAdapter(adapter);
        c.setConfig(new HashMap<>(config));
        when(connections.findById("c1")).thenReturn(Optional.of(c));
    }

    private static AccountTokenReply reply(int status, Map<String, Object> body) {
        return new AccountTokenReply(status, body);
    }

    @Test
    void notCodexOrNoAgentNameIs400() {
        connection("anthropic-cli", Map.of("agent_name", "runner-x"));
        assertThatThrownBy(() -> service.start("c1", admin, null))
                .isInstanceOf(CliTokenApiException.class)
                .hasMessage(CodexLoginService.ERR_NOT_SERVER_RUNNER);

        connection("codex-cli", Map.of());
        assertThatThrownBy(() -> service.start("c1", admin, null))
                .hasMessage(CodexLoginService.ERR_NOT_SERVER_RUNNER);
    }

    @Test
    void ownRunnerUsesConnectionFolder() throws Exception {
        connection("codex-cli", Map.of("agent_name", "runner-x", "config_dir", "/data/codex1", "runner_api_key", "k1"));
        when(agents.resolveActiveByAgentName("runner-x")).thenReturn(Optional.of(OWN));
        when(runner.startCodexLogin(OWN, "/data/codex1", null, "tenant", "k1"))
                .thenReturn(reply(200, Map.of("login_id", "L1", "verification_url", "https://auth.example/device",
                        "user_code", "ABCD-1234")));

        Map<String, Object> body = service.start("c1", admin, null);

        assertThat(body).containsEntry("login_id", "L1").containsEntry("user_code", "ABCD-1234");
        verify(shared, never()).resolve(anyString(), anyString());
    }

    @Test
    void sharedRunnerUsesCompanyFolderAndHostKey() throws Exception {
        connection("codex-cli", Map.of("agent_name", "cli-runner-bp-office", "config_dir", "/data/other"));
        when(agents.resolveActiveByAgentName("cli-runner-bp-office")).thenReturn(Optional.empty());
        when(shared.resolve("acme_co", "cli-runner-bp-office")).thenReturn(Optional.of(
                new SharedRunnerService.Route(HOST, "host-key", new RunnerCompany("acme_co", "tok"), "bp_office")));
        when(runner.startCodexLogin(eq(HOST), isNull(), eq("acme_co"), eq("tenant"), eq("host-key")))
                .thenReturn(reply(200, Map.of("login_id", "L2")));

        assertThat(service.start("c1", admin, null)).containsEntry("login_id", "L2");
    }

    @Test
    void runnerStartFailureIs502WithItsCode() throws Exception {
        connection("codex-cli", Map.of("agent_name", "runner-x"));
        when(agents.resolveActiveByAgentName("runner-x")).thenReturn(Optional.of(OWN));
        when(runner.startCodexLogin(any(), any(), any(), any(), any()))
                .thenReturn(reply(500, Map.of("error", "codex_login_start_failed")));

        assertThatThrownBy(() -> service.start("c1", admin, null))
                .isInstanceOfSatisfying(CliTokenApiException.class,
                        e -> assertThat(e.getStatus().value()).isEqualTo(502))
                .hasMessage("codex_login_start_failed");
    }

    @Test
    void platformManagedIs409AndOfflineIs503() throws Exception {
        connection("codex-cli", Map.of("agent_name", "runner-x"));
        when(agents.resolveActiveByAgentName("runner-x")).thenReturn(Optional.of(OWN));
        when(runner.startCodexLogin(any(), any(), any(), any(), any()))
                .thenReturn(reply(409, Map.of("error", "account_token_platform_managed")));
        assertThatThrownBy(() -> service.start("c1", admin, null)).hasMessage("account_token_platform_managed");

        when(runner.startCodexLogin(any(), any(), any(), any(), any())).thenThrow(new ConnectException("refused"));
        assertThatThrownBy(() -> service.start("c1", admin, null))
                .isInstanceOfSatisfying(CliTokenApiException.class,
                        e -> assertThat(e.getStatus().value()).isEqualTo(503));

        when(agents.resolveActiveByAgentName("runner-x")).thenReturn(Optional.empty());
        when(shared.resolve("acme_co", "runner-x")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.start("c1", admin, null))
                .hasMessage(CliAccountTokenService.ERR_OFFLINE);
    }

    @Test
    void unknownLoginIs404() throws Exception {
        connection("codex-cli", Map.of("agent_name", "runner-x"));
        when(agents.resolveActiveByAgentName("runner-x")).thenReturn(Optional.of(OWN));
        when(runner.codexLogin(OWN, "nope", null)).thenReturn(reply(404, Map.of("error", "codex_login_not_found")));

        assertThatThrownBy(() -> service.get("c1", "nope")).hasMessage("codex_login_not_found");
    }
}
