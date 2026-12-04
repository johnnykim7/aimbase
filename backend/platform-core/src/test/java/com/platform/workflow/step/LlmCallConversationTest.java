package com.platform.workflow.step;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agent.ActiveCliWorkerRegistry;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.*;
import com.platform.llm.router.ModelRouter;
import com.platform.schema.SchemaValidator;
import com.platform.service.PromptTemplateService;
import com.platform.workflow.StepContext;
import com.platform.workflow.model.WorkflowStep;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * CR-214 LLM_CALL 의 대화 단위(BIZ-314). T3-5 TC-LLMCONV-001 ~ 005.
 */
class LlmCallConversationTest {

    private static final String CONN = "cli-conn";
    private static final String MODEL = "claude-test";

    private LLMAdapter adapter;
    private ActiveCliWorkerRegistry registry;
    private LlmCallStepExecutor executor;
    private final List<LLMRequest> sent = new ArrayList<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        adapter = mock(LLMAdapter.class);
        ConnectionAdapterFactory factory = mock(ConnectionAdapterFactory.class);
        when(factory.getAdapter(CONN)).thenReturn(adapter);
        when(factory.resolveModel(eq(CONN), any())).thenReturn(MODEL);
        registry = new ActiveCliWorkerRegistry();
        ObjectProvider<ActiveCliWorkerRegistry> registryProvider = mock(ObjectProvider.class);
        when(registryProvider.getIfAvailable()).thenReturn(registry);
        executor = new LlmCallStepExecutor(mock(ModelRouter.class), factory, mock(PromptTemplateService.class),
                null, null, new SchemaValidator(new ObjectMapper()), null, null, null, registryProvider);
    }

    private static StepContext context() {
        return new StepContext("run-1", "wf-1", "sess-1", Map.of("title", "제목"), Map.of());
    }

    private static WorkflowStep step(String id, Map<String, Object> extra) {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("connection_id", CONN);
        config.put("system", "지시문 " + id);
        config.put("prompt", "질문 {{input.title}}");
        config.putAll(extra);
        return new WorkflowStep(id, id, WorkflowStep.StepType.LLM_CALL, config, List.of(), null, null, null);
    }

    private static LLMResponse text(String t) {
        return new LLMResponse("m", MODEL, List.of(new ContentBlock.Text(t)), List.of(),
                new TokenUsage(10, 10), LLMResponse.FinishReason.END, 1L, 0.0);
    }

    private static LLMResponse structured(Map<String, Object> data) {
        return new LLMResponse("m", MODEL, List.of(new ContentBlock.Structured("structured_output", data)), List.of(),
                new TokenUsage(10, 10), LLMResponse.FinishReason.END, 1L, 0.0);
    }

    private void answer(LLMResponse... responses) {
        var stub = when(adapter.chat(any(LLMRequest.class)));
        for (LLMResponse r : responses) {
            stub = stub.thenAnswer(inv -> {
                sent.add(inv.getArgument(0));
                return CompletableFuture.completedFuture(r);
            });
        }
    }

    private static String systemOf(LLMRequest request) {
        return request.messages().stream()
                .filter(m -> m.role() == UnifiedMessage.Role.SYSTEM)
                .map(m -> m.content().stream()
                        .filter(b -> b instanceof ContentBlock.Text)
                        .map(b -> ((ContentBlock.Text) b).text())
                        .reduce("", String::concat))
                .reduce("", String::concat);
    }

    @Test
    @DisplayName("TC-LLMCONV-001 한 실행의 LLM_CALL 두 번은 서로 다른 대화이고 실행 번호로 시작한다")
    void eachCallHasOwnConversation() {
        answer(text("첫 답"), text("둘째 답"));

        executor.execute(step("first", Map.of()), context());
        executor.execute(step("second", Map.of()), context());

        assertThat(sent).hasSize(2);
        assertThat(sent.get(0).sessionId()).startsWith("run-1-llm-first-");
        assertThat(sent.get(1).sessionId()).startsWith("run-1-llm-second-");
        assertThat(sent.get(0).sessionId()).isNotEqualTo(sent.get(1).sessionId());
        assertThat(systemOf(sent.get(1))).isEqualTo("지시문 second");
    }

    @Test
    @DisplayName("TC-LLMCONV-002 구조화 출력 교정 재요청은 처음 요청과 같은 대화다")
    void correctionContinuesSameConversation() {
        answer(text("JSON 아님"), structured(Map.of("category", "가")));
        Map<String, Object> schema = Map.of("type", "object", "required", List.of("category"),
                "properties", Map.of("category", Map.of("type", "string")));

        executor.execute(step("classify", Map.of("response_schema", schema)), context());

        assertThat(sent).hasSize(2);
        assertThat(sent.get(1).sessionId()).isEqualTo(sent.get(0).sessionId());
        verify(adapter, times(1)).cleanupSession(sent.get(0).sessionId());
    }

    @Test
    @DisplayName("TC-LLMCONV-003 요청이 성공해도 실패해도 그 대화를 한 번 닫는다")
    void closesConversationOnSuccessAndFailure() {
        answer(text("답"));
        executor.execute(step("ok", Map.of()), context());
        verify(adapter, times(1)).cleanupSession(sent.get(0).sessionId());

        List<String> failedIds = new ArrayList<>();
        when(adapter.chat(any(LLMRequest.class))).thenAnswer(inv -> {
            failedIds.add(((LLMRequest) inv.getArgument(0)).sessionId());
            return CompletableFuture.failedFuture(new RuntimeException("실행기 오류"));
        });
        assertThatThrownBy(() -> executor.execute(step("fail", Map.of()), context()))
                .hasMessageContaining("실행기 오류");
        assertThat(failedIds).hasSize(1);
        verify(adapter, times(1)).cleanupSession(failedIds.get(0));
    }

    @Test
    @DisplayName("TC-LLMCONV-004 도는 동안 실행 중 작업자 목록에 있고 끝나면 없다")
    void registersWhileRunning() {
        List<List<ActiveCliWorkerRegistry.WorkerRef>> seen = new ArrayList<>();
        when(adapter.chat(any(LLMRequest.class))).thenAnswer(inv -> {
            sent.add(inv.getArgument(0));
            seen.add(registry.workersOf("run-1"));
            return CompletableFuture.completedFuture(text("답"));
        });

        executor.execute(step("reg", Map.of()), context());

        assertThat(seen.get(0)).containsExactly(new ActiveCliWorkerRegistry.WorkerRef(sent.get(0).sessionId(), CONN));
        assertThat(registry.workersOf("run-1")).isEmpty();
    }

    @Test
    @DisplayName("TC-LLMCONV-005 검사 반복의 작성과 검사는 다른 대화이고 검사 요청에는 검사 지시문만 있다")
    void evaluatorRunsInSeparateConversation() {
        answer(text("초안"), structured(Map.of("passed", true, "feedback", "")));
        CodeCheckRunner codeCheck = mock(CodeCheckRunner.class);
        EvaluatorLoopStepExecutor loop = new EvaluatorLoopStepExecutor(executor, mock(PromptTemplateService.class), codeCheck);

        Map<String, Object> generator = new LinkedHashMap<>();
        generator.put("connection_id", CONN);
        generator.put("system", "작성규칙표식");
        generator.put("prompt", "초안을 써라 {{input.title}}");
        Map<String, Object> evaluator = new LinkedHashMap<>();
        evaluator.put("connection_id", CONN);
        evaluator.put("system", "검사기준표식");
        evaluator.put("prompt", "검사하라 {{loop.generator_output}}");
        evaluator.put("response_format", Map.of("type", "json_schema", "schema", Map.of("type", "object")));
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("max_iterations", 1);
        config.put("generator", generator);
        config.put("evaluator", evaluator);
        config.put("pass_criteria", Map.of("type", "JSONPATH_MATCH", "jsonpath", "$.passed", "expected", true));
        WorkflowStep loopStep = new WorkflowStep("final", "final", WorkflowStep.StepType.EVALUATOR_LOOP,
                config, List.of(), null, null, null);

        loop.execute(loopStep, context());

        assertThat(sent).hasSize(2);
        LLMRequest gen = sent.get(0);
        LLMRequest eval = sent.get(1);
        assertThat(gen.sessionId()).startsWith("run-1-llm-final.gen.0-");
        assertThat(eval.sessionId()).startsWith("run-1-llm-final.eval.0-");
        assertThat(systemOf(eval)).isEqualTo("검사기준표식");
        assertThat(eval.messages().toString()).doesNotContain("작성규칙표식");
        verify(adapter).cleanupSession(gen.sessionId());
        verify(adapter).cleanupSession(eval.sessionId());
    }
}
