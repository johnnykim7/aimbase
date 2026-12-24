package com.platform.session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * CR-046: 세션별 중지(abort) 토큰 레지스트리.
 *
 * SSE 스트림 진입 시 register, abort 호출 시 cancel, 종료 시 clear.
 * OrchestratorEngine.chatStream() / ToolCallHandler.executeLoopStream() 매 iteration이
 * isCancelled를 체크하여 break 한다.
 *
 * <p>CR-175: 표시만 걸면 어댑터가 답을 끝까지 받은 뒤에야 끝이 나는 경로(Claude CLI 실행기)가 있다.
 * 그런 스트림은 {@link #onCancel} 로 멈춤 동작을 걸어 두고, 사용자가 중지하면 그 동작이 한 번 돈다.
 *
 * <p>CR-260: 실행기의 대화 작업자는 하나라, 앞 답이 끝나야 새 질문이 시작된다. 그런 스트림은 {@link #started} 로
 * 진행 중임을 알리고, 새 요청은 {@link #stopPrevious} 로 앞 답을 멈추고 끝나기를 기다린다(BIZ-393).
 */
@Component
public class CancellationRegistry {

    private static final Logger log = LoggerFactory.getLogger(CancellationRegistry.class);

    private final ConcurrentHashMap<String, AtomicBoolean> tokens = new ConcurrentHashMap<>();
    // 토큰은 요청마다 새로 만들어 같은 세션의 앞뒤 요청을 가른다. AtomicBoolean 은 동일성으로 비교된다.
    private final ConcurrentHashMap<AtomicBoolean, Runnable> hooks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, List<RunningAnswer>> running = new ConcurrentHashMap<>();
    private final long takeoverWaitMillis;
    private final long resendMillis;

    private record RunningAnswer(AtomicBoolean token, Runnable interrupt, CountDownLatch finished) {}

    public CancellationRegistry() {
        this(15_000, 500);
    }

    @Autowired
    public CancellationRegistry(@Value("${platform.chat.takeover-wait-ms:15000}") long takeoverWaitMillis) {
        this(takeoverWaitMillis, 500);
    }

    CancellationRegistry(long takeoverWaitMillis, long resendMillis) {
        this.takeoverWaitMillis = takeoverWaitMillis;
        this.resendMillis = resendMillis;
    }

    public AtomicBoolean register(String sessionId) {
        AtomicBoolean token = new AtomicBoolean(false);
        AtomicBoolean prev = tokens.put(sessionId, token);
        if (prev != null) {
            // 같은 세션의 새 요청이 앞 요청을 끊는 경우다. 비동기로 도는 멈춤 동작은 돌리지 않는다.
            // 실행기에 늦게 닿으면 방금 시작한 새 답을 멈출 수 있어, 멈춤은 stopPrevious 가 기다리며 보낸다.
            prev.set(true);
            hooks.remove(prev);
        }
        return token;
    }

    /**
     * CR-175: 이 토큰이 사용자 중지로 끊길 때 한 번 돌 동작을 건다. 이미 끊겼으면 바로 돈다.
     * 동작은 중지 요청을 붙잡지 않도록 따로 돈다.
     */
    public void onCancel(AtomicBoolean token, Runnable hook) {
        if (token == null || hook == null) return;
        hooks.put(token, hook);
        if (token.get()) fire(token);
    }

    public boolean cancel(String sessionId) {
        AtomicBoolean token = tokens.get(sessionId);
        if (token == null) return false;
        token.set(true);
        fire(token);
        return true;
    }

    /**
     * CR-185: 세션이 아니라 그 요청의 토큰을 끊는다. 승인을 기다리다 스트림이 끊긴 요청만 멈추고,
     * 그사이 같은 세션에 들어온 새 요청은 건드리지 않는다.
     */
    public void cancel(AtomicBoolean token) {
        if (token == null) return;
        token.set(true);
        fire(token);
    }

    public boolean isCancelled(String sessionId) {
        AtomicBoolean token = tokens.get(sessionId);
        return token != null && token.get();
    }

    public AtomicBoolean getToken(String sessionId) {
        return tokens.get(sessionId);
    }

    public void clear(String sessionId) {
        AtomicBoolean token = tokens.remove(sessionId);
        if (token != null) hooks.remove(token);
    }

    /**
     * CR-175: 그 요청의 토큰일 때만 지운다. 앞 요청이 늦게 끝나며 같은 세션의 새 요청 토큰을 지우면
     * 새 요청의 중지가 먹지 않는다.
     */
    public void clear(String sessionId, AtomicBoolean token) {
        if (token == null) return;
        tokens.remove(sessionId, token);
        hooks.remove(token);
    }

    /**
     * CR-260: 끝날 때까지 새 질문이 기다려야 하는 답을 시작했다. 부른 쪽은 이 뒤에 토큰을 다시 봐야 한다.
     * 그사이 온 새 요청은 이 답을 보지 못하고 지나갔을 수 있다.
     *
     * @param interrupt 답을 멈추는 동작. 답이 아직 실행기에 닿지 않았으면 듣지 않으므로 여러 번 불려도 되어야 한다
     */
    public void started(String sessionId, AtomicBoolean token, Runnable interrupt) {
        RunningAnswer answer = new RunningAnswer(token, interrupt, new CountDownLatch(1));
        running.compute(sessionId, (id, answers) -> {
            List<RunningAnswer> next = answers == null ? new ArrayList<>() : new ArrayList<>(answers);
            next.add(answer);
            return List.copyOf(next);
        });
    }

    /** CR-260: 답이 대화 기록 저장까지 끝났다. 시작을 알린 적이 없으면 아무것도 하지 않는다. */
    public void finished(String sessionId, AtomicBoolean token) {
        running.computeIfPresent(sessionId, (id, answers) -> {
            List<RunningAnswer> left = new ArrayList<>();
            for (RunningAnswer answer : answers) {
                if (answer.token() == token) answer.finished().countDown();
                else left.add(answer);
            }
            return left.isEmpty() ? null : List.copyOf(left);
        });
    }

    /**
     * CR-260 BIZ-393: 같은 세션에서 먼저 시작한 답을 멈추고 끝나기를 기다린다. 멈춤을 이 스레드에서 보내고 끝난 뒤에
     * 돌아가므로 늦게 닿은 멈춤이 새 답을 멈추지 않는다. 상한을 넘으면 그대로 돌아가 실행기에서 차례를 기다린다.
     */
    public void stopPrevious(String sessionId) {
        List<RunningAnswer> previous = running.getOrDefault(sessionId, List.of());
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(takeoverWaitMillis);
        for (RunningAnswer answer : previous) {
            answer.token().set(true);
            while (answer.finished().getCount() > 0) {
                long leftMillis = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
                if (leftMillis <= 0) {
                    log.warn("CR-260: 앞 답이 {}ms 안에 끝나지 않아 기다리지 않고 진행 (session={})",
                            takeoverWaitMillis, sessionId);
                    return;
                }
                interruptQuietly(answer);
                try {
                    if (answer.finished().await(Math.min(resendMillis, leftMillis), TimeUnit.MILLISECONDS)) break;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }

    private static void interruptQuietly(RunningAnswer answer) {
        try {
            answer.interrupt().run();
        } catch (RuntimeException e) {
            log.warn("CR-260: 앞 답 멈춤 전송 실패: {}", e.getMessage());
        }
    }

    public boolean isActive(String sessionId) {
        return tokens.containsKey(sessionId);
    }

    private void fire(AtomicBoolean token) {
        Runnable hook = hooks.remove(token);
        if (hook == null) return;
        Thread.ofVirtual().name("cancel-hook").start(() -> {
            try {
                hook.run();
            } catch (RuntimeException e) {
                log.warn("cancel hook failed: {}", e.getMessage());
            }
        });
    }
}
