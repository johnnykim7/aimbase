package com.platform.api;

import org.springframework.http.HttpStatusCode;
import org.springframework.web.server.ResponseStatusException;

/**
 * 응답 본문에 오류 코드를 싣는 거절. {@link ResponseStatusException} 의 사유는 기본 오류 본문에 실리지 않아
 * 소비앱이 상태 번호만 받는다. 소비앱이 코드로 다음 행동을 정하는 창구(CR-217 회사 준비 창구 등)에서 쓴다.
 */
public class ErrorCodeException extends ResponseStatusException {

    public ErrorCodeException(HttpStatusCode status, String code) {
        super(status, code);
    }

    public String code() {
        return getReason();
    }
}
