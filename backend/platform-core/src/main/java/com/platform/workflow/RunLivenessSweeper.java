package com.platform.workflow;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.WorkflowRunEntity;
import com.platform.orchestrator.ChatRunRecorder;
import com.platform.repository.WorkflowRunRepository;
import com.platform.tenant.TenantContext;
import com.platform.tenant.TenantDataSourceManager;
import com.platform.workflow.event.WorkflowEventPublisher;
import com.platform.workflow.event.WorkflowRunEventRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * CR-235 BIZ-353, BIZ-354: api 가 내려가 실행 스레드가 사라진 진행 중 실행을 실패로 닫는다.
 *
 * <p>실행 스레드는 실행을 시작한 api 안에만 있어, api 가 내려가면 상태를 끝으로 바꿀 주체가 없고 다시 켠 api 도
 * 앞서 돌던 실행을 찾지 않았다. 주기마다 테넌트별로 이 서버에서 도는 실행의 기록을 먼저 고치고, 기록이 시한보다
 * 오래된 진행 중 실행을 조건부 갱신으로 닫는다. 같은 DB 를 쓰는 다른 api 의 실행은 그 api 가 기록을 고치므로 닫히지 않는다.
 *
 * <p>승인 대기(pending_approval)는 실행 스레드 없이 기다리는 정상 상태라 조회에 넣지 않는다(시한은 CR-174 감시기).
 */
@Component
public class RunLivenessSweeper {

    private static final Logger log = LoggerFactory.getLogger(RunLivenessSweeper.class);

    public static final String REASON = "heartbeat_lost";
    static final String WORKFLOW_RUNNING = "running";
    static final String WORKFLOW_FAILED = "failed";

    private final WorkflowRunRepository runs;
    private final WorkflowCancellationRegistry registry;
    private final ChatRunRecorder chatRuns;
    private final WorkflowRunEventRecorder events;
    private final WorkflowEventPublisher publisher;
    private final Supplier<Collection<String>> tenants;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Duration stale;

    @Autowired
    public RunLivenessSweeper(WorkflowRunRepository runs, WorkflowCancellationRegistry registry,
                              ChatRunRecorder chatRuns, WorkflowRunEventRecorder events,
                              WorkflowEventPublisher publisher, TenantDataSourceManager tenantDataSourceManager,
                              ObjectMapper objectMapper,
                              @Value("${aimbase.workflow.run-liveness.heartbeat-ms:60000}") long heartbeatMs,
                              @Value("${aimbase.workflow.run-liveness.stale-ms:300000}") long staleMs) {
        this(runs, registry, chatRuns, events, publisher,
                () -> tenantDataSourceManager.getAllCachedDataSources().keySet(),
                objectMapper, Clock.systemUTC(), heartbeatMs, staleMs);
    }

    RunLivenessSweeper(WorkflowRunRepository runs, WorkflowCancellationRegistry registry, ChatRunRecorder chatRuns,
                       WorkflowRunEventRecorder events, WorkflowEventPublisher publisher,
                       Supplier<Collection<String>> tenants, ObjectMapper objectMapper, Clock clock,
                       long heartbeatMs, long staleMs) {
        // 시한이 기록 주기에 너무 가까우면 기록이 한 번만 늦어도 살아 있는 실행을 닫는다
        if (heartbeatMs <= 0 || staleMs < heartbeatMs * 3) {
            throw new IllegalStateException("aimbase.workflow.run-liveness.stale-ms(" + staleMs
                    + ") must be at least 3 times heartbeat-ms(" + heartbeatMs + ")");
        }
        this.runs = runs;
        this.registry = registry;
        this.chatRuns = chatRuns;
        this.events = events;
        this.publisher = publisher;
        this.tenants = tenants;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.stale = Duration.ofMillis(staleMs);
    }

    @Scheduled(fixedDelayString = "${aimbase.workflow.run-liveness.heartbeat-ms:60000}",
               initialDelayString = "${aimbase.workflow.run-liveness.heartbeat-ms:60000}")
    public void sweep() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Set<UUID> live = liveRunIds();
        for (String tenantId : tenants.get()) {
            try {
                TenantContext.setTenantId(tenantId);
                if (!live.isEmpty()) runs.touchHeartbeat(live, now);
                int closed = closeStale(now, live);
                if (closed > 0) {
                    log.info("CR-235 tenant {} 살아 있음 기록이 끊긴 실행 {}건을 실패로 닫음", tenantId, closed);
                }
            } catch (Exception e) {
                log.warn("CR-235 tenant {} 실행 살아 있음 감시 실패: {}", tenantId, e.getMessage());
            } finally {
                TenantContext.clear();
            }
        }
    }

    private Set<UUID> liveRunIds() {
        Set<UUID> ids = new HashSet<>(chatRuns.liveRunIds());
        for (String id : registry.liveRunIds()) {
            try {
                ids.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // 실행 번호는 늘 UUID 다. 아닌 표식은 DB 에 같은 행이 없어 기록할 대상이 아니다
            }
        }
        return ids;
    }

    private int closeStale(OffsetDateTime now, Set<UUID> live) {
        OffsetDateTime cutoff = now.minus(stale);
        int closed = 0;
        for (WorkflowRunEntity run : runs.findStaleRunning(cutoff)) {
            if (live.contains(run.getId())) continue;
            boolean workflowRun = WORKFLOW_RUNNING.equals(run.getStatus());
            String to = workflowRun ? WORKFLOW_FAILED : ChatRunRecorder.STATUS_FAILED;
            Map<String, Object> error = errorOf(run);
            if (runs.closeIfStale(run.getId(), run.getStatus(), to, now, toJson(error), cutoff) == 0) continue;
            closed++;
            log.info("CR-235 run {} 살아 있음 기록 끊김(마지막 {}, 단계 {}). {} 로 닫음",
                    run.getId(), run.getHeartbeatAt(), run.getCurrentStep(), to);
            if (workflowRun) announce(run, now, error);
        }
        return closed;
    }

    /** 워크플로우 실행은 단계 기록과 끝 신호를 남겨 실행 끝 회신(BIZ-143)과 실행 구독이 실패를 받게 한다. */
    private void announce(WorkflowRunEntity run, OffsetDateTime now, Map<String, Object> error) {
        // 단계가 언제 시작해 몇 번 시도했는지는 실행 스레드만 알았다. 남은 기록이 없어 0 으로 둔다
        if (run.getCurrentStep() != null && events != null) {
            events.stepFailed(run.getId(), run.getCurrentStep(), 0L, (String) error.get("message"), 0);
        }
        if (publisher != null) {
            long durationMs = run.getStartedAt() != null
                    ? Duration.between(run.getStartedAt(), now).toMillis() : 0L;
            publisher.runCompleted(run.getId(), run.getParentRunId(), WORKFLOW_FAILED, durationMs, error);
        }
    }

    private Map<String, Object> errorOf(WorkflowRunEntity run) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("reason", REASON);
        if (run.getCurrentStep() != null) fields.put("step", run.getCurrentStep());
        if (run.getHeartbeatAt() != null) fields.put("last_heartbeat_at", run.getHeartbeatAt().toString());
        OffsetDateTime last = run.getHeartbeatAt() != null ? run.getHeartbeatAt() : run.getStartedAt();
        return WorkflowRunError.ofReason(fields,
                "The server running this run stopped; no heartbeat since " + last);
    }

    private String toJson(Map<String, Object> error) {
        try {
            return objectMapper.writeValueAsString(error);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("run error is not serializable", e);
        }
    }
}
