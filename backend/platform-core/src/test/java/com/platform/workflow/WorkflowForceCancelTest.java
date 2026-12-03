package com.platform.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.WorkflowEntity;
import com.platform.domain.WorkflowRunEntity;
import com.platform.monitoring.PlatformMetrics;
import com.platform.repository.PendingApprovalRepository;
import com.platform.repository.WorkflowRepository;
import com.platform.repository.WorkflowRunRepository;
import com.platform.workflow.event.WorkflowEventPublisher;
import com.platform.workflow.model.WorkflowStep;
import com.platform.workflow.step.StepExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("WorkflowEngine 강제 취소의 끝 상태 (CR-216, BIZ-319)")
class WorkflowForceCancelTest {

    private WorkflowRepository workflowRepository;
    private WorkflowRunRepository runRepository;
    private WorkflowEventPublisher publisher;
    private WorkflowCancellationRegistry registry;
    private BlockingStep step;
    private WorkflowEngine engine;
    /** 저장 호출마다 그때의 상태. 실행 스레드와 강제 취소가 같은 목록에 남긴다. */
    private final List<String> saved = Collections.synchronizedList(new ArrayList<>());

    @SuppressWarnings("unchecked")
    private static <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> p =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    /** 첫 단계는 release 가 올 때까지 붙들고, failWith 가 있으면 그 예외로 끝난다. */
    static class BlockingStep implements StepExecutor {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicInteger calls = new AtomicInteger();
        volatile RuntimeException failWith;

        @Override
        public WorkflowStep.StepType supports() {
            return WorkflowStep.StepType.LLM_CALL;
        }

        @Override
        public Map<String, Object> execute(WorkflowStep s, StepContext c) {
            calls.incrementAndGet();
            entered.countDown();
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (failWith != null) throw failWith;
            return Map.of("output", "ok");
        }
    }

    @BeforeEach
    void setUp() {
        workflowRepository = mock(WorkflowRepository.class);
        runRepository = mock(WorkflowRunRepository.class);
        publisher = mock(WorkflowEventPublisher.class);
        registry = new WorkflowCancellationRegistry();
        step = new BlockingStep();
        when(runRepository.save(any())).thenAnswer(inv -> record(inv.getArgument(0)));
        when(runRepository.saveAndFlush(any())).thenAnswer(inv -> record(inv.getArgument(0)));
        engine = new WorkflowEngine(
                workflowRepository, runRepository, mock(PendingApprovalRepository.class), new ObjectMapper(),
                List.of(step), mock(PlatformMetrics.class), publisher, null, null, null,
                provider(mock(com.platform.agent.ActiveCliWorkerRegistry.class)),
                provider(mock(com.platform.llm.ConnectionAdapterFactory.class)),
                provider(registry), null, null, null);

        WorkflowEntity wf = new WorkflowEntity();
        wf.setId("wf");
        wf.setSteps(List.of(
                Map.of("id", "s1", "type", "LLM_CALL", "config", Map.of()),
                Map.of("id", "s2", "type", "LLM_CALL", "config", Map.of(), "dependsOn", List.of("s1"))));
        wf.setErrorHandling(Map.of("retryMaxAttempts", 2, "retryDelayMs", 10));
        when(workflowRepository.findByIdAndIsActiveTrue("wf")).thenReturn(Optional.of(wf));
    }

    private WorkflowRunEntity record(WorkflowRunEntity r) {
        if (r.getId() == null) r.setId(UUID.randomUUID());
        saved.add(r.getStatus());
        return r;
    }

    /** API 스레드가 DB 에서 다시 읽은 것처럼 실행 스레드의 것과 다른 객체를 준다. */
    private static WorkflowRunEntity dbCopy(UUID id, String status) {
        WorkflowRunEntity r = new WorkflowRunEntity();
        r.setId(id);
        r.setWorkflowId("wf");
        r.setStatus(status);
        return r;
    }

    private void awaitThreadEnd(UUID id) throws InterruptedException {
        long until = System.currentTimeMillis() + 5000;
        while (registry.isActive(id.toString()) && System.currentTimeMillis() < until) {
            Thread.sleep(20);
        }
        assertThat(registry.isActive(id.toString())).isFalse();
    }

