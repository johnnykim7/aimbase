package com.platform.rag;

import com.platform.mcp.RetryLaterException;

/**
 * 검색 서버(RAG 사이드카)를 쓰도록 설정됐는데 아직 붙지 않은 동안의 검색과 글 넣기 거절(CR-243).
 *
 * <p>GlobalExceptionHandler 가 503 과 {@code Retry-After} 로 돌려준다. 호출자는 잠시 뒤 다시 시도하면 된다.
 * 사이드카는 모델을 실은 뒤에 창구를 열고, api 는 붙지 못하면 주기적으로 다시 붙는다(MCPRagClient.maintainConnection).</p>
 */
public class RagSidecarConnectingException extends RetryLaterException {

    private static final int RETRY_AFTER_SECONDS = 30;

    public RagSidecarConnectingException() {
        super("RAG sidecar is connecting. Retry shortly.", RETRY_AFTER_SECONDS);
    }
}
