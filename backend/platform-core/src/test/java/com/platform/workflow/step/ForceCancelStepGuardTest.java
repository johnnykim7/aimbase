package com.platform.workflow.step;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agent.AgentOrchestrator;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.router.ModelRouter;
import com.platform.schema.SchemaValidator;
import com.platform.service.PromptTemplateService;
import com.platform.workflow.StepContext;
import com.platform.workflow.WorkflowCancellationRegistry;
import com.platform.workflow.WorkflowRunCancelledException;
import com.platform.workflow.model.WorkflowStep;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DisplayName("강제 취소된 run 의 단계는 LLM 을 새로 띄우지 않는다 (CR-216, BIZ-319)")
class ForceCancelStepGuardTest {

    private static final String RUN = "11111111-2222-3333-4444-555555555555";

    private WorkflowCancellationRegistry registry;
    private StepContext context;

    @SuppressWarnings("unchecked")
    private static <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> p =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    @BeforeEach
    void setUp() {
        registry = new WorkflowCancellationRegistry();
        context = new StepContext(RUN, "wf", "sess", Map.of(), new LinkedHashMap<>());
    }

    @Test
    @DisplayName("TC-FCANCEL-004 LLM_CALL 은 강제 표식이 서 있으면 모델과 연결을 부르지 않는다")
    void llmCallDoesNotCallAdapter() {
        ModelRouter router = mock(ModelRouter.class);
        ConnectionAdapterFactory factory = mock(ConnectionAdapterFactory.class);
        LlmCallStepExecutor executor = new LlmCallStepExecutor(router, factory, mock(PromptTemplateService.class),
                null, null, new SchemaValidator(new ObjectMapper()), null, null, null, null, provider(registry), null);
        registry.markForceCancelled(RUN);
        WorkflowStep step = new WorkflowStep("final.gen.1", "gen", WorkflowStep.StepType.LLM_CALL,
                Map.of("connection_id", "conn-1", "prompt", "hi"), List.of(), null, null, null);

        assertThatThrownBy(() -> executor.execute(step, context)).isInstanceOf(WorkflowRunCancelledException.class);
        verifyNoInteractions(router, factory);
    }

    @Test
    @DisplayName("TC-FCANCEL-004 AGENT_CALL 은 강제 표식이 서 있으면 서브에이전트를 띄우지 않는다")
    void agentCallDoesNotRunSubagent() {
        AgentOrchestrator orchestrator = mock(AgentOrchestrator.class);
        AgentCallStepExecutor executor = new AgentCallStepExecutor(orchestrator, null, provider(registry));
        registry.markForceCancelled(RUN);
        WorkflowStep step = new WorkflowStep("agent", "agent", WorkflowStep.StepType.AGENT_CALL,
                Map.of("prompt", "hi"), List.of(), null, null, null);

        assertThatThrownBy(() -> executor.execute(step, context)).isInstanceOf(WorkflowRunCancelledException.class);
        verifyNoInteractions(orchestrator);
    }

    @Test
    @DisplayName("TC-FCANCEL-003 검사 반복은 작성이 강제 취소 예외를 내면 다음 회차를 띄우지 않고 올린다")
    void evaluatorLoopStopsOnGeneratorCancel() {
        LlmCallStepExecutor llm = mock(LlmCallStepExecutor.class);
        when(llm.execute(any(), any())).thenThrow(new WorkflowRunCancelledException(RUN));
        EvaluatorLoopStepExecutor loop = new EvaluatorLoopStepExecutor(llm, mock(PromptTemplateService.class),
                mock(CodeCheckRunner.class));

        assertThatThrownBy(() -> loop.execute(loopStep(), context)).isInstanceOf(WorkflowRunCancelledException.class);
        verify(llm, times(1)).execute(any(), any());
    }

    @Test
    @DisplayName("TC-FCANCEL-003 검사 반복은 검사가 강제 취소 예외를 내면 검사를 다시 부르지 않고 올린다")
    void evaluatorLoopStopsOnEvaluatorCancel() {
        LlmCallStepExecutor llm = mock(LlmCallStepExecutor.class);
        when(llm.execute(any(), any()))
                .thenReturn(Map.of("output", "draft"))
                .thenThrow(new WorkflowRunCancelledException(RUN));
        EvaluatorLoopStepExecutor loop = new EvaluatorLoopStepExecutor(llm, mock(PromptTemplateService.class),
                mock(CodeCheckRunner.class));

        assertThatThrownBy(() -> loop.execute(loopStep(), context)).isInstanceOf(WorkflowRunCancelledException.class);
        verify(llm, times(2)).execute(any(), any());
    }

    private static WorkflowStep loopStep() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("max_iterations", 2);
        config.put("generator", Map.of("model", "m", "prompt", "draft"));
        config.put("evaluator", Map.of("model", "m2", "prompt", "check {{loop.generator_output}}"));
        config.put("pass_criteria", Map.of("type", "LLM_JUDGE"));
        return new WorkflowStep("final", "final", WorkflowStep.StepType.EVALUATOR_LOOP,
                config, List.of(), null, null, null);
    }
}
