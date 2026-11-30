package com.platform.runner.claudecli;

import java.time.Duration;
import java.util.Objects;

/**
 * CR-192: 요청 하나의 턴 시한(BIZ-310).
 *
 * <p>실행기가 요청을 받은 때({@code countFromMs})부터 {@code limit} 이 지나면 턴을 끊는다. 줄 서기, 일꾼 띄우기,
 * 같은 일꾼의 앞 턴 기다리기가 그 안에 든다. 단계 시한은 단계 전체의 시간이라 턴을 시작한 때부터 세면
 * 서버 대기보다 늦게 끊겨, 서버의 재시도가 같은 run 으로 왔을 때 앞 턴이 아직 일꾼을 잡고 있게 된다.
 *
 * <p>실행기의 일꾼 종류(Claude CLI, CR-210 Codex)가 같이 받는다. 값이 없는 요청은 이 값 없이 일꾼 설정값을
 * 턴을 시작한 때부터 센다.
 *
 * @param limit       받은 시한. 상한으로 줄였으면 상한
 * @param countFromMs 세기 시작한 때(실행기가 요청을 받은 때, epoch 밀리초)
 */
public record TurnTimeout(Duration limit, long countFromMs) {

    public TurnTimeout {
        Objects.requireNonNull(limit, "limit");
        if (limit.isZero() || limit.isNegative()) {
            throw new IllegalArgumentException("turn timeout must be positive: " + limit);
        }
    }

    /** 턴을 끊는 때(epoch 밀리초). */
    public long deadlineMs() {
        return countFromMs + limit.toMillis();
    }

    /** {@code nowMs} 에서 마감까지 남은 밀리초. 지났으면 0 이하. */
    public long remainingMs(long nowMs) {
        return deadlineMs() - nowMs;
    }

    /** 시한 실패 문구 {@code turn timeout after <초>s} 의 초. */
    public long limitSeconds() {
        return limit.toSeconds();
    }
}
