package com.platform.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.WorkflowRunEntity;
import com.platform.orchestrator.ChatRunRecorder;
import com.platform.repository.WorkflowRunRepository;
import com.platform.tenant.TenantContext;
import com.platform.workflow.event.WorkflowEventPublisher;
import com.platform.workflow.event.WorkflowRunEventRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 저장소는 테넌트별 행 목록을 들고 실제 SQL 과 같은 조건으로 답하는 가짜다. 진행 중 상태와 기록 시각 조건 자체는
 * 로컬 DB 에서 시험항목 IT-44-001 ~ 006 으로 본다.
 */
@DisplayName("진행 중 실행의 살아 있음 기록과 끊긴 실행 정리 (CR-235, BIZ-353, BIZ-354)")
class RunLivenessSweeperTest {

    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 10, 10, 0, 0, 0, ZoneOffset.UTC);
    private static final long HEARTBEAT_MS = 60_000;
    private static final long STALE_MS = 300_000;

    private final Map<String, List<WorkflowRunEntity>> db = new HashMap<>();
    private final Map<String, Set<UUID>> touched = new HashMap<>();
    private final Set<String> failingTenants = new java.util.HashSet<>();
    private final List<String> tenants = new ArrayList<>(List.of("t1", "t2"));

    private WorkflowRunRepository runs;
    private WorkflowCancellationRegistry registry;
    private ChatRunRecorder chatRuns;
    private WorkflowRunEventRecorder events;
    private WorkflowEventPublisher publisher;
    private RunLivenessSweeper sweeper;

    @BeforeEach
    void setUp() {
        tenants.forEach(t -> db.put(t, new ArrayList<>()));
        runs = mock(WorkflowRunRepository.class);
        registry = new WorkflowCancellationRegistry();
        chatRuns = mock(ChatRunRecorder.class);
        when(chatRuns.liveRunIds()).thenReturn(Set.of());
        events = mock(WorkflowRunEventRecorder.class);
        publisher = mock(WorkflowEventPublisher.class);

        when(runs.touchHeartbeat(any(), any())).thenAnswer(inv -> {
            Collection<UUID> ids = inv.getArgument(0);
            OffsetDateTime at = inv.getArgument(1);
            touched.computeIfAbsent(TenantContext.getTenantId(), k -> new java.util.HashSet<>()).addAll(ids);
            int n = 0;
            for (WorkflowRunEntity r : rows()) {
                if (ids.contains(r.getId()) && isRunning(r)) {
                    r.setHeartbeatAt(at);
                    n++;
                }
            }
            return n;
        });
        when(runs.findStaleRunning(any())).thenAnswer(inv -> {
            if (failingTenants.contains(TenantContext.getTenantId())) throw new IllegalStateException("db down");
            OffsetDateTime cutoff = inv.getArgument(0);
            return rows().stream().filter(r -> isRunning(r) && last(r).isBefore(cutoff)).map(this::copy).toList();
        });
        when(runs.closeIfStale(any(), anyString(), anyString(), any(), anyString(), any())).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            String from = inv.getArgument(1);
            OffsetDateTime cutoff = inv.getArgument(5);
            for (WorkflowRunEntity r : rows()) {
                if (r.getId().equals(id) && from.equals(r.getStatus()) && last(r).isBefore(cutoff)) {
                    r.setStatus(inv.getArgument(2));
                    r.setCompletedAt(inv.getArgument(3));
                    r.setError(new ObjectMapper().readValue((String) inv.getArgument(4), Map.class));
                    return 1;
                }
            }
            return 0;
        });
        sweeper = newSweeper(HEARTBEAT_MS, STALE_MS);
    }

    private RunLivenessSweeper newSweeper(long heartbeatMs, long staleMs) {
        return new RunLivenessSweeper(runs, registry, chatRuns, events, publisher, () -> tenants,
                new ObjectMapper(), Clock.fixed(NOW.toInstant(), ZoneOffset.UTC), heartbeatMs, staleMs);
    }

    private List<WorkflowRunEntity> rows() {
        return db.get(TenantContext.getTenantId());
    }

    private static boolean isRunning(WorkflowRunEntity r) {
        return "running".equals(r.getStatus()) || "RUNNING".equals(r.getStatus());
    }

    private static OffsetDateTime last(WorkflowRunEntity r) {
        return r.getHeartbeatAt() != null ? r.getHeartbeatAt() : r.getStartedAt();
    }

    private WorkflowRunEntity copy(WorkflowRunEntity r) {
        WorkflowRunEntity c = new WorkflowRunEntity();
        c.setId(r.getId());
        c.setWorkflowId(r.getWorkflowId());
        c.setStatus(r.getStatus());
        c.setCurrentStep(r.getCurrentStep());
        c.setStartedAt(r.getStartedAt());
        c.setHeartbeatAt(r.getHeartbeatAt());
        c.setParentRunId(r.getParentRunId());
        return c;
    }

    private WorkflowRunEntity run(String tenant, String workflowId, String status, OffsetDateTime startedAt,
                                  OffsetDateTime heartbeatAt, String step) {
        WorkflowRunEntity r = new WorkflowRunEntity();
        r.setId(UUID.randomUUID());
        r.setWorkflowId(workflowId);
        r.setStatus(status);
        r.setStartedAt(startedAt);
        r.setHeartbeatAt(heartbeatAt);
        r.setCurrentStep(step);
        db.get(tenant).add(r);
        return r;
    }

    private static OffsetDateTime minutesAgo(long m) {
        return NOW.minusMinutes(m);
    }

    @Test
    @DisplayName("TC-RUNLIVE-001 이 서버에서 도는 워크플로우 실행, 자식 실행, 채팅 실행의 기록만 지금 시각으로 고친다")
    void touchesOnlyLiveRuns() {
        WorkflowRunEntity wf = run("t1", "wf", "running", minutesAgo(2), minutesAgo(1), "a");
        WorkflowRunEntity child = run("t1", "pwf", "running", minutesAgo(1), null, "c");
        WorkflowRunEntity chat = run("t1", null, "RUNNING", minutesAgo(1), null, null);
        WorkflowRunEntity done = run("t1", "wf", "completed", minutesAgo(2), minutesAgo(2), "a");
        WorkflowRunEntity pending = run("t1", "wf", "pending_approval", minutesAgo(3), minutesAgo(3), "h");
        WorkflowRunEntity other = run("t1", "wf", "running", minutesAgo(2), minutesAgo(1), "a");
        registry.begin(wf.getId().toString());
        registry.linkChild(child.getId().toString(), wf.getId().toString());
        when(chatRuns.liveRunIds()).thenReturn(Set.of(chat.getId()));

        sweeper.sweep();

        assertThat(touched.get("t1")).containsExactlyInAnyOrder(wf.getId(), child.getId(), chat.getId());
        assertThat(List.of(wf.getHeartbeatAt(), child.getHeartbeatAt(), chat.getHeartbeatAt())).containsOnly(NOW);
        assertThat(done.getHeartbeatAt()).isEqualTo(minutesAgo(2));
        assertThat(pending.getHeartbeatAt()).isEqualTo(minutesAgo(3));
        assertThat(other.getHeartbeatAt()).isEqualTo(minutesAgo(1));
    }

    @Test
    @DisplayName("TC-RUNLIVE-002 이 서버에서 오래 도는 실행은 시작이 1시간 전이어도 닫지 않는다")
    void longStepOnThisServerStaysOpen() {
        WorkflowRunEntity wf = run("t1", "wf", "running", minutesAgo(60), minutesAgo(1), "final");
        registry.begin(wf.getId().toString());

        sweeper.sweep();

        assertThat(wf.getStatus()).isEqualTo("running");
        verify(publisher, never()).runCompleted(any(), any(), anyString(), anyLong(), any());
    }

    @Test
    @DisplayName("TC-RUNLIVE-003 기록이 끊긴 워크플로우 실행은 failed 로 닫히고 이유, 단계 기록, 끝 신호가 남는다")
    @SuppressWarnings("unchecked")
    void closesStaleWorkflowRun() {
        OffsetDateTime lastBeat = minutesAgo(6);
        WorkflowRunEntity wf = run("t2", "lexflow-draft", "running", minutesAgo(30), lastBeat, "final");

        sweeper.sweep();

        assertThat(wf.getStatus()).isEqualTo("failed");
        assertThat(wf.getCompletedAt()).isEqualTo(NOW);
        Map<String, Object> error = wf.getError();
        assertThat(error).containsEntry("reason", "heartbeat_lost")
                .containsEntry("step", "final")
                .containsEntry("last_heartbeat_at", lastBeat.toString());
        assertThat((String) error.get("message")).isNotBlank();
        verify(events, times(1)).stepFailed(eq(wf.getId()), eq("final"), eq(0L), anyString(), eq(0));
        verify(publisher, times(1)).runCompleted(eq(wf.getId()), isNull(), eq("failed"),
                eq(30L * 60_000), (Map<String, Object>) any());
    }

    @Test
    @DisplayName("TC-RUNLIVE-004 기록이 한 번도 없는 실행은 시작 시각으로 본다")
    void usesStartedAtWhenNoHeartbeat() {
        WorkflowRunEntity old = run("t1", "wf", "running", minutesAgo(6), null, null);
        WorkflowRunEntity fresh = run("t1", "wf", "running", minutesAgo(1), null, null);

        sweeper.sweep();

        assertThat(old.getStatus()).isEqualTo("failed");
        assertThat(old.getError()).containsEntry("reason", "heartbeat_lost").doesNotContainKeys("step", "last_heartbeat_at");
        assertThat(fresh.getStatus()).isEqualTo("running");
        verify(events, never()).stepFailed(any(), any(), anyLong(), any(), anyInt());
    }

    @Test
    @DisplayName("TC-RUNLIVE-005 기록이 끊긴 채팅 실행은 FAILED 로 닫히고 단계 기록과 끝 신호는 없다")
    void closesStaleChatRun() {
        WorkflowRunEntity chat = run("t1", null, "RUNNING", minutesAgo(10), minutesAgo(6), null);

        sweeper.sweep();

        assertThat(chat.getStatus()).isEqualTo("FAILED");
        assertThat(chat.getCompletedAt()).isEqualTo(NOW);
        assertThat(chat.getError()).containsEntry("reason", "heartbeat_lost");
        verify(events, never()).stepFailed(any(), any(), anyLong(), any(), anyInt());
        verify(publisher, never()).runCompleted(any(), any(), anyString(), anyLong(), any());
    }

    @Test
    @DisplayName("TC-RUNLIVE-006 승인 대기, 끝난 실행, 이 서버의 실행, 그 사이 끝난 실행은 그대로 둔다")
    void leavesOthersUntouched() {
        WorkflowRunEntity pending = run("t1", "wf", "pending_approval", minutesAgo(60), minutesAgo(60), "h");
        WorkflowRunEntity completed = run("t1", "wf", "completed", minutesAgo(60), minutesAgo(60), "a");
        WorkflowRunEntity cancelled = run("t1", "wf", "cancelled", minutesAgo(60), minutesAgo(60), "a");
        WorkflowRunEntity local = run("t1", "wf", "running", minutesAgo(60), minutesAgo(10), "a");
        registry.begin(local.getId().toString());
        WorkflowRunEntity raced = run("t1", "wf", "running", minutesAgo(60), minutesAgo(10), "a");
        // 조회 뒤 다른 쪽(실행 스레드, 강제 취소)이 먼저 끝 상태를 쓴다
        doAnswer(inv -> {
            WorkflowRunEntity seen = copy(raced);
            raced.setStatus("cancelled");
            return List.of(seen, copy(local));
        }).when(runs).findStaleRunning(any());

        sweeper.sweep();

        assertThat(List.of(pending.getStatus(), completed.getStatus(), cancelled.getStatus(), local.getStatus(),
                raced.getStatus())).containsExactly("pending_approval", "completed", "cancelled", "running", "cancelled");
        assertThat(raced.getError()).isNull();
        verify(events, never()).stepFailed(any(), any(), anyLong(), any(), anyInt());
        verify(publisher, never()).runCompleted(any(), any(), anyString(), anyLong(), any());
    }

    @Test
    @DisplayName("TC-RUNLIVE-007 한 테넌트 조회가 실패해도 다음 테넌트는 정리하고, 시한이 주기의 3배보다 짧으면 기동하지 않는다")
    void tenantFailureAndSettingCheck() {
        failingTenants.add("t1");
        run("t1", "wf", "running", minutesAgo(10), minutesAgo(6), "a");
        WorkflowRunEntity next = run("t2", "wf", "running", minutesAgo(10), minutesAgo(6), "a");

        sweeper.sweep();

        assertThat(next.getStatus()).isEqualTo("failed");
        assertThat(TenantContext.getTenantId()).isNull();
        assertThatThrownBy(() -> newSweeper(60_000, 179_999))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("stale-ms");
        assertThatThrownBy(() -> newSweeper(0, 300_000)).isInstanceOf(IllegalStateException.class);
    }
}
