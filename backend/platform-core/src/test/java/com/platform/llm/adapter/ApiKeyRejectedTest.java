package com.platform.llm.adapter;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.http.Headers;
import com.anthropic.errors.InternalServerException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.services.blocking.MessageService;
import com.platform.api.GlobalExceptionHandler;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.llm.thinking.AdaptiveThinkingPolicy;
import com.platform.service.AgentEndpoint;
import com.platform.service.AgentRegistryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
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

/** CR-254 TC-CG-129, 130: Claude 가 연결의 API 키를 거절하면 사유를 실은 예외로 올리고, 엔진이 감싸도 비실시간은 503 이다. */
class ApiKeyRejectedTest {

    private static final String CLI_REJECTED = "cli_account_key_rejected:/home/appuser/.claude-accounts/api: Invalid API key";
    private static final String RUNNER_MESSAGE = "cli_account_key_rejected:/home/appuser/.claude-accounts/api: "
            + "CLI result reported is_error=true (subtype=success): Invalid API key · Fix external API key";
    private static final String KEY_FRAGMENT = "sk-ant-api03-abcd";

    private ClaudeCliRunnerClient client;
    private ClaudeCliAdapter cliAdapter;
    private MessageService messages;
    private AnthropicAdapter anthropicAdapter;

    @BeforeEach
    void setUp() {
        client = mock(ClaudeCliRunnerClient.class);
        AgentRegistryService agentRegistry = mock(AgentRegistryService.class);
        when(agentRegistry.resolveActiveRunner("agent-1"))
                .thenReturn(Optional.of(new AgentEndpoint("agent-1", "http://host:8290", null)));
        cliAdapter = new ClaudeCliAdapter(client, agentRegistry, "claude-sonnet-5-5", "AIMBASE",
                "/home/appuser/.claude-accounts/api", null, "runner-key", null, true);
        RequestContext.setAgentId("agent-1");

        AnthropicClient anthropic = mock(AnthropicClient.class);
        messages = mock(MessageService.class);
        when(anthropic.messages()).thenReturn(messages);
        anthropicAdapter = new AnthropicAdapter(anthropic, 16000, mock(AdaptiveThinkingPolicy.class));
    }

    @AfterEach
    void clear() {
        RequestContext.clear();
    }

    @Test
    void tc_cg_129_chatRunnerBodyBecomesKeyRejected() {
        when(client.chat(any(), any(), any(), any(), any(), any(), anyBoolean(), any(), isNull(), isNull()))
                .thenThrow(new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "Runner /v1/chat 실패: {\"error\":\"" + RUNNER_MESSAGE + "\"}"));

        assertThatThrownBy(() -> cliAdapter.chat(request()).get())
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(ApiKeyRejectedException.class)
                .hasMessage(CLI_REJECTED);
    }

    @Test
    void tc_cg_129_streamErrorBecomesKeyRejected() {
        doThrow(new RuntimeException("Runner stream error: " + RUNNER_MESSAGE))
                .when(client).chatStream(any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any(), isNull(), isNull());

        assertThatThrownBy(() -> cliAdapter.chatStream(request(), chunk -> {}))
                .isInstanceOf(ApiKeyRejectedException.class)
                .hasMessage(CLI_REJECTED);
    }

    @Test
    void tc_cg_129_otherRunnerFailureIsNotKeyRejected() {
        assertThat(ApiKeyRejectedException.from(new RuntimeException("cli_account_disabled:/a:"))).isNull();
    }

    @Test
    void tc_cg_130_unauthorizedHidesProviderText() {
        when(messages.create(any(MessageCreateParams.class))).thenThrow(UnauthorizedException.builder()
                .headers(Headers.builder().build())
                .body(JsonValue.from(Map.of("error", Map.of("message", "invalid x-api-key " + KEY_FRAGMENT))))
                .build());

        assertThatThrownBy(() -> anthropicAdapter.chat(request()).get())
                .isInstanceOf(ExecutionException.class)
                .cause()
                .isInstanceOf(ApiKeyRejectedException.class)
                .hasMessage("llm_api_key_rejected:anthropic: Invalid API key")
                .hasMessageNotContaining(KEY_FRAGMENT);
    }

    @Test
    void tc_cg_130_serverErrorStaysAsIs() {
        when(messages.create(any(MessageCreateParams.class))).thenThrow(InternalServerException.builder()
                .statusCode(500).headers(Headers.builder().build()).body(JsonValue.from(Map.of())).build());

        assertThatThrownBy(() -> anthropicAdapter.chat(request()).get())
                .cause()
                .isInstanceOf(InternalServerException.class);
    }

    @Test
    void tc_cg_129_130_wrappedRejectionReturns503WithReason() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        mvc.perform(get("/rejected/cli"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value(CLI_REJECTED));
        mvc.perform(get("/rejected/api"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("llm_api_key_rejected:anthropic: Invalid API key"));
    }

    @RestController
    static class ThrowingController {
        @GetMapping("/rejected/cli")
        String cli() {
            throw new RuntimeException("LLM call failed: x",
                    new ExecutionException(ApiKeyRejectedException.from(new RuntimeException(RUNNER_MESSAGE))));
        }

        @GetMapping("/rejected/api")
        String api() {
            throw new RuntimeException("LLM call failed: x",
                    new ExecutionException(ApiKeyRejectedException.ofProvider("anthropic", null)));
        }
    }

    private static LLMRequest request() {
        return new LLMRequest("claude-sonnet-5-5",
                List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi")),
                null, ModelConfig.defaults(), false, "run-1");
    }
}
