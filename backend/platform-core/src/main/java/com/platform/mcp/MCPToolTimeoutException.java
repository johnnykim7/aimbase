package com.platform.mcp;

/**
 * MCP 서버가 요청 제한 시간 안에 답하지 않았다(CR-248).
 *
 * <p>요청은 이미 서버에 닿아 돌고 있을 수 있다. 같은 요청을 다시 보내면 같은 일이 겹쳐 돌므로
 * {@link MCPServerClient} 와 {@link MCPToolExecutor} 는 이 예외에서 다시 보내지 않는다. 다시 보낼지는 부른 쪽이 정한다.</p>
 */
public class MCPToolTimeoutException extends RuntimeException {

    private static final int RETRY_AFTER_SECONDS = 30;

    public MCPToolTimeoutException(String toolName, int timeoutSeconds, Throwable cause) {
        super("MCP tool '" + toolName + "' did not answer within " + timeoutSeconds
                + " seconds. It may still be running on the server.", cause);
    }

    public int getRetryAfterSeconds() {
        return RETRY_AFTER_SECONDS;
    }
}
