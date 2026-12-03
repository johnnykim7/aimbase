package com.platform.runner.codexcli;

import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.ObservedToolEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-210 TC-CODEX-003, TC-CODEX-004, TC-CODEX-005. */
class CodexEventReaderTest {

    private static Map<String, Object> agentMessage(String id, String text) {
        return Map.of("type", "item.completed", "item", Map.of("id", id, "type", "agent_message", "text", text));
    }

    @Test
    void reads_thread_last_answer_tool_and_tokens() {
        List<LLMStreamChunk.ObservedTool> live = new ArrayList<>();
        CodexEventReader reader = new CodexEventReader(live::add);
        Map<String, Object> call = Map.of("id", "c1", "type", "mcp_tool_call", "server", "aimbase-server",
                "tool", "search_docs", "arguments", Map.of("q", "입찰 공고"));

        reader.accept(Map.of("type", "thread.started", "thread_id", "th-1"));
        reader.accept(Map.of("type", "turn.started"));
        reader.accept(agentMessage("m1", "자료를 먼저 찾아보겠습니다."));
        reader.accept(Map.of("type", "item.started", "item", call));
        reader.accept(Map.of("type", "item.completed", "item", Map.of("id", "c1", "type", "mcp_tool_call",
                "server", "aimbase-server", "tool", "search_docs", "arguments", Map.of("q", "입찰 공고"),
                "result", Map.of("content", List.of(Map.of("type", "text", "text", "공고 3건"))))));
        reader.accept(agentMessage("m2", "공고는 3건입니다."));
        reader.accept(Map.of("type", "turn.completed", "usage",
                Map.of("input_tokens", 100, "cached_input_tokens", 40, "output_tokens", 20)));

        assertThat(reader.succeeded()).isTrue();
        assertThat(reader.threadId()).isEqualTo("th-1");
        assertThat(reader.answer()).isEqualTo("공고는 3건입니다.");
        assertThat(reader.toolCalls()).isEqualTo(1);
        List<ObservedToolEvent> observed = reader.observedTools();
        assertThat(observed).hasSize(1);
        // Claude 일꾼과 같이 서버 앞머리 없는 원래 도구 이름이다.
        assertThat(observed.get(0).toolName()).isEqualTo("search_docs");
        assertThat(observed.get(0).input()).isEqualTo(Map.of("q", "입찰 공고"));
        assertThat(observed.get(0).output()).isEqualTo("공고 3건");
        assertThat(live).extracting(LLMStreamChunk.ObservedTool::output).containsExactly(null, "공고 3건");
        assertThat(reader.usage().inputTokens()).isEqualTo(60);
        assertThat(reader.usage().cacheReadInputTokens()).isEqualTo(40);
        assertThat(reader.usage().outputTokens()).isEqualTo(20);
    }

    @Test
    void tool_call_ending_in_error_keeps_error_as_output_and_unfinished_call_keeps_input() {
        CodexEventReader reader = new CodexEventReader(null);
        reader.accept(Map.of("type", "item.completed", "item", Map.of("id", "c1", "type", "mcp_tool_call",
                "tool", "read_page", "error", Map.of("message", "not found"))));
        reader.accept(Map.of("type", "item.started", "item", Map.of("id", "c2", "type", "mcp_tool_call",
                "tool", "search_docs", "arguments", Map.of("q", "x"))));

        assertThat(reader.observedTools()).extracting(ObservedToolEvent::toolName, ObservedToolEvent::output)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("read_page", "error: not found"),
                        org.assertj.core.groups.Tuple.tuple("search_docs", null));
    }

    @Test
    void failed_turn_uses_codex_message() {
        CodexEventReader reader = new CodexEventReader(null);
        reader.accept(Map.of("type", "thread.started", "thread_id", "th-1"));
        reader.accept(Map.of("type", "turn.failed", "error", Map.of("message", "stream disconnected")));

        assertThat(reader.succeeded()).isFalse();
        assertThat(reader.failureMessage(1, "")).isEqualTo("codex turn failed: stream disconnected");
    }

    @Test
    void turn_without_completed_is_failure_with_stderr_tail() {
        CodexEventReader reader = new CodexEventReader(null);
        reader.accept(Map.of("type", "thread.started", "thread_id", "th-1"));
        reader.accept(agentMessage("m1", "중간 글"));

        assertThat(reader.succeeded()).isFalse();
        assertThat(reader.failureMessage(0, "mcp server failed to start"))
                .isEqualTo("codex exited without turn.completed (code=0): mcp server failed to start");
        assertThat(reader.failureMessage(2, null))
                .isEqualTo("codex exited without turn.completed (code=2): (no output)");
    }

    @Test
    void completed_turn_with_bad_exit_code_names_the_code() {
        CodexEventReader reader = new CodexEventReader(null);
        reader.accept(Map.of("type", "turn.completed", "usage", Map.of()));
        reader.accept(Map.of("type", "error", "message", "rollout write failed"));

        assertThat(reader.succeeded()).isTrue();
        assertThat(reader.failureMessage(1, "")).isEqualTo("codex exited with code 1: rollout write failed");
    }

    @Test
    void usage_limit_failures_get_account_limited_head() {
        String head = "cli_account_limited:resets_at=:type=usage_limit:";
        assertThat(CodexEventReader.USAGE_LIMIT_HEAD).isEqualTo(head);

        CodexEventReader limit = new CodexEventReader(null);
        limit.accept(Map.of("type", "turn.failed", "error",
                Map.of("message", "You've hit your usage limit. Try again later.")));
        assertThat(limit.failureMessage(1, "")).startsWith(head)
                .endsWith("codex turn failed: You've hit your usage limit. Try again later.");

        CodexEventReader credits = new CodexEventReader(null);
        credits.accept(Map.of("type", "error", "message", "Out of credits"));
        assertThat(credits.failureMessage(1, "")).startsWith(head);

        CodexEventReader other = new CodexEventReader(null);
        other.accept(Map.of("type", "turn.failed", "error", Map.of("message", "model overloaded")));
        assertThat(other.failureMessage(1, "")).isEqualTo("codex turn failed: model overloaded");
    }

    @Test
    void usage_limit_only_on_stderr_is_still_detected() {
        CodexEventReader reader = new CodexEventReader(null);
        reader.accept(Map.of("type", "turn.failed", "error", Map.of("message", "request failed")));

        assertThat(reader.failureMessage(1, "ERROR: usage limit reached for this account"))
                .isEqualTo("cli_account_limited:resets_at=:type=usage_limit:codex turn failed: request failed"
                        + " | stderr: ERROR: usage limit reached for this account");
    }
}
