package com.platform.speech;

import org.springframework.http.HttpStatus;

/** CR-261: 발음 사전 등록 거절. 화면이 code 로 문구를 고른다. */
public class PronunciationException extends RuntimeException {

    public static final String INVALID = "pronunciation_invalid";
    public static final String DUPLICATE = "pronunciation_duplicate";
    public static final String NOT_FOUND = "pronunciation_not_found";

    private final HttpStatus status;

    public PronunciationException(HttpStatus status, String code) {
        super(code);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
