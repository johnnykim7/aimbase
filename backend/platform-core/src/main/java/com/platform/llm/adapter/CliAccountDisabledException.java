package com.platform.llm.adapter;

import com.platform.llm.ConnectionGroupSelector;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CR-213 BIZ-313: CLI 계정의 조직이 Claude Code 구독 사용을 막아 CLI 가 답하지 못했다.
 * 실행기에는 닿았으므로 {@code cli_runner_unreachable:} 로 감싸지 않는다.
 *
 * <p>메시지는 실행기가 낸 머리 {@code cli_account_disabled:<계정 폴더>:} 만 둔다(API 가이드 § 25-3). CLI 안내 글은 cause 에 남는다.
 * 연결 묶음은 이 머리로 그 계정을 빼고 다음 멤버로 넘기고, 단일 커넥션 비실시간은 503 이다.
 */
public class CliAccountDisabledException extends RuntimeException {

    private static final Pattern HEAD = Pattern.compile(
            Pattern.quote(ConnectionGroupSelector.ACCOUNT_DISABLED_PREFIX) + "[^\\s\"\\\\]*");

    public CliAccountDisabledException(String message, Throwable cause) {
        super(message, cause);
    }

    /** 예외 사슬의 메시지에서 머리를 찾는다. 실행기 오류 본문(JSON)에 싸여 와도 찾는다. 없으면 null. */
    static CliAccountDisabledException from(Throwable failure) {
        Throwable cur = failure;
        for (int i = 0; i < 10 && cur != null; i++) {
            String msg = cur.getMessage();
            if (msg != null) {
                Matcher m = HEAD.matcher(msg);
                if (m.find()) return new CliAccountDisabledException(m.group(), failure);
            }
            cur = cur.getCause() == cur ? null : cur.getCause();
        }
        return null;
    }
}
