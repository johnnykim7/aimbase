package com.platform.runner.codexcli;

import com.platform.runner.claudecli.ClaudeCliException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * CR-210: run 번호마다 Codex 대화 하나를 기억한다. 한 run 안의 턴은 일꾼이 하나씩 돌린다.
 *
 * <p>동시에 도는 Codex 프로세스는 {@code codex-max-processes}(0 이면 상한 없음)까지이고, 넘으면
 * {@code process-queue-timeout-seconds} 동안 기다린다. 쉬는 대화는 Claude 일꾼과 같은 정리 주기와 기준으로 잊는다.
 */
public class CodexCliWorkerPool {

    private static final Logger log = LoggerFactory.getLogger(CodexCliWorkerPool.class);

    private final CodexCliWorker.Config config;
    private final Map<String, CodexCliWorker> runs = new ConcurrentHashMap<>();
    private final Semaphore processSlots;
    private final int maxProcesses;
    private final Duration queueTimeout;
    private final Duration idleThreshold;
    private final ScheduledExecutorService reaper;
    private final CodexCliWorker.ProcessSlots slots = new CodexCliWorker.ProcessSlots() {
        @Override public void acquire(String runId) { acquireSlot(runId); }
        @Override public void release() { if (processSlots != null) processSlots.release(); }
    };

    public CodexCliWorkerPool(CodexCliWorker.Config config, int maxProcesses, Duration queueTimeout,
                              Duration reaperInterval, Duration idleThreshold) {
        this.config = config;
        this.maxProcesses = Math.max(maxProcesses, 0);
        this.processSlots = maxProcesses > 0 ? new Semaphore(maxProcesses, true) : null;
        this.queueTimeout = queueTimeout != null && !queueTimeout.isNegative() ? queueTimeout : Duration.ZERO;
        this.idleThreshold = idleThreshold != null ? idleThreshold : Duration.ofMinutes(15);
        if (reaperInterval != null && reaperInterval.toMillis() > 0) {
            this.reaper = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "codex-worker-reaper");
                t.setDaemon(true);
                return t;
            });
            long periodMs = reaperInterval.toMillis();
            reaper.scheduleWithFixedDelay(this::reapIdle, periodMs, periodMs, TimeUnit.MILLISECONDS);
        } else {
            this.reaper = null;
        }
    }

    public CodexCliWorker.Config config() {
        return config;
    }

    /**
     * 이 run 의 일꾼을 돌려준다. 계정 폴더나 모델이 바뀌었으면 기억한 대화를 버리고 새 일꾼을 만든다.
     * 돌려준 일꾼은 lease 된 상태이고 호출자는 턴을 마치면 unlease 한다.
     */
    public CodexCliWorker acquire(String runId, String model, String configDir) {
        return runs.compute(runId, (id, current) -> {
            if (current != null && !current.isClosed()
                    && Objects.equals(current.model(), blankToNull(model))
                    && Objects.equals(current.configDir(), blankToNull(configDir))) {
                current.lease();
                return current;
            }
            if (current != null) {
                log.info("Run '{}': codex worker replaced (account folder or model changed)", id);
                current.close();
            }
            CodexCliWorker worker = new CodexCliWorker(id, model, configDir, config, slots);
            worker.lease();
            return worker;
        });
    }

    private void acquireSlot(String runId) {
        if (processSlots == null) return;
        try {
            if (processSlots.tryAcquire(queueTimeout.toMillis(), TimeUnit.MILLISECONDS)) return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ClaudeCliException("Run '" + runId + "': interrupted waiting for a codex process slot");
        }
        throw new ClaudeCliException("Run '" + runId + "': codex process slot wait timeout (max="
                + maxProcesses + ", waited=" + queueTimeout.toSeconds() + "s)");
    }

    /** CR-175: 그 run 에서 답하는 Codex 를 멈춘다. 대화는 남는다. */
    public int interruptRun(String runId) {
        CodexCliWorker w = runs.get(runId);
        return w != null && w.interrupt() ? 1 : 0;
    }

    /** 그 run 의 Codex 프로세스를 끊고 대화를 잊는다. */
    public boolean shutdownForRun(String runId) {
        CodexCliWorker w = runs.remove(runId);
        if (w == null) return false;
        w.close();
        log.info("Run '{}': codex worker shut down", runId);
        return true;
    }

    /** CR-121: 접두어로 시작하는 run 을 모두 닫는다. */
    public int shutdownForRunPrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) return 0;
        int closed = 0;
        for (String key : new ArrayList<>(runs.keySet())) {
            if (key.startsWith(prefix) && shutdownForRun(key)) closed++;
        }
        return closed;
    }

    public int activeRunCount() {
        return runs.size();
    }

    /** CR-121 과 같은 기준: 마지막 턴 뒤 기준 시간 넘게 쉬는 대화를 잊는다. 돌고 있거나 쓰는 중인 일꾼은 두지 않는다. */
    void reapIdle() {
        long now = System.currentTimeMillis();
        for (String key : new ArrayList<>(runs.keySet())) {
            // acquire 와 같은 키 잠금 안에서 판정해, 막 빌려 간 일꾼을 닫지 않는다.
            runs.computeIfPresent(key, (k, w) -> {
                if (w.isLeased() || w.isRunning() || now - w.lastActivityMs() <= idleThreshold.toMillis()) return w;
                w.close();
                log.info("Run '{}': idle codex worker reaped", k);
                return null;
            });
        }
    }

    public void shutdown() {
        if (reaper != null) reaper.shutdownNow();
        for (String key : new ArrayList<>(runs.keySet())) shutdownForRun(key);
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v;
    }
}
