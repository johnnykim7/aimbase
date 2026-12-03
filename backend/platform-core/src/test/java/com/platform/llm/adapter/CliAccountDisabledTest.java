package com.platform.llm.adapter;

import com.platform.api.GlobalExceptionHandler;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.service.AgentEndpoint;
import com.platform.service.AgentRegistryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CR-213 TC-CG-127: 실행기가 조직 설정으로 계정 사용이 막혔다고 거절하면 cli_runner_unreachable 로 감싸지 않고
 * 막힘 예외(메시지는 머리만)로 올리며, 엔진이 감싸 던져도 비실시간 응답은 503 이다.
 */
class CliAccountDisabledTest {

    private static final String HEAD = "cli_account_disabled:/home/appuser/.claude-accounts/work02:";
    private static final String RUNNER_MESSAGE = HEAD + " CLI result reported is_error=true (subtype=success): "
            + "Your organization has disabled Claude subscription access for Claude Code";

    private ClaudeCliRunnerClient client;
    private ClaudeCliAdapter adapter;

    @BeforeEach
    void setUp() {
        client = mock(ClaudeCliRunnerClient.class);
        AgentRegistryService agentRegistry = mock(AgentRegistryService.class);
        when(agentRegistry.resolveActiveRunner("agent-1"))
                .thenReturn(Optional.of(new AgentEndpoint("agent-1", "http://host:8290", null)));
        adapter = new ClaudeCliAdapter(client, agentRegistry, "claude-sonnet-5-5", "AIMBASE",
                "/home/appuser/.claude-accounts/work02", null, "runner-key", null, true);
        RequestContext.setAgentId("agent-1");
    }

    @AfterEach
    void clear() {
        RequestContext.clear();
    }

    @Test
    void tc_cg_127_chatRunnerBodyBecomesDisabledFailure() {
        when(client.chat(any(), any(), any(), any(), any(), any(), anyBoolean(), any(), isNull(), isNull()))
                .thenThrow(new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Runner /v1/chat 실패: {\"error\":\"" + RUNNER_MESSAGE + "\"}"));

        assertThatThrownBy(() -> adapter.chat(request()).get())
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(CliAccountDisabledException.class)
                .hasMessage(HEAD);
    }

    @Test
    void tc_cg_127_streamErrorBecomesDisabledFailure() {
        doThrow(new RuntimeException("Runner stream error: " + RUNNER_MESSAGE))
                .when(client).chatStream(any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any(), isNull(), isNull());

        assertThatThrownBy(() -> adapter.chatStream(request(), chunk -> {}))
                .isInstanceOf(CliAccountDisabledException.class)
                .hasMessage(HEAD);
    }

    @Test
    void tc_cg_127_wrappedDisabledFailureReturns503() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(get("/disabled"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value(HEAD));
    }

    @RestController
    static class ThrowingController {
        @GetMapping("/disabled")
        String disabled() {
            throw new RuntimeException("LLM call failed: x",
                    new ExecutionException(new CliAccountDisabledException(HEAD, null)));
        }
    }

    @Test
    void headStopsAtSpaceAndIgnoresOtherText() {
        RuntimeException chain = new RuntimeException("outer",
                new IllegalStateException("{\"error\":\"" + RUNNER_MESSAGE + "\",\"x\":1}"));
        assertThat(CliAccountDisabledException.from(chain)).hasMessage(HEAD);
        assertThat(CliAccountDisabledException.from(new RuntimeException("cli_account_limited:resets_at=1:type=x:"))).isNull();
    }

    private static LLMRequest request() {
        return new LLMRequest("claude-sonnet-5-5",
                List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi")),
                null, ModelConfig.defaults(), false, "run-1");
    }
}
