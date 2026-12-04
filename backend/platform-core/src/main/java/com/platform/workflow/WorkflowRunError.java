package com.platform.workflow;

import com.platform.llm.ConnectionGroupSelector;
import com.platform.llm.adapter.CliAccountLimitedException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * CR-210 BIZ-309: 워크플로우 run 실패 결과 {@code error} 를 만든다.
 *
 * <p>예외로 끝난 실패는 {@code {step(단계 실패일 때), error, message, kind(종류가 있을 때), resetsAt(한도가 풀리는 시각을
 * 알 때)}} 이고 {@code message} 는 {@code error} 와 같은 글이다. 사유 코드로 끝난 실패는 지금 칸을 그대로 두고 {@code message} 만 더한다.
 * 실행 상세 화면과 실행 끝 콜백(BIZ-143)은 {@code error}, {@code step} 을 읽으므로 그 두 칸은 바꾸지 않는다.
 */
public final class WorkflowRunError {

    /** 실행기 턴 시한 실패 문구(ClaudeCliWorker, CodexCliWorker). CR-106 이어하기도 이 문구를 본다. */
    static final String TURN_TIMEOUT_MARK = "turn timeout after";
    private static final int MAX_CAUSE_DEPTH = 10;

    private WorkflowRunError() {}

    public static Map<String, Object> of(String stepId, Throwable failure) {
        String message = messageOf(failure);
        Map<String, Object> error = new LinkedHashMap<>();
        if (stepId != null) error.put("step", stepId);
        error.put("error", message);
        error.put("message", message);
        WorkflowErrorKind kind = kindOf(failure);
        if (kind != null) error.put("kind", kind.name());
        if (kind == WorkflowErrorKind.USAGE_LIMIT) {
            // CR-219: 소비앱은 오류 글을 읽지 않고 이 칸으로만 다시 돌릴 시각을 받는다.
            Instant resetsAt = resetsAtOf(failure);
            if (resetsAt != null) error.put("resetsAt", resetsAt.toString());
        }
        return error;
    }

    /** AGENT_CALL 하위 실행 실패는 한도 머리가 단계 실패 메시지의 사유 글에 있어 원인 사슬의 메시지를 다 본다. */
    static Instant resetsAtOf(Throwable failure) {
        Throwable cur = failure;
        for (int i = 0; i < MAX_CAUSE_DEPTH && cur != null; i++) {
            Instant at = CliAccountLimitedException.resetsAtIn(cur.getMessage());
            if (at != null) return at;
            cur = cur.getCause() == cur ? null : cur.getCause();
        }
        return null;
    }

    public static Map<String, Object> ofReason(Map<String, Object> fields, String message) {
        Map<String, Object> error = new LinkedHashMap<>(fields);
        error.put("message", message);
        return error;
    }

    /**
     * AGENT_CALL 하위 실행 실패의 종류. 하위 실행 결과는 사유를 글로만 갖고 있어 글에서 신호를 찾는다.
     *
     * @param timedOut 하위 실행이 단계 시한({@code timeout_ms})을 넘겼는가
     */
    public static WorkflowErrorKind kindOfAgentFailure(boolean timedOut, String reason) {
        if (timedOut) return WorkflowErrorKind.TIMEOUT;
        if (reason == null) return null;
        if (reason.contains(ConnectionGroupSelector.ACCOUNT_LIMITED_PREFIX)) return WorkflowErrorKind.USAGE_LIMIT;
        if (reason.contains(TURN_TIMEOUT_MARK)) return WorkflowErrorKind.TIMEOUT;
        return null;
    }

    /** 재시도가 마지막 실패를 원인으로 감싸 올리므로 원인 사슬을 따라 본다. 마지막 시도의 종류가 run 의 종류다. */
    static WorkflowErrorKind kindOf(Throwable failure) {
        Throwable cur = failure;
        for (int i = 0; i < MAX_CAUSE_DEPTH && cur != null; i++) {
            if (cur instanceof WorkflowStepFailure f && f.kind() != null) return f.kind();
            if (cur instanceof CliAccountLimitedException) return WorkflowErrorKind.USAGE_LIMIT;
            cur = cur.getCause() == cur ? null : cur.getCause();
        }
        return null;
    }

    private static String messageOf(Throwable failure) {
        String message = failure.getMessage();
        return message != null ? message : failure.getClass().getName();
    }
}
