package com.platform.llm.adapter;

import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.UnifiedMessage;
import com.platform.tool.SkillRef;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CR-147 단계가 고정한 스킬과 판이 러너 요청 본문에 실리는지. TC-SKB-024.
 */
class ClaudeCliRunnerClientBodyTest {

    private static LLMRequest request() {
        return new LLMRequest("claude-sonnet-4-5", List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));
    }

    @Test
    void pinned_skills_are_sent_as_skill_set() {
        LLMRequest req = request().withSkillSet(List.of(new SkillRef("ax-proposal", "tenant", 1)));

        Map<String, Object> body = ClaudeCliRunnerClient.buildBody(req, "NATIVE", null, null, true, null);

        assertThat(body.get("skill_set"))
                .isEqualTo(List.of(Map.of("name", "ax-proposal", "scope", "tenant", "version", 1)));
    }

    @Test
    void no_pins_sends_no_skill_set() {
        assertThat(ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", null, null, true, null))
                .doesNotContainKey("skill_set");
        assertThat(ClaudeCliRunnerClient.buildBody(request().withSkillSet(List.of()), "AIMBASE", null, null, true, null))
                .doesNotContainKey("skill_set");
    }

    /** CR-175 TC-CHT-017: 생각 설정이 있을 때만 실행기에 싣는다. */
    @Test
    void thinking_is_sent_only_when_someone_set_it() {
        assertThat(ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", null, null, true, null))
                .doesNotContainKey("thinking");
        assertThat(ClaudeCliRunnerClient.buildBody(withConfig(ModelConfig.defaults().withThinkingOverride(true)),
                "AIMBASE", null, null, true, null).get("thinking")).isEqualTo(true);
        assertThat(ClaudeCliRunnerClient.buildBody(withConfig(ModelConfig.defaults().withThinkingOverride(false)),
                "AIMBASE", null, null, true, null).get("thinking")).isEqualTo(false);
    }

    /** CR-175 TC-CHT-017: 실행기 생각 이벤트는 생각 조각이 된다. */
    @Test
    void runner_thinking_event_becomes_thinking_chunk() {
        List<LLMStreamChunk> chunks = new ArrayList<>();
        ClaudeCliRunnerClient.handleStreamEvent(Map.of("type", "thinking", "delta", "생각 글"), "run-1", "m", chunks::add);

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).type()).isEqualTo("thinking");
        assertThat(chunks.get(0).delta()).isEqualTo("생각 글");
    }

    @Test
    @DisplayName("TC-CHT-083 CLI 연결 exposed_tools [bash] 에 파일 만들기를 켜면 허용 도구는 [bash], 통로 도구는 [create_file]")
    void channel_tools_are_sent_with_data_session_not_as_allowed_tools() {
        LLMRequest req = request().withDataChannel("cs-1", List.of("create_file"));

        Map<String, Object> body = ClaudeCliRunnerClient.buildBody(req, "NATIVE", null, null, true, List.of("bash"));

        assertThat(body.get("allowed_tools")).isEqualTo(List.of("bash"));
        assertThat(body.get("data_session_id")).isEqualTo("cs-1");
        assertThat(body.get("channel_tools")).isEqualTo(List.of("create_file"));
        assertThat(ClaudeCliRunnerClient.buildBody(request().withDataChannel("cs-1", List.of()), "NATIVE", null, null,
                true, List.of("bash"))).doesNotContainKeys("data_session_id", "channel_tools");
    }

    private static LLMRequest withConfig(ModelConfig config) {
        return new LLMRequest("claude-sonnet-4-5", List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")),
                null, config, true, "run-1");
    }

    /** CR-192 TC-TURN-003: 단계 시한이 있을 때만 실행기 턴 시한을 싣고, 서버는 그보다 여유 있게 기다린다(BIZ-310). */
    @Test
    void turn_timeout_is_sent_and_server_waits_longer() {
        ClaudeCliRunnerClient client = new ClaudeCliRunnerClient(
                java.net.http.HttpClient.newHttpClient(), java.time.Duration.ofSeconds(660), java.time.Duration.ofSeconds(60));
        LLMRequest thirtyMin = request().withTurnTimeout(java.time.Duration.ofMillis(1_800_000));

        assertThat(ClaudeCliRunnerClient.buildBody(thirtyMin, "AIMBASE", null, null, true, null).get("turn_timeout_ms"))
                .isEqualTo(1_800_000L);
        assertThat(client.requestTimeoutFor(thirtyMin)).isEqualTo(java.time.Duration.ofSeconds(1860));
    }

    /** CR-192 TC-TURN-003: 턴 시한이 서버 대기보다 짧으면 서버 대기는 설정값 그대로. */
    @Test
    void short_turn_timeout_keeps_configured_server_wait() {
        ClaudeCliRunnerClient client = new ClaudeCliRunnerClient(
                java.net.http.HttpClient.newHttpClient(), java.time.Duration.ofSeconds(660), java.time.Duration.ofSeconds(60));

        assertThat(client.requestTimeoutFor(request().withTurnTimeout(java.time.Duration.ofMillis(300_000))))
                .isEqualTo(java.time.Duration.ofSeconds(660));
    }

    /** CR-192 TC-TURN-003: 턴 시한이 없으면 필드를 싣지 않고 서버 대기는 설정값. */
    @Test
    void no_turn_timeout_sends_no_field() {
        ClaudeCliRunnerClient client = new ClaudeCliRunnerClient(
                java.net.http.HttpClient.newHttpClient(), java.time.Duration.ofSeconds(660), java.time.Duration.ofSeconds(60));

        assertThat(ClaudeCliRunnerClient.buildBody(request(), "AIMBASE", null, null, true, null))
                .doesNotContainKey("turn_timeout_ms");
        assertThat(client.requestTimeoutFor(request())).isEqualTo(java.time.Duration.ofSeconds(660));
    }
}
