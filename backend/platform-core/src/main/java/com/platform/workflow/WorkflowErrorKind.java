package com.platform.workflow;

/**
 * CR-210 BIZ-309: 워크플로우 run 실패 결과 {@code error.kind} 값. 소비앱(입찰대행 CR-212)과 맞춘 1판 약속이라
 * 값을 바꾸거나 더하면 소비앱이 따라 바뀐다. 이 밖의 실패는 {@code kind} 를 싣지 않는다.
 */
public enum WorkflowErrorKind {
    /** CLI 계정의 구독 사용 한도(CR-161 한도 머리) */
    USAGE_LIMIT,
    /** 단계 시한({@code timeout_ms}) 또는 실행기 턴 시한 */
    TIMEOUT
}
