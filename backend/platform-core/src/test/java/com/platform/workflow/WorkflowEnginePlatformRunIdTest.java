package com.platform.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.WorkflowRunEntity;
import com.platform.domain.master.PlatformWorkflowEntity;
import com.platform.monitoring.PlatformMetrics;
import com.platform.repository.PendingApprovalRepository;
import com.platform.repository.WorkflowRepository;
import com.platform.repository.WorkflowRunRepository;
import com.platform.workflow.event.WorkflowEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("WorkflowEngine 공용 워크플로우 실행 기록 번호 (CR-218, BIZ-325)")
class WorkflowEnginePlatformRunIdTest {

    private final List<String> savedWorkflowIds = new CopyOnWriteArrayList<>();
    private final List<UUID> savedParentRunIds = new CopyOnWriteArrayList<>();
    private WorkflowEngine engine;

    @SuppressWarnings("unchecked")
    private static <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> p =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    @BeforeEach
    void setUp() {
        WorkflowRunRepository runRepository = mock(WorkflowRunRepository.class);
        when(runRepository.save(any(WorkflowRunEntity.class))).thenAnswer(inv -> {
            WorkflowRunEntity run = inv.getArgument(0);
            if (run.getId() == null) {
                run.setId(UUID.randomUUID());
                savedWorkflowIds.add(String.valueOf(run.getWorkflowId()));
                savedParentRunIds.add(run.getParentRunId());
            }
            return run;
        });
        when(runRepository.saveAndFlush(any(WorkflowRunEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        engine = new WorkflowEngine(
                mock(WorkflowRepository.class),
                runRepository,
                mock(PendingApprovalRepository.class),
                new ObjectMapper(),
                List.of(),
                mock(PlatformMetrics.class),
                mock(WorkflowEventPublisher.class),
                null,
                null,
                null,
                provider(mock(com.platform.agent.ActiveCliWorkerRegistry.class)),
                provider(mock(com.platform.llm.ConnectionAdapterFactory.class)),
                provider(new WorkflowCancellationRegistry()),
                null,
                null,
                null);
    }

    private static PlatformWorkflowEntity platform(String id) {
        PlatformWorkflowEntity platform = new PlatformWorkflowEntity();
        platform.setId(id);
        platform.setName("공용");
        platform.setSteps(List.of());
        return platform;
    }

    @Test
    @DisplayName("TC-WFRUNID-001 하위 실행과 바로 실행의 실행 기록 번호는 platform: 상수와 공용 번호를 이은 값이다")
    void platformRunsUseSharedPrefix() {
        assertThat(WorkflowEngine.PLATFORM_WORKFLOW_ID_PREFIX).isEqualTo("platform:");
        assertThat(WorkflowEngine.platformWorkflowRunId("pw-1")).isEqualTo("platform:pw-1");

        UUID parentRunId = UUID.randomUUID();
        Map<String, Object> out = engine.executeSubWorkflowSync(platform("pw-sub"), Map.of(), parentRunId, "s1", null);

        assertThat(savedWorkflowIds.get(0)).isEqualTo("platform:pw-sub");
        assertThat(savedParentRunIds.get(0)).isEqualTo(parentRunId);
        assertThat(out).containsEntry("sub_workflow_id", "pw-sub").containsKey("sub_workflow_run_id");

        WorkflowRunEntity run = engine.executePlatform(platform("pw-direct"), Map.of(), null);

        assertThat(run.getWorkflowId()).isEqualTo("platform:pw-direct");
        assertThat(savedWorkflowIds.get(1)).isEqualTo("platform:pw-direct");
        assertThat(savedParentRunIds.get(1)).isNull();
    }
}
