package com.platform.llm.adapter;

import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.service.AgentEndpoint;
import com.platform.service.AgentRegistryService;
import com.platform.sharedrunner.SharedRunnerService;
import com.platform.tenant.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-217 TC-RUNROUTE-001: CLI 연결의 실행기 찾기. 자기 등록이 먼저이고 없으면 소비앱 공용 실행기다. */
@DisplayName("CLI 연결의 실행기 찾기 (CR-217, BIZ-324)")
class ClaudeCliAdapterSharedRouteTest {

    private static final String AGENT = "cli-runner-bp-office";
    private static final AgentEndpoint OWN = new AgentEndpoint("own", "http://own:8290", "h");
    private static final AgentEndpoint HOST = new AgentEndpoint("host", "http://aimbase-agent-bp-office:8290", "h");
    private static final RunnerCompany COMPANY = new RunnerCompany("acme_co", "tok");

    private ClaudeCliRunnerClient client;
    private AgentRegistryService registry;
    private SharedRunnerService shared;

    @BeforeEach
    void setUp() {
        client = mock(ClaudeCliRunnerClient.class);
        registry = mock(AgentRegistryService.class);
        shared = mock(SharedRunnerService.class);
        TenantContext.setTenantId("acme_co");
        when(client.chat(any(), any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(new LLMResponse("s1", "m", List.of(new ContentBlock.Text("ok")), List.of(), null, null, 0L, 0.0));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        RequestContext.clear();
    }

    private ClaudeCliAdapter adapter() {
        return new ClaudeCliAdapter(client, registry, "claude-sonnet-5-5", null, "/home/appuser/.claude-accounts/x",
                null, "conn-key", AGENT, true, null, shared);
    }

    private static LLMRequest request() {
        return new LLMRequest("claude-sonnet-5-5", List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q")),
                null, ModelConfig.defaults(), false, "s1");
    }

    @Test
    @DisplayName("자기 테넌트에 실행기가 있으면 지금과 같다(연결 키와 폴더, 회사 정보 없음)")
    void own_runner_first() {
        when(registry.resolveActiveByAgentName(AGENT)).thenReturn(Optional.of(OWN));

        adapter().chat(request()).join();

        verify(client).chat(eq(OWN), any(), any(), eq("/home/appuser/.claude-accounts/x"), any(), eq("conn-key"),
                anyBoolean(), any(), isNull(), isNull());
        verify(shared, never()).resolve(anyString(), anyString());
    }

    @Test
    @DisplayName("없으면 공용 실행기 키, 회사 정보로 가고 연결의 폴더와 키는 쓰지 않는다")
    void shared_route() {
        when(registry.resolveActiveByAgentName(AGENT)).thenReturn(Optional.empty());
        when(shared.resolve("acme_co", AGENT)).thenReturn(Optional.of(
                new SharedRunnerService.Route(HOST, "runner-secret", COMPANY, "bp_office")));

        adapter().chat(request()).join();

        verify(client).chat(eq(HOST), any(), any(), isNull(), any(), eq("runner-secret"), anyBoolean(), any(),
                isNull(), eq(COMPANY));
    }

    @Test
    @DisplayName("공용 경로의 정리 신호는 회사 ID 를 붙인 실행 번호로 간다")
    void shared_cleanup_uses_prefixed_run_id() {
        when(registry.resolveActiveByAgentName(AGENT)).thenReturn(Optional.empty());
        when(shared.resolve("acme_co", AGENT)).thenReturn(Optional.of(
                new SharedRunnerService.Route(HOST, "runner-secret", COMPANY, "bp_office")));

        ClaudeCliAdapter a = adapter();
        a.cleanupSession("s1");
        a.cleanupSessionsByPrefix("run-9");

        verify(client).cancel(HOST, "acme_co:s1", "runner-secret");
        verify(client).cancel(HOST, "acme_co:run-9", "runner-secret", true);
    }

    @Test
    @DisplayName("공용 지정도 없으면 지금처럼 cli_agent_offline")
    void neither() {
        when(registry.resolveActiveByAgentName(AGENT)).thenReturn(Optional.empty());
        when(shared.resolve("acme_co", AGENT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adapter().chat(request()).join()).hasMessageContaining("cli_agent_offline:agent-name=");
    }

    @Test
    @DisplayName("실행기에 보내는 본문: 회사 ID 를 붙인 run_id, company_account, mcp_tenant_token, config_dir 없음")
    void body_fields() {
        Map<String, Object> body = ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", "/home/appuser/.claude-accounts/x",
                null, true, null, null, COMPANY);

        assertThat(body).containsEntry("run_id", "acme_co:s1").containsEntry("company_account", "acme_co")
                .containsEntry("mcp_tenant_token", "tok").doesNotContainKey("config_dir");
        Map<String, Object> own = ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", "/d", null, true, null, null, null);
        assertThat(own).containsEntry("run_id", "s1").containsEntry("config_dir", "/d")
                .doesNotContainKeys("company_account", "mcp_tenant_token");
    }
}
