package com.platform.llm.adapter;

import com.platform.llm.model.TokenUsage;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.service.AgentEndpoint;
import com.platform.service.AgentRegistryService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** CR-210 TC-CODEX-012: Codex 연결은 실행기에 codex 일꾼을 청하고, 답한 일꾼이 다르면 실패한다. */
class CodexCliRunnerEngineTest {

    private HttpServer server;
    private final AtomicReference<String> received = new AtomicReference<>();
    private final AtomicReference<String> reply = new AtomicReference<>();
    private AgentEndpoint endpoint;
    private AgentRegistryService registry;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/", ex -> {
            received.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] out = reply.get().getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, out.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(out); }
        });
        server.start();
        endpoint = new AgentEndpoint("agent-1", "http://127.0.0.1:" + server.getAddress().getPort(), null);
        registry = mock(AgentRegistryService.class);
        when(registry.resolveActiveRunner("agent-1")).thenReturn(Optional.of(endpoint));
        RequestContext.setAgentId("agent-1");
    }

    @AfterEach
    void stop() {
        RequestContext.clear();
        server.stop(0);
    }

    private static LLMRequest request() {
        return new LLMRequest("gpt-6.1-sol", List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q")),
                null, ModelConfig.defaults(), false, "run-1");
    }

    private CodexCliAdapter codex() {
        return new CodexCliAdapter(new ClaudeCliRunnerClient(), registry, "gpt-6.1-sol", null,
                "/home/appuser/.codex-accounts/a", null, "rk", null, null);
    }

    private static String answer(String engine) {
        return "{\"run_id\":\"run-1\",\"content\":\"ok\"" + (engine == null ? "" : ",\"engine\":\"" + engine + "\"") + "}";
    }

    @Test
    void codex_connection_asks_runner_for_codex_with_aimbase_tools() throws Exception {
        reply.set(answer("codex"));

        LLMResponse resp = codex().chat(request()).get();

        assertThat(resp.content()).isNotEmpty();
        assertThat(received.get()).contains("\"engine\":\"codex\"").contains("\"tool_mode\":\"AIMBASE\"")
                .contains("\"config_dir\":\"/home/appuser/.codex-accounts/a\"").contains("\"model\":\"gpt-6.1-sol\"");
    }

    @Test
    void runner_answering_without_engine_or_with_claude_fails() {
        reply.set(answer(null));
        assertThatThrownBy(() -> codex().chat(request()).get())
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("runner engine mismatch: expected codex, got none (runner too old for engine selection)");

        reply.set(answer("claude"));
        assertThatThrownBy(() -> codex().chat(request()).get())
                .isInstanceOf(ExecutionException.class)
                .hasMessageContaining("runner engine mismatch: expected codex, got claude");
    }

    @Test
    void stream_checks_engine_on_result_event() {
        ClaudeCliRunnerClient client = new ClaudeCliRunnerClient();
        List<LLMStreamChunk> chunks = new ArrayList<>();

        reply.set("{\"type\":\"delta\",\"delta\":\"ok\"}\n{\"type\":\"result\",\"run_id\":\"run-1\"}\n");
        assertThatThrownBy(() -> client.chatStream(endpoint, request(), "AIMBASE", null, null, "rk",
                chunks::add, true, null, "codex"))
                .hasMessageContaining("runner engine mismatch: expected codex, got none");

        reply.set("{\"type\":\"delta\",\"delta\":\"ok\"}\n{\"type\":\"result\",\"run_id\":\"run-1\",\"engine\":\"codex\"}\n");
        client.chatStream(endpoint, request(), "AIMBASE", null, null, "rk", chunks::add, true, null, "codex");
        assertThat(received.get()).contains("\"engine\":\"codex\"");
    }

    @Test
    void claude_connection_sends_no_engine_and_accepts_old_runner() throws Exception {
        reply.set(answer(null));
        ClaudeCliAdapter claude = new ClaudeCliAdapter(new ClaudeCliRunnerClient(), registry, "claude-sonnet-5-5",
                "AIMBASE", null, null, "rk", null, true);

        claude.chat(request()).get();

        assertThat(received.get()).doesNotContain("\"engine\"");
        assertThat(ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", null, null, true, null, null))
                .doesNotContainKey("engine");
        assertThat(ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", null, null, true, null, "codex"))
                .containsEntry("engine", "codex");
    }

    /** CR-212 TC-CODEX-017: LLM_CALL 의 도구 없음은 Codex 요청에만 싣고 그때는 허용 도구 목록을 보내지 않는다. */
    @Test
    void codex_llm_call_sends_tool_choice_none_without_allowed_tools() {
        LLMRequest none = new LLMRequest("gpt-6-astra", request().messages(), null, ModelConfig.defaults(),
                false, "run-1", LLMRequest.TOOL_CHOICE_NONE);
        List<String> exposed = List.of("builtin_file_read", "builtin_glob");

        assertThat(ClaudeCliRunnerClient.buildBody(none, "AIMBASE", null, null, true, exposed, "codex"))
                .containsEntry("tool_choice", "none").doesNotContainKey("allowed_tools");
        assertThat(ClaudeCliRunnerClient.buildBody(none, "AIMBASE", null, null, true, exposed, null))
                .doesNotContainKey("tool_choice").containsEntry("allowed_tools", exposed);
        assertThat(ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", null, null, true, exposed, "codex"))
                .doesNotContainKey("tool_choice").containsEntry("allowed_tools", exposed);
    }

    @Test
    void codex_adapter_identity() {
        CodexCliAdapter adapter = codex();
        assertThat(adapter.capabilities()).isEqualTo(AdapterCapability.IMAGE_AND_PDF_TEXT);
        assertThat(adapter.getProvider()).isEqualTo("codex-cli");
        assertThat(ClaudeCliAdapter.runsToolsInRunner("codex-cli")).isTrue();
        assertThat(ClaudeCliAdapter.runsToolsInRunner("anthropic-cli")).isTrue();
        assertThat(ClaudeCliAdapter.runsToolsInRunner("openai")).isFalse();
    }

    private static final String USAGE = "\"usage\":{\"input_tokens\":2,\"output_tokens\":258,"
            + "\"cache_creation_input_tokens\":100,\"cache_read_input_tokens\":900}";

    /** TC-USG-003: 캐시 토큰을 읽고, 보내지 않는 이전 실행기는 0 으로 읽는다. */
    @Test
    void 실행기가_보낸_캐시_토큰을_읽는다() throws Exception {
        reply.set("{\"run_id\":\"run-1\",\"content\":\"ok\",\"engine\":\"codex\"," + USAGE + "}");
        assertThat(codex().chat(request()).get().usage()).isEqualTo(new TokenUsage(2, 258, 100, 900));

        reply.set("{\"run_id\":\"run-1\",\"content\":\"ok\",\"engine\":\"codex\","
                + "\"usage\":{\"input_tokens\":2,\"output_tokens\":258}}");
        assertThat(codex().chat(request()).get().usage()).isEqualTo(new TokenUsage(2, 258));
    }

    /** TC-USG-004 */
    @Test
    void 스트림_끝_줄의_캐시_토큰을_읽는다() {
        List<LLMStreamChunk> chunks = new ArrayList<>();
        reply.set("{\"type\":\"delta\",\"delta\":\"ok\"}\n{\"type\":\"result\",\"run_id\":\"run-1\"," + USAGE + "}\n");

        new ClaudeCliRunnerClient().chatStream(endpoint, request(), "AIMBASE", null, null, "rk",
                chunks::add, true, null, null);

        assertThat(chunks.get(chunks.size() - 1).usage()).isEqualTo(new TokenUsage(2, 258, 100, 900));
    }
}
