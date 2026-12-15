package com.platform.mcp;

/**
 * 요청을 처리하지 않았고 잠시 뒤 같은 요청을 다시 보내면 되는 거절(CR-248).
 * GlobalExceptionHandler 가 503 과 {@code Retry-After} 로 돌려준다.
 */
public class RetryLaterException extends IllegalStateException {

    private final int retryAfterSeconds;

    public RetryLaterException(String message, int retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public int getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
