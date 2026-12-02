package com.platform.llm.adapter;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.services.blocking.MessageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.ThinkingMode;
import com.platform.llm.model.UnifiedMessage;
import com.platform.llm.thinking.AdaptiveThinkingPolicy;
import com.platform.tool.model.UnifiedToolDef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-213 TC-LLM-213-003, 004: Claude 모델마다 받는 요청값만 싣는다(BIZ-311). 실제로 나가는 본문을 JSON 으로 본다. */
class AnthropicAdapterRequestTest {

    private static final String SONNET = "anthropic/claude-sonnet-5-5";
    private static final String OPUS = "anthropic/claude-opus-5-5";
    private static final String LEGACY = "anthropic/claude-haiku-4-5-20251001";
    private static final UnifiedToolDef TOOL =
            new UnifiedToolDef("lookup", "조회", Map.of("properties", Map.of()));

    private MessageService messages;
    private AnthropicAdapter adapter;

    @BeforeEach
    void setUp() {
        AnthropicClient client = mock(AnthropicClient.class);
        messages = mock(MessageService.class);
        when(client.messages()).thenReturn(messages);
        when(messages.create(any(MessageCreateParams.class))).thenThrow(new IllegalStateException("captured"));
        when(messages.createStreaming(any(MessageCreateParams.class))).thenThrow(new IllegalStateException("captured"));
        adapter = new AnthropicAdapter(client, 16000, mock(AdaptiveThinkingPolicy.class));
    }

    @Test
    void sonnet55_drops_temperature_and_turns_thinking_off() throws Exception {
        JsonNode body = chatBody(request(SONNET, temperature(0.2), null, null, null));

        assertThat(body.has("temperature")).isFalse();
        assertThat(body.path("thinking")).hasToString("{\"type\":\"between_tools\"}");
        assertThat(body.has("output_config")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ENABLED", "ADAPTIVE"})
    void sonnet55_thinking_on_is_adaptive_without_budget(ThinkingMode mode) throws Exception {
        JsonNode body = chatBody(request(SONNET, thinking(mode), null, null, null));

        assertThat(body.path("thinking").path("type").asText()).isEqualTo("adaptive");
        assertThat(body.path("thinking").path("display").asText()).isEqualTo("summarized");
        assertThat(body.path("thinking").has("budget_tokens")).isFalse();
    }

    @Test
    void sonnet55_stream_uses_same_values() throws Exception {
        assertThat(streamBody(request(SONNET, null, null, null, null)).path("thinking").path("type").asText())
                .isEqualTo("between_tools");
        assertThat(streamBody(request(SONNET, thinking(ThinkingMode.ENABLED), null, null, null))
                .path("thinking").path("type").asText()).isEqualTo("adaptive");
        JsonNode forced = streamBody(request(SONNET, null, List.of(TOOL), "required", null));
        assertThat(forced.path("tool_choice").path("type").asText()).isEqualTo("auto");
        assertThat(forced.path("system").toString()).contains("[TOOL USE INSTRUCTION]");
    }

    @Test
    void other_new_model_lowers_effort_instead_of_turning_thinking_off() throws Exception {
        JsonNode body = chatBody(request(OPUS, null, null, null, null));

        assertThat(body.path("output_config").path("effort").asText()).isEqualTo("low");
        assertThat(body.has("thinking")).isFalse();
    }

    @Test
    void new_model_replaces_forced_tool_choice_with_instruction() throws Exception {
        JsonNode required = chatBody(request(SONNET, null, List.of(TOOL), "required", null));
        assertThat(required.path("tool_choice").path("type").asText()).isEqualTo("auto");
        assertThat(required.path("system").toString()).contains("at least one of the provided tools");

        JsonNode named = chatBody(request(SONNET, null, List.of(TOOL), "lookup", null));
        assertThat(named.path("tool_choice").path("type").asText()).isEqualTo("auto");
        assertThat(named.path("system").toString()).contains("'lookup' tool");

        JsonNode none = chatBody(request(SONNET, null, List.of(TOOL), "none", null));
        assertThat(none.path("tool_choice").path("type").asText()).isEqualTo("none");
        assertThat(none.has("system")).isFalse();
    }

    @Test
    void new_model_structured_output_uses_auto_with_tool() throws Exception {
        JsonNode body = chatBody(request(SONNET, null, null, null, Map.of("type", "object", "properties", Map.of())));

        assertThat(body.path("tool_choice").path("type").asText()).isEqualTo("auto");
        assertThat(body.path("tools").get(0).path("name").asText()).isEqualTo("structured_output");
        assertThat(body.path("system").toString()).contains("[STRUCTURED OUTPUT INSTRUCTION]");
    }

    @Test
    void legacy_model_keeps_temperature_budget_and_forced_tools() throws Exception {
        JsonNode plain = chatBody(request(LEGACY, temperature(0.2), List.of(TOOL), "required", null));
        assertThat(plain.path("temperature").asDouble()).isEqualTo(0.2);
        assertThat(plain.path("tool_choice").path("type").asText()).isEqualTo("any");
        assertThat(plain.has("thinking")).isFalse();
        assertThat(plain.has("system")).isFalse();

        JsonNode thinking = chatBody(request(LEGACY, thinking(ThinkingMode.ENABLED), null, null, null));
        assertThat(thinking.path("thinking").path("type").asText()).isEqualTo("enabled");
        assertThat(thinking.path("thinking").path("budget_tokens").asInt()).isEqualTo(8000);

        JsonNode structured = chatBody(request(LEGACY, null, null, null, Map.of("type", "object")));
        assertThat(structured.path("tool_choice").path("type").asText()).isEqualTo("any");
    }

    private static ModelConfig temperature(double value) {
        return new ModelConfig(value, null, null, null);
    }

    private static ModelConfig thinking(ThinkingMode mode) {
        return new ModelConfig(null, 16000, null, null, null, 8000, mode);
    }

    private static LLMRequest request(String model, ModelConfig config, List<UnifiedToolDef> tools,
                                      String toolChoice, Map<String, Object> schema) {
        return new LLMRequest(model, List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "질문")),
                tools, config, false, null, toolChoice, schema);
    }

    private JsonNode chatBody(LLMRequest request) throws Exception {
        org.mockito.Mockito.clearInvocations(messages);
        assertThatThrownBy(() -> adapter.chat(request).get()).hasRootCauseMessage("captured");
        ArgumentCaptor<MessageCreateParams> params = ArgumentCaptor.forClass(MessageCreateParams.class);
        verify(messages).create(params.capture());
        return json(params.getValue());
    }

    private JsonNode streamBody(LLMRequest request) throws Exception {
        org.mockito.Mockito.clearInvocations(messages);
        CountDownLatch done = new CountDownLatch(1);
        adapter.chatStream(request, chunk -> done.countDown());
        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
        ArgumentCaptor<MessageCreateParams> params = ArgumentCaptor.forClass(MessageCreateParams.class);
        verify(messages).createStreaming(params.capture());
        return json(params.getValue());
    }

    private static JsonNode json(MessageCreateParams params) throws Exception {
        ObjectMapper mapper = com.anthropic.core.ObjectMappers.jsonMapper();
        return mapper.readTree(mapper.writeValueAsString(params._body()));
    }
}