    @Test
    @DisplayName("TC-FCANCEL-001 단계 도중 강제 취소하면 그 뒤 결과 저장과 완료 저장이 없고 다음 단계도 돌지 않는다")
    void forceCancelDuringStepKeepsCancelled() throws Exception {
        WorkflowRunEntity run = engine.execute("wf", Map.of(), null);
        UUID id = run.getId();
        assertThat(step.entered.await(5, TimeUnit.SECONDS)).isTrue();
        when(runRepository.findById(id)).thenReturn(Optional.of(dbCopy(id, "running")));

        WorkflowRunEntity result = engine.cancelRun(id, true);
        int savesAtCancel = saved.size();
        step.release.countDown();
        awaitThreadEnd(id);

        assertThat(result.getStatus()).isEqualTo("cancelled");
        assertThat(saved.subList(savesAtCancel, saved.size())).isEmpty();
        assertThat(saved).doesNotContain("completed", "failed");
        assertThat(step.calls.get()).isEqualTo(1);
        verify(publisher, times(1)).runCompleted(eq(id), any(), eq("cancelled"), anyLong());
        verify(publisher, never()).runCompleted(eq(id), any(), eq("completed"), anyLong());
        assertThat(registry.isForceCancelled(id.toString())).isFalse();
    }

    @Test
    @DisplayName("TC-FCANCEL-002 강제 취소 뒤 단계가 실패하면 다시 시도하지 않고 실패도 쓰지 않는다")
    void forceCancelStopsRetry() throws Exception {
        WorkflowRunEntity run = engine.execute("wf", Map.of(), null);
        UUID id = run.getId();
        assertThat(step.entered.await(5, TimeUnit.SECONDS)).isTrue();
        when(runRepository.findById(id)).thenReturn(Optional.of(dbCopy(id, "running")));

        engine.cancelRun(id, true);
        step.failWith = new RuntimeException("CLI process exited during turn (code=143)");
        step.release.countDown();
        awaitThreadEnd(id);

        assertThat(step.calls.get()).isEqualTo(1);
        assertThat(saved).doesNotContain("failed", "completed");
        verify(publisher, never()).runCompleted(eq(id), any(), eq("failed"), anyLong(), any());
        verify(publisher, never()).stepFailed(any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("TC-FCANCEL-005 실행 스레드가 먼저 완료를 쓴 뒤 온 강제 취소는 완료를 바꾸지 않는다")
    void forceCancelAfterCompletionKeepsCompleted() {
        UUID id = UUID.randomUUID();
        registry.begin(id.toString());
        when(runRepository.findById(id)).thenReturn(
                Optional.of(dbCopy(id, "running")), Optional.of(dbCopy(id, "completed")));

        WorkflowRunEntity result = engine.cancelRun(id, true);

        assertThat(result.getStatus()).isEqualTo("completed");
        assertThat(saved).isEmpty();
        verify(publisher, never()).runCompleted(eq(id), any(), eq("cancelled"), anyLong());
    }

    @Test
    @DisplayName("TC-FCANCEL-005 이 서버에 실행 스레드가 없는 run 의 강제 취소는 표식을 남기지 않는다")
    void forceCancelWithoutThreadLeavesNoMark() {
        UUID id = UUID.randomUUID();
        when(runRepository.findById(id)).thenReturn(Optional.of(dbCopy(id, "running")));

        WorkflowRunEntity result = engine.cancelRun(id, true);

        assertThat(result.getStatus()).isEqualTo("cancelled");
        assertThat(registry.isCancelRequested(id.toString())).isFalse();
        assertThat(registry.isForceCancelled(id.toString())).isFalse();
    }

    @Test
    @DisplayName("TC-FCANCEL-006 자식 run 은 부모의 표식과 잠금을 보고, 연결을 끊으면 보지 않는다")
    void childFollowsParentMarks() {
        WorkflowCancellationRegistry r = new WorkflowCancellationRegistry();
        r.linkChild("child", "parent");
        r.linkChild("grandchild", "child");

        r.request("parent");
        assertThat(r.isCancelRequested("grandchild")).isTrue();
        assertThat(r.isForceCancelled("grandchild")).isFalse();
        r.markForceCancelled("parent");
        assertThat(r.isForceCancelled("child")).isTrue();
        assertThat(r.isForceCancelled("grandchild")).isTrue();
        assertThat(r.rootOf("grandchild")).isEqualTo("parent");
        assertThat(r.descendantsOf("parent")).containsExactlyInAnyOrder("child", "grandchild");
        assertThat(r.locked("grandchild", () -> r.locked("parent", () -> "reentrant"))).isEqualTo("reentrant");

        r.unlinkChild("child");
        assertThat(r.isForceCancelled("child")).isFalse();
        assertThat(r.isCancelRequested("grandchild")).isFalse();
        assertThat(r.descendantsOf("parent")).isEmpty();
    }
}
