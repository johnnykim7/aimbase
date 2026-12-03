package com.platform.agent.runner;

import com.platform.agent.runner.dto.RunnerChatRequest;
import com.platform.agent.runner.dto.RunnerChatResponse;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.TokenUsage;
import com.platform.llm.model.UnifiedMessage;
import com.platform.runner.claudecli.ClaudeCliCommandBuilder;
import com.platform.runner.claudecli.ClaudeCliException;
import com.platform.runner.claudecli.ClaudeCliWorkerPool;
import com.platform.runner.claudecli.TurnTimeout;
import com.platform.runner.codexcli.CodexCliCommand;
import com.platform.runner.codexcli.CodexCliWorker;
import com.platform.runner.codexcli.CodexCliWorkerPool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

/** CR-210 TC-CODEX-008(도구 방식), TC-CODEX-009, TC-CODEX-010(실행기 입구 몫), CR-192 턴 시한 전달. */
class RunnerCodexEngineTest {

    private RunnerService service;
    private RunnerController controller;

    private static final LLMResponse OK = new LLMResponse("id-1", "m", List.of(new ContentBlock.Text("ok")),
            List.of(), new TokenUsage(1, 1), LLMResponse.FinishReason.END, 5L, 0.0);

    @BeforeEach
    void setUp() {
        service = mock(RunnerService.class);
        RunnerProperties props = new RunnerProperties();
        props.setEnabled(true);
        props.setApiKey("k");
        props.setDefaultModel("claude-sonnet-4-5");
        controller = new RunnerController(service, props, mock(RunnerAccountTokenService.class));
        when(service.chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any())).thenReturn(OK);
        when(service.chatCodex(any(), any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(OK);
    }

    private static RunnerChatRequest request(String engine) {
        RunnerChatRequest req = new RunnerChatRequest();
        req.setRunId("run-1");
        req.setMessages(List.of(Map.of("role", "user", "content", "안녕")));
        req.setEngine(engine);
        return req;
    }

    @Test
    void missing_or_claude_engine_goes_to_claude_worker() {
        for (String engine : new String[] {null, "", "claude", "Claude"}) {
            RunnerChatResponse resp = controller.chat("k", request(engine));
            assertThat(resp.getEngine()).isEqualTo("claude");
        }
        verify(service, never()).chatCodex(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void codex_engine_goes_to_codex_worker_without_runner_default_model() {
        RunnerChatResponse resp = controller.chat("k", request("codex"));

        assertThat(resp.getEngine()).isEqualTo("codex");
        ArgumentCaptor<LLMRequest> sent = ArgumentCaptor.forClass(LLMRequest.class);
        verify(service).chatCodex(sent.capture(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any());
        assertThat(sent.getValue().model()).isNull();
        verify(service, never()).chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    void unknown_engine_is_400() {
        assertThatThrownBy(() -> controller.chat("k", request("gpt")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("unknown engine: gpt");
    }

    @Test
    void stream_result_event_names_engine() throws Exception {
        ResponseEntity<StreamingResponseBody> resp = controller.chatStream("k", request("codex"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        resp.getBody().writeTo(out);

        String[] lines = out.toString(StandardCharsets.UTF_8).trim().split("\n");
        assertThat(lines[lines.length - 1]).contains("\"type\":\"result\"").contains("\"engine\":\"codex\"");
        verify(service).chatCodex(any(), isNull(), isNull(), isNull(), isNull(), any(), any(), isNull(), any());
    }

    @Test
    void codex_refuses_native_and_hybrid_before_starting() {
        CodexCliWorkerPool codexPool = mock(CodexCliWorkerPool.class);
        RunnerService real = new RunnerService(mock(ClaudeCliWorkerPool.class), codexPool, "claude-sonnet-4-5");
        LLMRequest req = new LLMRequest(null, List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q")),
                null, ModelConfig.defaults(), false, "run-1");

        for (ClaudeCliCommandBuilder.ToolMode mode : List.of(
                ClaudeCliCommandBuilder.ToolMode.NATIVE, ClaudeCliCommandBuilder.ToolMode.HYBRID)) {
            assertThatThrownBy(() -> real.chatCodex(req, mode, null, null, null, null, null))
                    .isInstanceOf(ClaudeCliException.class)
                    .hasMessageContaining("tool_mode=" + mode.name());
        }
        verify(codexPool, never()).acquire(anyString(), any(), any());

        RunnerService noCodex = new RunnerService(mock(ClaudeCliWorkerPool.class), null, "claude-sonnet-4-5");
        assertThatThrownBy(() -> noCodex.chatCodex(req, null, null, null, null, null, null))
                .hasMessage("codex engine is not configured on this runner");
    }

    @Test
    void cancel_interrupt_and_prefix_reach_codex_pool() {
        ClaudeCliWorkerPool claudePool = mock(ClaudeCliWorkerPool.class);
        CodexCliWorkerPool codexPool = mock(CodexCliWorkerPool.class);
        when(codexPool.interruptRun("run-1")).thenReturn(1);
        when(codexPool.shutdownForRunPrefix("wf-1:")).thenReturn(2);
        RunnerService real = new RunnerService(claudePool, codexPool, "claude-sonnet-4-5");

        assertThat(real.cancel("run-1")).isTrue();
        assertThat(real.interrupt("run-1")).isTrue();
        assertThat(real.cancelByPrefix("wf-1:")).isEqualTo(2);

        verify(codexPool).shutdownForRun(eq("run-1"));
        verify(codexPool).interruptRun(eq("run-1"));
        verify(codexPool).shutdownForRunPrefix(eq("wf-1:"));
    }

    /** CR-192: 요청 턴 시한은 받은 때 정해 Codex 일꾼에도 Claude 일꾼과 같이 전달한다(BIZ-310). */
    @Test
    void codex_request_turn_timeout_is_fixed_at_receipt_and_passed_on() {
        TurnTimeout fixed = new TurnTimeout(Duration.ofMinutes(30), 1_000L);
        when(service.turnTimeoutFor(any())).thenReturn(fixed);
        RunnerChatRequest req = request("codex");
        req.setTurnTimeoutMs(1_800_000L);

        controller.chat("k", req);

        ArgumentCaptor<LLMRequest> sent = ArgumentCaptor.forClass(LLMRequest.class);
        verify(service).turnTimeoutFor(sent.capture());
        assertThat(sent.getValue().turnTimeout()).isEqualTo(Duration.ofMillis(1_800_000L));
        verify(service).chatCodex(any(), isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), eq(fixed), any());
    }

    @Test
    void codex_worker_receives_the_turn_timeout() {
        CodexCliWorkerPool codexPool = mock(CodexCliWorkerPool.class);
        CodexCliWorker worker = mock(CodexCliWorker.class);
        when(codexPool.config()).thenReturn(new CodexCliWorker.Config("codex", null, Duration.ofSeconds(300),
                List.of(), Duration.ofSeconds(30), Duration.ofSeconds(60)));
        when(codexPool.acquire(anyString(), any(), any())).thenReturn(worker);
        when(worker.turn(any(), any(), any(), any(), any(TurnTimeout.class))).thenReturn(OK);
        RunnerService real = new RunnerService(mock(ClaudeCliWorkerPool.class), codexPool, "claude-sonnet-4-5", 3600);
        LLMRequest req = new LLMRequest(null, List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q")),
                null, ModelConfig.defaults(), false, "run-1").withTurnTimeout(Duration.ofHours(2));

        real.chatCodex(req, null, null, null, null, null, null);

        ArgumentCaptor<TurnTimeout> given = ArgumentCaptor.forClass(TurnTimeout.class);
        verify(worker).turn(any(), any(), isNull(), isNull(), given.capture());
        assertThat(given.getValue().limit()).isEqualTo(Duration.ofHours(1));
        verify(worker).unlease();
    }

    /** CR-212 TC-CODEX-016: 도구 없음 표시는 Codex 요청에만 실리고, Claude 요청은 지금처럼 비어 있다. */
    @Test
    void tool_choice_none_reaches_codex_request_only() {
        RunnerChatRequest codex = request("codex");
        codex.setToolChoice("none");
        RunnerChatRequest claude = request(null);
        claude.setToolChoice("none");

        controller.chat("k", codex);
        controller.chat("k", claude);

        ArgumentCaptor<LLMRequest> toCodex = ArgumentCaptor.forClass(LLMRequest.class);
        verify(service).chatCodex(toCodex.capture(), any(), any(), any(), any(), any(), any(), any(), any());
        assertThat(toCodex.getValue().toolChoice()).isEqualTo("none");
        ArgumentCaptor<LLMRequest> toClaude = ArgumentCaptor.forClass(LLMRequest.class);
        verify(service).chat(toClaude.capture(), any(), any(), any(), any(), anyBoolean(), any(), any(), any());
        assertThat(toClaude.getValue().toolChoice()).isNull();
    }

    @Test
    void codex_turn_without_tools_gets_no_mcp_server() {
        CodexCliWorkerPool codexPool = mock(CodexCliWorkerPool.class);
        CodexCliWorker worker = mock(CodexCliWorker.class);
        String mcp = "{\"mcpServers\":{\"aimbase-server\":{\"type\":\"sse\",\"url\":\"http://api:8280/mcp/sse\"}}}";
        when(codexPool.config()).thenReturn(new CodexCliWorker.Config("codex", mcp, Duration.ofSeconds(300),
                List.of(), Duration.ofSeconds(30), Duration.ofSeconds(60)));
        when(codexPool.acquire(anyString(), any(), any())).thenReturn(worker);
        when(worker.turn(any(), any(), any(), any(), any())).thenReturn(OK);
        RunnerService real = new RunnerService(mock(ClaudeCliWorkerPool.class), codexPool, "claude-sonnet-4-5", 3600);
        List<UnifiedMessage> q = List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q"));

        real.chatCodex(new LLMRequest(null, q, null, ModelConfig.defaults(), false, "run-1", "none"),
                null, null, null, null, null, null);
        real.chatCodex(new LLMRequest(null, q, null, ModelConfig.defaults(), false, "run-1"),
                null, null, null, null, null, null);

        ArgumentCaptor<CodexCliWorker.TurnSettings> settings = ArgumentCaptor.forClass(CodexCliWorker.TurnSettings.class);
        verify(worker, times(2)).turn(any(), settings.capture(), any(), any(), any());
        assertThat(settings.getAllValues().get(0).mcpServers()).isEmpty();
        assertThat(settings.getAllValues().get(1).mcpServers()).extracting(CodexCliCommand.McpServer::key)
                .containsExactly("aimbase-server");
    }
}
