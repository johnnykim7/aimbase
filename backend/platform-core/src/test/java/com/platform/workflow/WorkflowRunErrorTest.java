package com.platform.workflow;

import com.platform.llm.adapter.CliAccountLimitedException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-210 TC-WFERR-001, TC-WFERR-002. */
class WorkflowRunErrorTest {

    @Test
    void agent_failure_kind_comes_from_timeout_flag_or_reason() {
        assertThat(WorkflowRunError.kindOfAgentFailure(true, "anything")).isEqualTo(WorkflowErrorKind.TIMEOUT);
        assertThat(WorkflowRunError.kindOfAgentFailure(false, "CLI failed: turn timeout after 600s"))
                .isEqualTo(WorkflowErrorKind.TIMEOUT);
        assertThat(WorkflowRunError.kindOfAgentFailure(false,
                "cli_account_limited:resets_at=:type=usage_limit:codex turn failed: usage limit"))
                .isEqualTo(WorkflowErrorKind.USAGE_LIMIT);
        // CR-192 의 두 시한 실패 문구. 실행기가 끊은 실패는 CR-082 말머리가 앞에 붙어도 시한 실패다.
        assertThat(WorkflowRunError.kindOfAgentFailure(true, "Subagent execution timed out"))
                .isEqualTo(WorkflowErrorKind.TIMEOUT);
        assertThat(WorkflowRunError.kindOfAgentFailure(false, "java.lang.RuntimeException: "
                + "cli_runner_unreachable:RuntimeException:Runner stream error: turn timeout after 25s"))
                .isEqualTo(WorkflowErrorKind.TIMEOUT);
        assertThat(WorkflowRunError.kindOfAgentFailure(false, "java.lang.RuntimeException: "
                + "cli_runner_unreachable:RuntimeException:Runner stream error: codex turn failed: 401"))
                .isNull();
        assertThat(WorkflowRunError.kindOfAgentFailure(false, "codex turn failed: model overloaded")).isNull();
        assertThat(WorkflowRunError.kindOfAgentFailure(false, null)).isNull();
    }

    @Test
    void exception_kind_is_found_along_cause_chain() {
        RuntimeException retried = new RuntimeException("retries exhausted",
                new CliAccountLimitedException("cli_account_limited:resets_at=:type=usage_limit:limit", null));
        assertThat(WorkflowRunError.kindOf(retried)).isEqualTo(WorkflowErrorKind.USAGE_LIMIT);

        RuntimeException wrapped = new RuntimeException("step failed",
                new WorkflowStepFailure("AGENT_CALL failed: turn timeout after 600s", WorkflowErrorKind.TIMEOUT));
        assertThat(WorkflowRunError.kindOf(wrapped)).isEqualTo(WorkflowErrorKind.TIMEOUT);

        assertThat(WorkflowRunError.kindOf(new IllegalStateException("boom"))).isNull();
    }

    @Test
    void step_failure_error_has_step_error_message_and_kind() {
        Map<String, Object> error = WorkflowRunError.of("review",
                new WorkflowStepFailure("AGENT_CALL failed: turn timeout after 600s", WorkflowErrorKind.TIMEOUT));

        assertThat(error).containsExactly(
                Map.entry("step", "review"),
                Map.entry("error", "AGENT_CALL failed: turn timeout after 600s"),
                Map.entry("message", "AGENT_CALL failed: turn timeout after 600s"),
                Map.entry("kind", "TIMEOUT"));
    }

    /** CR-219 TC-WFERR-003. */
    @Test
    void usage_limit_error_carries_resets_at_from_limit_head() {
        String head = "cli_account_limited:resets_at=1796301780:type=usage_limit:";
        RuntimeException retried = new RuntimeException("Step 'judge' failed after 1 attempt(s): " + head,
                new CliAccountLimitedException(head, new RuntimeException(head + "codex turn failed: usage limit")));
        assertThat(WorkflowRunError.of("judge", retried)).containsExactly(
                Map.entry("step", "judge"),
                Map.entry("error", "Step 'judge' failed after 1 attempt(s): " + head),
                Map.entry("message", "Step 'judge' failed after 1 attempt(s): " + head),
                Map.entry("kind", "USAGE_LIMIT"),
                Map.entry("resetsAt", "2026-12-03T12:43:00Z"));

        // AGENT_CALL 하위 실행 실패는 사유 글에만 머리가 있다(우진비드 12-03 실패와 같은 모양).
        String agentReason = "AGENT_CALL failed: com.platform.llm.adapter.CliAccountLimitedException: " + head;
        RuntimeException agent = new RuntimeException("Step 'judge_review_issues' failed after 1 attempt(s): " + agentReason,
                new WorkflowStepFailure(agentReason, WorkflowRunError.kindOfAgentFailure(false, agentReason)));
        assertThat(WorkflowRunError.of("judge_review_issues", agent))
                .containsEntry("kind", "USAGE_LIMIT")
                .containsEntry("resetsAt", "2026-12-03T12:43:00Z");

        String emptyHead = "cli_account_limited:resets_at=:type=usage_limit:";
        assertThat(WorkflowRunError.of("judge", new CliAccountLimitedException(emptyHead, null)))
                .containsEntry("kind", "USAGE_LIMIT")
                .doesNotContainKey("resetsAt");

        assertThat(WorkflowRunError.of("judge",
                new WorkflowStepFailure("AGENT_CALL failed: " + head + " then turn timeout after 600s", WorkflowErrorKind.TIMEOUT)))
                .containsEntry("kind", "TIMEOUT")
                .doesNotContainKey("resetsAt");
    }

    @Test
    void failure_without_step_or_kind_has_error_and_message_only() {
        assertThat(WorkflowRunError.of(null, new IllegalStateException("boom")))
                .containsExactly(Map.entry("error", "boom"), Map.entry("message", "boom"));
        assertThat(WorkflowRunError.of(null, new NullPointerException()))
                .containsEntry("error", "java.lang.NullPointerException")
                .containsEntry("message", "java.lang.NullPointerException");
    }

    @Test
    void reason_failure_keeps_fields_and_adds_message_without_kind() {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("reason", "approval_timeout");
        fields.put("detail", "step=approve");

        Map<String, Object> error = WorkflowRunError.ofReason(fields, "Approval timed out at step=approve");

        assertThat(error).containsExactly(
                Map.entry("reason", "approval_timeout"),
                Map.entry("detail", "step=approve"),
                Map.entry("message", "Approval timed out at step=approve"));
        assertThat(fields).doesNotContainKey("message");
    }
}
