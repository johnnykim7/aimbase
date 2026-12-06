package com.platform.orchestrator.approval;

import com.platform.orchestrator.approval.ChatTurnRegistry.ChatTurn;
import com.platform.orchestrator.stream.StreamEvent;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * CR-185, CR-230: 열린 대화 턴에서 사용자 쪽 답(승인 결정, 화면 조작 결과)을 기다린다.
 *
 * <p>조각 시간마다 중지와 마감을 보고, 연결 확인 간격마다 스트림에 주석 줄을 보내 끊겼는지 본다(BIZ-242, BIZ-338).
 */
public final class TurnWaiter {

    public enum End { DONE, TIMEOUT, CANCELLED }

    public record Result<T>(End end, T value) {}

    private final Clock clock;
    private final long sliceMillis;
    private final long keepAliveMillis;

    public TurnWaiter(Clock clock, long sliceMillis, long keepAliveMillis) {
        this.clock = clock;
        this.sliceMillis = sliceMillis;
        this.keepAliveMillis = keepAliveMillis;
    }

    public <T> Result<T> await(ChatTurn turn, CompletableFuture<T> future, OffsetDateTime expiresAt) {
        long lastBeat = clock.millis();
        while (true) {
            try {
                return new Result<>(End.DONE, future.get(sliceMillis, TimeUnit.MILLISECONDS));
            } catch (TimeoutException e) {
                // 아래에서 중지, 마감, 끊김을 본다
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return new Result<>(End.CANCELLED, null);
            } catch (ExecutionException e) {
                return new Result<>(End.CANCELLED, null);
            }
            if (turn.cancelled().get()) return new Result<>(End.CANCELLED, null);
            if (!OffsetDateTime.now(clock).isBefore(expiresAt)) return new Result<>(End.TIMEOUT, null);
            if (clock.millis() - lastBeat >= keepAliveMillis) {
                AtomicBoolean lost = new AtomicBoolean(false);
                if (!turn.emit(new StreamEvent.KeepAlive(lost)) || lost.get()) return new Result<>(End.CANCELLED, null);
                lastBeat = clock.millis();
            }
        }
    }
}
