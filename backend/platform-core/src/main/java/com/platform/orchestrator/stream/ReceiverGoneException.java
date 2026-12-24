package com.platform.orchestrator.stream;

/** CR-260 BIZ-394: 스트림을 받는 쪽이 연결을 끊어 이벤트를 보내지 못했다. */
public class ReceiverGoneException extends RuntimeException {

    public ReceiverGoneException(Throwable cause) {
        super("stream receiver is gone", cause);
    }
}
