package com.platform.llm.adapter;

import com.platform.llm.ConnectionGroupSelector;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CR-254 BIZ-371: Claude 가 연결의 API 키를 거절했다. 담당자가 키를 바꿔야 풀리므로 다른 계정 문제와 같이 단일 커넥션 비실시간은 503 이다.
 *
 * <p>메시지는 머리와 정해 둔 글만 둔다(API 가이드 § 25-3). 공급자가 보낸 글에는 키 일부가 실릴 수 있어 cause 에만 남긴다.
 */
public class ApiKeyRejectedException extends RuntimeException {

    private static final String PROVIDER_PREFIX = "llm_api_key_rejected:";
    private static final String REASON = " Invalid API key";
    private static final Pattern CLI_HEAD = Pattern.compile(
            Pattern.quote(ConnectionGroupSelector.ACCOUNT_KEY_REJECTED_PREFIX) + "[^\\s\"\\\\]*");

    private ApiKeyRejectedException(String head, Throwable cause) {
        super(head + REASON, cause);
    }

    /** 공급자 API 를 직접 부르는 연결의 키 거절. */
    static ApiKeyRejectedException ofProvider(String provider, Throwable cause) {
        return new ApiKeyRejectedException(PROVIDER_PREFIX + provider + ":", cause);
    }

    /** 예외 사슬의 메시지에서 실행기가 붙인 머리를 찾는다. 실행기 오류 본문(JSON)에 싸여 와도 찾는다. 없으면 null. */
    static ApiKeyRejectedException from(Throwable failure) {
        Throwable cur = failure;
        for (int i = 0; i < 10 && cur != null; i++) {
            String msg = cur.getMessage();
            if (msg != null) {
                Matcher m = CLI_HEAD.matcher(msg);
                if (m.find()) return new ApiKeyRejectedException(m.group(), failure);
            }
            cur = cur.getCause() == cur ? null : cur.getCause();
        }
        return null;
    }
}
