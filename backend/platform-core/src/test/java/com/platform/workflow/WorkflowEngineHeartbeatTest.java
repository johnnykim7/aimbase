package com.platform.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.WorkflowEntity;
import com.platform.domain.WorkflowRunEntity;
import com.platform.monitoring.PlatformMetrics;
import com.platform.repository.PendingApprovalRepository;
import com.platform.repository.WorkflowRepository;
import com.platform.repository.WorkflowRunRepository;
import com.platform.workflow.event.WorkflowEventPublisher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("승인 뒤 다시 도는 실행의 살아 있음 기록 (CR-235, BIZ-353)")
class WorkflowEngineHeartbeatTest {

    @SuppressWarnings("unchecked")
    private static <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> p =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    @Test
    @DisplayName("TC-RUNLIVE-008 승인으로 다시 돌기 시작하면 running 저장 뒤 기록을 지금 시각으로 쓴다")
    void resumeWritesHeartbeat() {
        WorkflowRepository workflowRepository = mock(WorkflowRepository.class);
        WorkflowRunRepository runRepository = mock(WorkflowRunRepository.class);
        PendingApprovalRepository approvalRepository = mock(PendingApprovalRepository.class);
        when(runRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        WorkflowEngine engine = new WorkflowEngine(workflowRepository, runRepository, approvalRepository,
                new ObjectMapper(), List.of(), mock(PlatformMetrics.class), mock(WorkflowEventPublisher.class),
                null, null, null,
                provider(mock(com.platform.agent.ActiveCliWorkerRegistry.class)),
                provider(mock(com.platform.llm.ConnectionAdapterFactory.class)),
                provider(new WorkflowCancellationRegistry()), null, null, null);

        WorkflowRunEntity paused = new WorkflowRunEntity();
        paused.setId(UUID.randomUUID());
        paused.setWorkflowId("wf");
        paused.setStatus("pending_approval");
        paused.setCurrentStep("approve");
        paused.setStartedAt(OffsetDateTime.now().minusHours(1));
        paused.setHeartbeatAt(OffsetDateTime.now().minusMinutes(10));
        WorkflowEntity workflow = new WorkflowEntity();
        workflow.setId("wf");
        workflow.setSteps(List.of());
        when(runRepository.findById(paused.getId())).thenReturn(Optional.of(paused));
        when(approvalRepository.findByActionLogId(paused.getId())).thenReturn(List.of());
        when(workflowRepository.findById("wf")).thenReturn(Optional.of(workflow));

        OffsetDateTime before = OffsetDateTime.now();
        engine.resume(paused.getId(), true, "ok");

        InOrder order = inOrder(runRepository);
        // 실행 스레드가 같은 엔티티를 이어 고치므로 상태가 아니라 저장과 기록의 차례를 본다
        order.verify(runRepository).save(paused);
        order.verify(runRepository).touchHeartbeat(
                argThat((Collection<UUID> ids) -> ids.size() == 1 && ids.contains(paused.getId())),
                argThat(at -> {
                    assertThat(at).isAfterOrEqualTo(before);
                    return true;
                }));
    }
}
