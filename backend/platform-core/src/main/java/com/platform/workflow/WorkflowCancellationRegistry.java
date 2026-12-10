package com.platform.workflow;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * CR-121: 워크플로우 run 의 협조적 중지 표식을 보관하는 공유 레지스트리.
 *
 * <p>기존에는 {@link WorkflowEngine} 의 private Set 에만 있어 스텝 실행기에서 취소 여부를 볼 수 없었다.
 * LARGE_INPUT(자체 청크 병렬 루프) 같은 장시간 스텝이 진행 중 취소를 감지해 남은 청크를 건너뛰려면
 * 실행기도 같은 표식을 조회해야 하므로 별도 빈으로 분리한다.
 *
 * <p>{@link WorkflowEngine} 는 스텝 경계에서, 실행기는 청크 경계에서 {@link #isCancelRequested(String)} 를
 * 검사한다. 단일 노드 메모리 표식이며(멀티노드 강제 kill 은 worker registry 경유), best-effort 다.
 *
 * <p>CR-216(BIZ-319): 강제 취소는 run 의 끝 상태를 정한다. 그 뒤 실행 스레드가 run 기록을 덮거나 LLM 을 새로
 * 띄우지 않도록 강제 표식을 실행 스레드가 끝날 때까지 둔다. 강제 취소의 취소됨 쓰기와 실행 스레드의 저장은
 * {@link #locked(String, Supplier)} 로 차례를 정한다. 하위 워크플로우의 자식 run 은 부모에 이어 두어 표식과 잠금을
 * 맨 위 run 기준으로 본다.
 */
@Component
public class WorkflowCancellationRegistry {

    /** 자식 run 연결을 따라 올라가는 상한. 연결이 잘못 돌아도 끝나게 한다. */
    private static final int MAX_DEPTH = 32;
    private static final int LOCK_STRIPES = 64;

    private final Set<String> cancelRequests = ConcurrentHashMap.newKeySet();
    private final Set<String> forceCancelled = ConcurrentHashMap.newKeySet();
    /** 이 서버에서 실행 스레드가 도는 run. 강제 취소가 지울 스레드 없는 표식을 남기지 않게 한다. */
    private final Set<String> activeRuns = ConcurrentHashMap.newKeySet();
    /** 자식 run 에서 부모 run 으로. */
    private final Map<String, String> parentOf = new ConcurrentHashMap<>();
    // 가상 스레드에서 잡으므로 synchronized 가 아니라 ReentrantLock 이다
    private final ReentrantLock[] locks = new ReentrantLock[LOCK_STRIPES];

    public WorkflowCancellationRegistry() {
        for (int i = 0; i < LOCK_STRIPES; i++) locks[i] = new ReentrantLock();
    }

    /** runId 에 중지 요청을 건다. 이미 걸려 있으면 false. */
    public boolean request(String runId) {
        return cancelRequests.add(runId);
    }

    /** runId 나 그 위 run 에 중지 요청이 걸려 있는지. */
    public boolean isCancelRequested(String runId) {
        return anyInChain(runId, cancelRequests);
    }

    /** CR-216: 강제 취소로 끝 상태가 정해졌다고 표시한다. 협조 표식도 함께 건다. */
    public void markForceCancelled(String runId) {
        cancelRequests.add(runId);
        forceCancelled.add(runId);
    }

    /** CR-216: runId 나 그 위 run 이 강제 취소로 끝났는지. */
    public boolean isForceCancelled(String runId) {
        return anyInChain(runId, forceCancelled);
    }

    /** CR-216: 실행 스레드를 띄우기 직전에 부른다. 끝나면 {@link #clear(String)} 가 지운다. */
    public void begin(String runId) {
        activeRuns.add(runId);
    }

    /** CR-216: 이 서버에서 그 run 의 실행 스레드가 도는지. */
    public boolean isActive(String runId) {
        return activeRuns.contains(runId);
    }

    /**
     * CR-235 BIZ-353: 이 서버에서 실행 스레드가 도는 run 과 그 아래에서 도는 하위 워크플로우 자식 run.
     * 살아 있음 기록을 고칠 대상이고, 감시기가 닫지 않을 대상이다.
     */
    public Set<String> liveRunIds() {
        Set<String> out = new java.util.HashSet<>(activeRuns);
        out.addAll(parentOf.keySet());
        return out;
    }

    /** CR-216: 하위 워크플로우의 자식 run 을 부모 run 에 잇는다. */
    public void linkChild(String childRunId, String parentRunId) {
        if (childRunId != null && parentRunId != null && !childRunId.equals(parentRunId)) {
            parentOf.put(childRunId, parentRunId);
        }
    }

    /** CR-216: 자식 run 이 끝나면 연결을 끊는다. */
    public void unlinkChild(String childRunId) {
        if (childRunId != null) parentOf.remove(childRunId);
    }

    /** CR-216: 그 run 아래에 이어진 자식 run 들(손자 포함). */
    public List<String> descendantsOf(String runId) {
        List<String> out = new ArrayList<>();
        for (String child : parentOf.keySet()) {
            String p = parentOf.get(child);
            for (int d = 0; p != null && d < MAX_DEPTH; d++) {
                if (p.equals(runId)) {
                    out.add(child);
                    break;
                }
                p = parentOf.get(p);
            }
        }
        return out;
    }

    /**
     * CR-216: 맨 위 run 의 잠금 안에서 일을 한다. 강제 취소의 취소됨 쓰기와 실행 스레드의 run 기록 저장이
     * 겹치지 않게 하려는 것이다. 잠금 안에서는 DB 쓰기 한 번 정도만 하고 원격 호출과 이벤트 발행은 밖에서 한다.
     */
    public <T> T locked(String runId, Supplier<T> work) {
        ReentrantLock lock = locks[Math.floorMod(rootOf(runId).hashCode(), LOCK_STRIPES)];
        lock.lock();
        try {
            return work.get();
        } finally {
            lock.unlock();
        }
    }

    /** run 종료 시 표식 정리(메모리 누수 방지). */
    public void clear(String runId) {
        cancelRequests.remove(runId);
        forceCancelled.remove(runId);
        activeRuns.remove(runId);
    }

    String rootOf(String runId) {
        String id = runId;
        for (int d = 0; d < MAX_DEPTH; d++) {
            String p = parentOf.get(id);
            if (p == null) return id;
            id = p;
        }
        return id;
    }

    private boolean anyInChain(String runId, Set<String> marks) {
        String id = runId;
        for (int d = 0; id != null && d < MAX_DEPTH; d++) {
            if (marks.contains(id)) return true;
            id = parentOf.get(id);
        }
        return false;
    }
}
