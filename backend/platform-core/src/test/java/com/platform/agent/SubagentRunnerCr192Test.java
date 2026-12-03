package com.platform.agent;

import com.platform.hook.HookDispatcher;
import com.platform.hook.HookOutput;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.TokenUsage;
import com.platform.orchestrator.ChatRequest;
import com.platform.orchestrator.ChatResponse;
import com.platform.orchestrator.OrchestratorEngine;
import com.platform.repository.SubagentRunRepository;
import com.platform.tool.ToolFilterContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * CR-192 TC-TURN-002: 서브에이전트 요청의 턴 시한이 대화 엔진으로 가는 요청에 실린다(BIZ-310).
 */
@ExtendWith(MockitoExtension.class)
class SubagentRunnerCr192Test {
    @Mock private OrchestratorEngine orchestratorEngine;
    @Mock private SubagentRunRepository subagentRunRepository;
    @Mock private WorktreeManager worktreeManager;
    @Mock private HookDispatcher hookDispatcher;
    @Mock private SubagentLifecycleManager lifecycleManager;
    @Mock private AgentTypeRegistry agentTypeRegistry;
    @Mock private PlanService planService;
    @Mock private ConnectionAdapterFactory connectionAdapterFactory;

    private SubagentRunner runner;

    @BeforeEach
    void setUp() {
        runner = new SubagentRunner(orchestratorEngine, subagentRunRepository,
                worktreeManager, hookDispatcher, lifecycleManager, agentTypeRegistry, planService, connectionAdapterFactory,
                new com.platform.agent.ActiveCliWorkerRegistry(), null);
        lenient().when(hookDispatcher.dispatch(any(), any())).thenReturn(HookOutput.PASSTHROUGH);
        lenient().when(subagentRunRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private ChatResponse simpleResponse() {
        return new ChatResponse(
                "resp-x", "claude", "child",
                List.of(new ContentBlock.Text("ok")),
                List.of(), new TokenUsage(10, 20), 0.0);
    }

    private ChatRequest runAndCapture(Long turnTimeoutMs) {
        when(agentTypeRegistry.getConfig(AgentType.GENERAL))
                .thenReturn(new AgentTypeRegistry.AgentTypeConfig(AgentType.GENERAL, "general prompt", null, false));
        when(orchestratorEngine.chat(any())).thenReturn(simpleResponse());
        runner.run(new SubagentRequest(
                "wf-agent", "do work", null, null,
                SubagentRequest.IsolationMode.NONE, false, 30_000,
                Map.of(), "parent", AgentType.GENERAL, null, null, null, null, true, null, turnTimeoutMs));
        ArgumentCaptor<ChatRequest> captor = ArgumentCaptor.forClass(ChatRequest.class);
        verify(orchestratorEngine).chat(captor.capture());
        return captor.getValue();
    }

    @Test
    void turn_timeout_reaches_chat_request() {
        assertThat(runAndCapture(1_800_000L).turnTimeout()).isEqualTo(java.time.Duration.ofMinutes(30));
    }

    @Test
    void no_turn_timeout_leaves_chat_request_empty() {
        assertThat(runAndCapture(null).turnTimeout()).isNull();
    }
}
