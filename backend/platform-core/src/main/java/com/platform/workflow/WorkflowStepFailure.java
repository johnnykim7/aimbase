package com.platform.workflow;

/** CR-210: 실패 종류를 아는 단계 실패. run 의 {@code error.kind} 로 올라간다(BIZ-309). */
public class WorkflowStepFailure extends RuntimeException {

    private final WorkflowErrorKind kind;

    public WorkflowStepFailure(String message, WorkflowErrorKind kind) {
        super(message);
        this.kind = kind;
    }

    public WorkflowErrorKind kind() {
        return kind;
    }
}
