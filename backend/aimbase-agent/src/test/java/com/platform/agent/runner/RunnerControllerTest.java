package com.platform.agent.runner;

import com.platform.agent.runner.dto.RunnerCancelRequest;
import com.platform.agent.runner.dto.RunnerChatRequest;
import com.platform.agent.runner.dto.RunnerChatResponse;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.TokenUsage;
import com.platform.llm.model.ToolCall;
import com.platform.runner.claudecli.ClaudeCliCommandBuilder;
import com.platform.tool.SkillRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RunnerControllerTest {

    private RunnerService service;
    private RunnerProperties props;
    private RunnerController controller;

    @BeforeEach
    void setUp() {
        service = mock(RunnerService.class);
        props = new RunnerProperties();
        props.setEnabled(true);
        props.setApiKey("secret-test-key");
        props.setDefaultModel("claude-sonnet-4-5");
        props.setMaxWorkers(5);
        controller = new RunnerController(service, props, mock(RunnerAccountTokenService.class));
    }

    private static RunnerChatRequest sampleRequest() {
        RunnerChatRequest req = new RunnerChatRequest();
        req.setRunId("run-1");
        req.setMessages(List.of(Map.of("role", "user", "content", "안녕")));
        return req;
    }

    @Test
    @DisplayName("/v1/chat — X-Api-Key 누락 시 401")
    void apiKeyMissing() {
        RunnerChatRequest req = sampleRequest();
        assertThatThrownBy(() -> controller.chat(null, req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Invalid X-Api-Key");
    }

    @Test
    @DisplayName("/v1/chat — X-Api-Key 일치하면 service 호출 + 응답 매핑")
    void chatHappyPath() {
        RunnerChatRequest req = sampleRequest();
        req.setToolMode("AIMBASE");

        LLMResponse llmResp = new LLMResponse(
                "id-1", "claude-sonnet-4-5",
                List.of(new ContentBlock.Text("ok")),
                List.of(),
                new TokenUsage(10, 5),
                LLMResponse.FinishReason.END,
                123L, 0.0);
        when(service.chat(any(LLMRequest.class), any(ClaudeCliCommandBuilder.ToolMode.class), any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(llmResp);

        RunnerChatResponse out = controller.chat("secret-test-key", req);

        assertThat(out.getRunId()).isEqualTo("run-1");
        assertThat(out.getModel()).isEqualTo("claude-sonnet-4-5");
        assertThat(out.getContent()).isEqualTo("ok");
        assertThat(out.getFinishReason()).isEqualTo("END");
        assertThat(out.getUsage()).containsEntry("input_tokens", 10).containsEntry("output_tokens", 5);
        verify(service, times(1)).chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any());
    }

    @Test
    @DisplayName("/v1/chat — tool_calls 배열이 응답에 그대로 매핑")
    void chatToolCallsMapping() {
        RunnerChatRequest req = sampleRequest();
        LLMResponse llmResp = new LLMResponse(
                "id-1", "claude-sonnet-4-5",
                List.of(),
                List.of(new ToolCall("tu-1", "Read", Map.of("path", "/tmp/a"))),
                new TokenUsage(0, 0),
                LLMResponse.FinishReason.TOOL_USE,
                10L, 0.0);
        when(service.chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any())).thenReturn(llmResp);

        RunnerChatResponse out = controller.chat("secret-test-key", req);

        assertThat(out.getToolCalls()).hasSize(1);
        assertThat(out.getToolCalls().get(0))
                .containsEntry("id", "tu-1")
                .containsEntry("name", "Read");
    }

    @Test
    @DisplayName("/v1/chat — run_id 누락이면 400")
    void runIdMissing() {
        RunnerChatRequest req = new RunnerChatRequest();
        req.setMessages(List.of(Map.of("role", "user", "content", "안녕")));
        assertThatThrownBy(() -> controller.chat("secret-test-key", req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("run_id required");
    }

    @Test
    @DisplayName("/v1/chat — messages 누락이면 400")
    void messagesMissing() {
        RunnerChatRequest req = new RunnerChatRequest();
        req.setRunId("run-1");
        assertThatThrownBy(() -> controller.chat("secret-test-key", req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("messages required");
    }

    @Test
    @DisplayName("/v1/chat — 잘못된 tool_mode 는 400")
    void invalidToolMode() {
        RunnerChatRequest req = sampleRequest();
        req.setToolMode("INVALID");
        assertThatThrownBy(() -> controller.chat("secret-test-key", req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("invalid tool_mode");
    }

    @Test
    @DisplayName("/v1/cancel — run_id 전달 시 service.cancel 호출")
    void cancelHappyPath() {
        when(service.cancel("run-1")).thenReturn(true);
        RunnerCancelRequest req = new RunnerCancelRequest();
        req.setRunId("run-1");

        Map<String, Object> result = controller.cancel("secret-test-key", req);

        assertThat(result).containsEntry("cancelled", true);
        verify(service).cancel("run-1");
    }

    @Test
    @DisplayName("CR-175: /v1/interrupt — 답하는 CLI 만 멈추고 워커를 끄지 않는다")
    void interruptStopsAnswerWithoutClosingWorkers() {
        when(service.interrupt("run-1")).thenReturn(true);
        com.platform.agent.runner.dto.RunnerInterruptRequest req = new com.platform.agent.runner.dto.RunnerInterruptRequest();
        req.setRunId("run-1");

        assertThat(controller.interrupt("secret-test-key", req)).containsEntry("interrupted", true);
        verify(service).interrupt("run-1");
        verify(service, org.mockito.Mockito.never()).cancel(org.mockito.ArgumentMatchers.anyString());

        assertThatThrownBy(() -> controller.interrupt("secret-test-key",
                new com.platform.agent.runner.dto.RunnerInterruptRequest()))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("run_id required");
        assertThatThrownBy(() -> controller.interrupt("wrong-key", req))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    @DisplayName("/v1/cancel — run_id 누락이면 400")
    void cancelMissingRunId() {
        RunnerCancelRequest req = new RunnerCancelRequest();
        assertThatThrownBy(() -> controller.cancel("secret-test-key", req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("run_id required");
    }

    @Test
    @DisplayName("/v1/health — 기본 상태 + 카운터")
    void health() {
        when(service.activeRunCount()).thenReturn(2);
        Map<String, Object> result = controller.health();

        assertThat(result)
                .containsEntry("status", "UP")
                .containsEntry("active_runs", 2)
                .containsEntry("max_workers", 5);
        assertThat((Long) result.get("uptime_seconds")).isGreaterThanOrEqualTo(0L);
    }

    @Test
    @DisplayName("api-key 미설정이면 인증 비활성 (개발/테스트 모드)")
    void apiKeyDisabledMode() {
        props.setApiKey(null);
        Consumer<String> dummy = s -> {};
        // 빈 키여도 헤더 없이 통과
        RunnerChatRequest req = sampleRequest();
        LLMResponse llmResp = new LLMResponse(
                "id-1", "claude-sonnet-4-5",
                List.of(new ContentBlock.Text("ok")),
                List.of(), new TokenUsage(0, 0),
                LLMResponse.FinishReason.END, 1L, 0.0);
        when(service.chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any())).thenReturn(llmResp);

        RunnerChatResponse out = controller.chat(null, req);
        assertThat(out.getContent()).isEqualTo("ok");
    }

    @Test
    @DisplayName("CR-147: skill_set 은 판까지 LLMRequest.skillSet 으로 넘어간다")
    void skillSetReachesService() {
        RunnerChatRequest req = sampleRequest();
        req.setSkillSet(List.of(Map.of("name", "ax-proposal", "scope", "tenant", "version", 1)));
        LLMResponse llmResp = new LLMResponse("id-1", "m", List.of(new ContentBlock.Text("ok")), List.of(),
                new TokenUsage(1, 1), LLMResponse.FinishReason.END, 1L, 0.0);
        ArgumentCaptor<LLMRequest> captor = ArgumentCaptor.forClass(LLMRequest.class);
        when(service.chat(captor.capture(), any(), any(), any(), any(), anyBoolean(), any(), any(), any())).thenReturn(llmResp);

        controller.chat("secret-test-key", req);

        assertThat(captor.getValue().skillSet()).containsExactly(new SkillRef("ax-proposal", "tenant", 1));
    }

    @Test
    @DisplayName("CR-175: thinking 은 그대로 service 로 넘어가고, 없으면 null 이다")
    void thinkingReachesService() {
        LLMResponse llmResp = new LLMResponse("id-1", "m", List.of(new ContentBlock.Text("ok")), List.of(),
                new TokenUsage(1, 1), LLMResponse.FinishReason.END, 1L, 0.0);
        when(service.chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any())).thenReturn(llmResp);
        RunnerChatRequest off = sampleRequest();
        off.setThinking(false);

        controller.chat("secret-test-key", off);
        controller.chat("secret-test-key", sampleRequest());

        verify(service).chat(any(), any(), any(), any(), any(), anyBoolean(), eq(Boolean.FALSE), any(), any());
        verify(service).chat(any(), any(), any(), any(), any(), anyBoolean(), isNull(), any(), any());
    }

    @Test
    @DisplayName("CR-147: 판이 빠진 skill_set 항목은 최신 판으로 넘어가지 않고 400")
    void brokenSkillSetIsRejected() {
        RunnerChatRequest req = sampleRequest();
        req.setSkillSet(List.of(Map.of("name", "ax-proposal", "scope", "tenant")));

        assertThatThrownBy(() -> controller.chat("secret-test-key", req))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("skill_set");
        verify(service, never()).chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any());
    }

    private static LLMResponse okResponse() {
        return new LLMResponse("id-1", "m", List.of(new ContentBlock.Text("ok")), List.of(),
                new TokenUsage(1, 1), LLMResponse.FinishReason.END, 1L, 0.0);
    }

    @Test
    @DisplayName("CR-192 TC-TURN-004: turn_timeout_ms 는 턴 시한으로 읽고, 받은 때 센 시한을 서비스에 넘긴다")
    void turnTimeoutReachesService() {
        RunnerChatRequest req = sampleRequest();
        req.setTurnTimeoutMs(1_800_000L);
        com.platform.runner.claudecli.TurnTimeout counted =
                new com.platform.runner.claudecli.TurnTimeout(java.time.Duration.ofMinutes(30), 1L);
        ArgumentCaptor<LLMRequest> asked = ArgumentCaptor.forClass(LLMRequest.class);
        when(service.turnTimeoutFor(asked.capture())).thenReturn(counted);
        when(service.chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any())).thenReturn(okResponse());

        controller.chat("secret-test-key", req);

        assertThat(asked.getValue().turnTimeout()).isEqualTo(java.time.Duration.ofSeconds(1800));
        verify(service).chat(any(), any(), any(), any(), any(), anyBoolean(), any(), eq(counted), any());
    }

    @Test
    @DisplayName("CR-192 TC-TURN-004: turn_timeout_ms 가 없거나 0 이면 턴 시한을 비운다")
    void missingOrZeroTurnTimeoutIsEmpty() {
        RunnerChatRequest zero = sampleRequest();
        zero.setTurnTimeoutMs(0L);
        ArgumentCaptor<LLMRequest> asked = ArgumentCaptor.forClass(LLMRequest.class);
        when(service.turnTimeoutFor(asked.capture())).thenReturn(null);
        when(service.chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any())).thenReturn(okResponse());

        controller.chat("secret-test-key", sampleRequest());
        controller.chat("secret-test-key", zero);

        assertThat(asked.getAllValues()).extracting(LLMRequest::turnTimeout).containsExactly(null, null);
    }

    @Test
    @DisplayName("CR-192 TC-TURN-004: 요청 본문의 turn_timeout_ms 를 읽고 모르는 칸은 넘긴다")
    void turnTimeoutFieldIsReadAndUnknownFieldsIgnored() throws Exception {
        com.fasterxml.jackson.databind.ObjectMapper om =
                org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json().build();

        RunnerChatRequest req = om.readValue(
                "{\"run_id\":\"run-1\",\"turn_timeout_ms\":1800000,\"later_field\":\"x\"}", RunnerChatRequest.class);

        assertThat(req.getTurnTimeoutMs()).isEqualTo(1_800_000L);
    }

    private static LLMResponse answered(TokenUsage usage) {
        return new LLMResponse("id-1", "claude-sonnet-4-5", List.of(new ContentBlock.Text("ok")), List.of(),
                usage, LLMResponse.FinishReason.END, 1L, 0.0);
    }

    @Test
    @DisplayName("TC-USG-001: /v1/chat usage 에 캐시 토큰을 싣고, 0 이면 싣지 않는다")
    void chatUsageCarriesCacheTokens() {
        when(service.chat(any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(answered(new TokenUsage(2, 258, 100, 900)), answered(new TokenUsage(2, 258)));

        assertThat(controller.chat("secret-test-key", sampleRequest()).getUsage()).isEqualTo(Map.of(
                "input_tokens", 2, "output_tokens", 258,
                "cache_creation_input_tokens", 100, "cache_read_input_tokens", 900));
        assertThat(controller.chat("secret-test-key", sampleRequest()).getUsage())
                .containsOnlyKeys("input_tokens", "output_tokens");
    }

    @Test
    @DisplayName("TC-USG-002: /v1/chat/stream 끝 줄 usage 에 캐시 토큰을 싣는다")
    void streamUsageCarriesCacheTokens() throws Exception {
        when(service.chatStream(any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any(), any()))
                .thenReturn(answered(new TokenUsage(2, 258, 100, 900)));

        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        controller.chatStream("secret-test-key", sampleRequest()).getBody().writeTo(out);

        String[] lines = out.toString(java.nio.charset.StandardCharsets.UTF_8).trim().split("\n");
        assertThat(lines[lines.length - 1]).contains("\"type\":\"result\"")
                .contains("\"cache_creation_input_tokens\":100").contains("\"cache_read_input_tokens\":900");
    }
}
