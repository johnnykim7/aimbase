package com.platform.speech;

/**
 * CR-259: 소리가 나가기 시작한 뒤 끊겼다. 응답 본문으로 알릴 수 없으므로 처리기를 두지 않고 그대로 던져,
 * 서버가 응답을 정상 종료하지 않고 연결을 끊게 한다. 받는 쪽은 이것으로 소리가 덜 왔음을 안다(BIZ-386).
 */
public class TtsStreamBrokenException extends RuntimeException {

    public TtsStreamBrokenException(String message, Throwable cause) {
        super(message, cause);
    }
}
