package com.platform.workflow.step;

import com.platform.agent.AgentOrchestrator;
import com.platform.agent.SubagentRequest;
import com.platform.agent.SubagentResult;
import com.platform.workflow.StepContext;
import com.platform.workflow.model.WorkflowStep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-192 TC-TURN-001: AGENT_CALL 단계가 적은 timeout_ms 만 실행기 턴 시한으로 싣는다(BIZ-310).
 *
 * <p>timeout_ms 를 적지 않으면 단계 결과를 기다리는 시간은 기본 120000 이지만 턴 시한은 비워 실행기 설정값을 쓰게 한다.
 */
@ExtendWith(MockitoExtension.class)
class AgentCallStepExecutorCr192Test {

    @Mock private AgentOrchestrator orchestrator;

    private static final StepContext CTX = new StepContext("run-1", "wf-1", "sess-1", Map.of(), Map.of());

    private SubagentRequest single(Map<String, Object> extra) {
        Map<String, Object> config = new HashMap<>(Map.of("description", "분석", "prompt", "공고문을 분석한다"));
        config.putAll(extra);
        when(orchestrator.runSingle(any())).thenReturn(SubagentResult.completed("rid", "child", "결과", null,
                null, 0L, OffsetDateTime.now(), null, null));
        new AgentCallStepExecutor(orchestrator, null).execute(step(config), CTX);
        ArgumentCaptor<SubagentRequest> captor = ArgumentCaptor.forClass(SubagentRequest.class);
        verify(orchestrator).runSingle(captor.capture());
        return captor.getValue();
    }

    private static WorkflowStep step(Map<String, Object> config) {
        return new WorkflowStep("step-A", "agent step", WorkflowStep.StepType.AGENT_CALL, config,
                List.of(), null, null, null);
    }

    @Test
    void step_timeout_is_sent_as_turn_timeout() {
        SubagentRequest req = single(Map.of("timeout_ms", 1_800_000));

        assertThat(req.turnTimeoutMs()).isEqualTo(1_800_000L);
        assertThat(req.timeoutMs()).isEqualTo(1_800_000L);
    }

    @Test
    void no_step_timeout_leaves_turn_timeout_empty() {
        SubagentRequest req = single(Map.of());

        assertThat(req.turnTimeoutMs()).isNull();
        assertThat(req.timeoutMs()).isEqualTo(120_000L);
    }

    @Test
    void zero_or_negative_step_timeout_leaves_turn_timeout_empty() {
        assertThat(single(Map.of("timeout_ms", 0)).turnTimeoutMs()).isNull();
    }

    @Test
    void negative_step_timeout_leaves_turn_timeout_empty() {
        assertThat(single(Map.of("timeout_ms", -1)).turnTimeoutMs()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void multi_agent_sends_each_agents_own_timeout() {
        when(orchestrator.runParallel(any())).thenReturn(
                new AgentOrchestrator.OrchestratedResult(List.of(), "", null, 0L, 0, 0));
        Map<String, Object> config = Map.of("agents", List.of(
                Map.of("description", "가", "prompt", "가 작업", "timeout_ms", 600_000),
                Map.of("description", "나", "prompt", "나 작업")));

        new AgentCallStepExecutor(orchestrator, null).execute(step(config), CTX);

        ArgumentCaptor<List<SubagentRequest>> captor = ArgumentCaptor.forClass(List.class);
        verify(orchestrator).runParallel(captor.capture());
        assertThat(captor.getValue()).extracting(SubagentRequest::turnTimeoutMs)
                .containsExactly(600_000L, null);
    }

    @Test
    void subagent_request_treats_non_positive_turn_timeout_as_empty() {
        SubagentRequest req = new SubagentRequest("d", "p", null, null, SubagentRequest.IsolationMode.NONE,
                false, 1000L, Map.of(), null, null, null, null, null, null, true, null, 0L);
        assertThat(req.turnTimeoutMs()).isNull();
    }
}
