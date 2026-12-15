package com.platform.rag;

import com.platform.mcp.RetryLaterException;

/**
 * 검색 서버가 다른 글이나 같은 문서를 넣는 중이라 이 글 넣기를 받지 않았다(CR-248, BIZ-369).
 * 저장된 조각은 바뀌지 않았다.
 */
public class RagIngestBusyException extends RetryLaterException {

    public RagIngestBusyException(int retryAfterSeconds) {
        super("RAG sidecar is busy ingesting. Retry the same document later.", retryAfterSeconds);
    }
}
