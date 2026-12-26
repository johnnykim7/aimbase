package com.platform.agent;

import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.TokenUsage;
import com.platform.orchestrator.ChatResponse;
import com.platform.orchestrator.OrchestratorEngine;
import com.platform.hook.HookDispatcher;
import com.platform.hook.HookOutput;
import com.platform.repository.SubagentRunRepository;
import com.platform.workflow.StepContext;
import com.platform.workflow.model.WorkflowStep;
import com.platform.workflow.step.AgentCallStepExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * CR-030 PRD-210: AgentCallStepExecutor 단위 테스트.
 */
@ExtendWith(MockitoExtension.class)
class AgentCallStepExecutorTest {

    @Mock private OrchestratorEngine orchestratorEngine;
    @Mock private SubagentRunRepository subagentRunRepository;
    @Mock private WorktreeManager worktreeManager;
    @Mock private HookDispatcher hookDispatcher;
    @Mock private SubagentLifecycleManager lifecycleManager;
    @Mock private AgentTypeRegistry agentTypeRegistry;
    @Mock private PlanService planService;
    @Mock private ConnectionAdapterFactory connectionAdapterFactory;

    private AgentCallStepExecutor executor;

    @BeforeEach
    void setUp() {
        lenient().when(hookDispatcher.dispatch(any(), any())).thenReturn(HookOutput.PASSTHROUGH);
        lenient().when(subagentRunRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // CR-034: AgentTypeRegistry mock
        lenient().when(agentTypeRegistry.getConfig(any()))
                .thenReturn(new AgentTypeRegistry.AgentTypeConfig(
                        AgentType.GENERAL, "범용 에이전트", null, false));

        SubagentRunner runner = new SubagentRunner(orchestratorEngine, subagentRunRepository,
                worktreeManager, hookDispatcher, lifecycleManager, agentTypeRegistry, planService, connectionAdapterFactory,
                new com.platform.agent.ActiveCliWorkerRegistry(), null);
        AgentOrchestrator orchestrator = new AgentOrchestrator(runner);
        executor = new AgentCallStepExecutor(orchestrator, null);
    }

    @Test
    void supports_returnsAgentCall() {
        assertThat(executor.supports()).isEqualTo(WorkflowStep.StepType.AGENT_CALL);
    }

    @Test
    void singleAgent_success() {
        mockChat("에이전트 결과");

        WorkflowStep step = new WorkflowStep("s1", "agent step",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("description", "테스트 에이전트", "prompt", "작업 수행"),
                List.of(), null, null, null);
        StepContext context = new StepContext("run-1", "wf-1", "sess-1",
                Map.of(), Map.of());

        Map<String, Object> result = executor.execute(step, context);

        assertThat(result.get("output")).isEqualTo("에이전트 결과");
        assertThat(result.get("status")).isEqualTo("COMPLETED");
        assertThat(result.get("exit_code")).isEqualTo(0);
    }

    @Test
    void singleAgent_withVariableSubstitution() {
        mockChat("분석 완료");

        WorkflowStep step = new WorkflowStep("s2", "var step",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("description", "분석 에이전트", "prompt", "{{input.code}}를 분석해"),
                List.of(), null, null, null);
        StepContext context = new StepContext("run-1", "wf-1", "sess-1",
                Map.of("code", "console.log('hello')"), Map.of());

        Map<String, Object> result = executor.execute(step, context);

        assertThat(result.get("output")).isEqualTo("분석 완료");
    }

    @Test
    void multiAgent_parallel() {
        // 병렬 실행 시 순서 무관하게 모두 동일 응답 반환
        when(orchestratorEngine.chat(any()))
                .thenAnswer(inv -> makeChatResponse("결과", 100, 200));

        WorkflowStep step = new WorkflowStep("s3", "multi step",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("agents", List.of(
                                Map.of("description", "agent-1", "prompt", "작업A"),
                                Map.of("description", "agent-2", "prompt", "작업B")),
                        "execution", "parallel"),
                List.of(), null, null, null);
        StepContext context = new StepContext("run-1", "wf-1", "sess-1",
                Map.of(), Map.of());

        Map<String, Object> result = executor.execute(step, context);

        assertThat(result.get("agent_count")).isEqualTo(2);
        assertThat(result.get("success_count")).isEqualTo(2);
        assertThat(result.get("all_succeeded")).isEqualTo(true);
        assertThat(result.get("execution")).isEqualTo("parallel");
        assertThat((List<?>) result.get("agents")).hasSize(2);
    }

    @Test
    void multiAgent_sequential() {
        when(orchestratorEngine.chat(any()))
                .thenReturn(makeChatResponse("순차1", 10, 20))
                .thenReturn(makeChatResponse("순차2", 20, 30));

        WorkflowStep step = new WorkflowStep("s4", "seq step",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("agents", List.of(
                                Map.of("description", "seq-1", "prompt", "순차작업1"),
                                Map.of("description", "seq-2", "prompt", "순차작업2")),
                        "execution", "sequential"),
                List.of(), null, null, null);
        StepContext context = new StepContext("run-1", "wf-1", "sess-1",
                Map.of(), Map.of());

        Map<String, Object> result = executor.execute(step, context);

        assertThat(result.get("execution")).isEqualTo("sequential");
        assertThat(result.get("success_count")).isEqualTo(2);
    }

    @Test
    void singleAgent_missingPrompt_throws() {
        WorkflowStep step = new WorkflowStep("s5", "no prompt",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("description", "에이전트"),
                List.of(), null, null, null);
        StepContext context = new StepContext("run-1", "wf-1", "sess-1",
                Map.of(), Map.of());

        assertThatThrownBy(() -> executor.execute(step, context))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("prompt");
    }

    @Test
    void singleAgent_withIsolation() {
        WorktreeContext wCtx = new WorktreeContext("/tmp/wt", "subagent/x", "abc");
        when(worktreeManager.create(any())).thenReturn(wCtx);
        when(worktreeManager.hasChanges(wCtx)).thenReturn(true);
        mockChat("격리 결과");

        WorkflowStep step = new WorkflowStep("s6", "isolated",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("description", "격리 에이전트", "prompt", "격리 작업",
                        "isolation", "WORKTREE"),
                List.of(), null, null, null);
        StepContext context = new StepContext("run-1", "wf-1", "sess-1",
                Map.of(), Map.of());

        Map<String, Object> result = executor.execute(step, context);

        assertThat(result.get("worktree_path")).isEqualTo("/tmp/wt");
        assertThat(result.get("branch_name")).isEqualTo("subagent/x");
    }

    @Test
    void agentCall_propagatesParentRunWorkspaceToChatRequest() {
        // CR-107 후속: TOOL_CALL 이 쓴 run workspace 를 AGENT_CALL 서브에이전트가 보도록
        // StepContext.workspacePath → SubagentRequest.workspacePath → ChatRequest.workingDirectory 전파.
        mockChat("ok");

        WorkflowStep step = new WorkflowStep("s1", "agent step",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("description", "추출 에이전트", "prompt", "첨부 분석"),
                List.of(), null, null, null);
        StepContext context = new StepContext("workflow-run-abc", "wf-1", "workflow-run-abc",
                Map.of(), Map.of()).withWorkspacePath("/data/workspace/tenantX/run-abc");

        executor.execute(step, context);

        org.mockito.ArgumentCaptor<com.platform.orchestrator.ChatRequest> captor =
                org.mockito.ArgumentCaptor.forClass(com.platform.orchestrator.ChatRequest.class);
        verify(orchestratorEngine).chat(captor.capture());
        assertThat(captor.getValue().workingDirectory())
                .isEqualTo("/data/workspace/tenantX/run-abc"); // tenant/project 폴백 아님
    }

    @Test
    void agentCall_nullWorkspace_passesNullWorkingDirectory() {
        mockChat("ok");

        WorkflowStep step = new WorkflowStep("s1", "agent step",
                WorkflowStep.StepType.AGENT_CALL,
                Map.of("description", "추출 에이전트", "prompt", "분석"),
                List.of(), null, null, null);
        StepContext context = new StepContext("run-1", "wf-1", "sess-1", Map.of(), Map.of());
        // withWorkspacePath 미호출 → workspacePath=null

        executor.execute(step, context);

        org.mockito.ArgumentCaptor<com.platform.orchestrator.ChatRequest> captor =
                org.mockito.ArgumentCaptor.forClass(com.platform.orchestrator.ChatRequest.class);
        verify(orchestratorEngine).chat(captor.capture());
        assertThat(captor.getValue().workingDirectory()).isNull(); // 기존 폴백 동작 보존
    }

    // ── Helper ──

    private void mockChat(String text) {
        when(orchestratorEngine.chat(any())).thenReturn(makeChatResponse(text, 50, 100));
    }

    private ChatResponse makeChatResponse(String text, int inputTokens, int outputTokens) {
        return new ChatResponse("resp", "claude-sonnet", "child",
                List.of(new ContentBlock.Text(text)),
                List.of(), new TokenUsage(inputTokens, outputTokens), 0.005);
    }

    /** TC-USG-009 */
    @Test
    void 에이전트_결과에_캐시_토큰_합계를_싣는다() {
        when(orchestratorEngine.chat(any())).thenAnswer(inv -> new ChatResponse("r", "m", "s",
                List.of(new ContentBlock.Text("결과")), List.of(), new TokenUsage(2, 10, 100, 900), 0));
        WorkflowStep step = new WorkflowStep("s9", "multi", WorkflowStep.StepType.AGENT_CALL,
                Map.of("agents", List.of(Map.of("description", "a", "prompt", "A"),
                        Map.of("description", "b", "prompt", "B")), "execution", "parallel"),
                List.of(), null, null, null);

        Map<String, Object> result = executor.execute(step,
                new StepContext("run-1", "wf-1", "sess-1", Map.of(), Map.of()));

        assertThat(result).containsEntry("input_tokens", 4)
                .containsEntry("cache_creation_input_tokens", 200).containsEntry("cache_read_input_tokens", 1800);
        assertThat(((Map<?, ?>) ((List<?>) result.get("agents")).get(0)).get("cache_read_input_tokens")).isEqualTo(900);
    }
}
