package com.platform.workflow;

/**
 * CR-216(BIZ-319): 강제 취소로 끝난 run 의 실행 스레드가 LLM 을 새로 부르거나 run 기록을 쓰려 할 때 던진다.
 * 끝 상태와 끝 이벤트는 강제 취소가 이미 정했으므로, 받는 쪽은 실패로 세거나 다시 시도하지 않고 그대로 올린다.
 */
public class WorkflowRunCancelledException extends RuntimeException {

    public WorkflowRunCancelledException(String runId) {
        super("workflow run force-cancelled: " + runId);
    }
}
