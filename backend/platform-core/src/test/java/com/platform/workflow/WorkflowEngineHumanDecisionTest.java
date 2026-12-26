package com.platform.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.PendingApprovalEntity;
import com.platform.domain.WorkflowEntity;
import com.platform.domain.WorkflowRunEntity;
import com.platform.monitoring.PlatformMetrics;
import com.platform.repository.PendingApprovalRepository;
import com.platform.repository.WorkflowRepository;
import com.platform.repository.WorkflowRunRepository;
import com.platform.workflow.event.WorkflowEventPublisher;
import com.platform.workflow.model.WorkflowStep;
import com.platform.workflow.step.ConditionStepExecutor;
import com.platform.workflow.step.ExpressionEvaluator;
import com.platform.workflow.step.RouterStepExecutor;
import com.platform.workflow.step.StepExecutor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CR-265: 사람 판단값 저장, 분기, 순환 실행에서 다시 묻기. */
class WorkflowEngineHumanDecisionTest {

    private final List<String> executed = new CopyOnWriteArrayList<>();
    private WorkflowRepository workflowRepository;
    private WorkflowRunRepository runRepository;
    private PendingApprovalRepository approvalRepository;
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
        workflowRepository = mock(WorkflowRepository.class);
        runRepository = mock(WorkflowRunRepository.class);
        approvalRepository = mock(PendingApprovalRepository.class);
        when(runRepository.save(any())).thenAnswer(inv -> {
            WorkflowRunEntity r = inv.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            when(runRepository.findById(r.getId())).thenReturn(Optional.of(r));
            return r;
        });
        StepExecutor work = new StepExecutor() {
            @Override
            public WorkflowStep.StepType supports() {
                return WorkflowStep.StepType.TOOL_CALL;
            }

            @Override
            public Map<String, Object> execute(WorkflowStep step, StepContext context) {
                executed.add(step.id());
                return Map.of("output", context.resolve(String.valueOf(step.config().get("text"))));
            }
        };
        ExpressionEvaluator evaluator = new ExpressionEvaluator();
        engine = new WorkflowEngine(
                workflowRepository, runRepository, approvalRepository, new ObjectMapper(),
                List.of(work, new ConditionStepExecutor(evaluator), new RouterStepExecutor(evaluator)),
                mock(PlatformMetrics.class), mock(WorkflowEventPublisher.class), null, null, null,
                provider(mock(com.platform.agent.ActiveCliWorkerRegistry.class)),
                provider(mock(com.platform.llm.ConnectionAdapterFactory.class)),
                provider(new WorkflowCancellationRegistry()), null, null, provider(null));
    }

    private static Map<String, Object> step(String id, String type, Map<String, Object> config,
                                            List<String> dependsOn, String onSuccess) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("id", id);
        s.put("name", id);
        s.put("type", type);
        s.put("config", config);
        s.put("dependsOn", dependsOn);
        if (onSuccess != null) s.put("onSuccess", onSuccess);
        return s;
    }

    private static Map<String, Object> work(String id, List<String> dependsOn, String onSuccess) {
        return step(id, "TOOL_CALL",
                Map.of("text", "{{review.structured_data.decision}}/{{review.reason}}"), dependsOn, onSuccess);
    }

    private WorkflowRunEntity start(String graphMode, List<Map<String, Object>> steps) throws Exception {
        WorkflowEntity w = new WorkflowEntity();
        w.setId("wf");
        w.setGraphMode(graphMode);
        w.setSteps(steps);
        when(workflowRepository.findByIdAndIsActiveTrue("wf")).thenReturn(Optional.of(w));
        when(workflowRepository.findById("wf")).thenReturn(Optional.of(w));
        WorkflowRunEntity run = engine.execute("wf", Map.of(), null);
        await(run, "pending_approval");
        return run;
    }

    private static void await(WorkflowRunEntity run, String status) throws Exception {
        long until = System.currentTimeMillis() + 5000;
        while (!status.equals(run.getStatus()) && System.currentTimeMillis() < until) Thread.sleep(10);
        assertThat(run.getStatus()).as("error=%s", run.getError()).isEqualTo(status);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> result(WorkflowRunEntity run, String stepId) {
        return (Map<String, Object>) run.getStepResults().get(stepId);
    }

    private static List<Map<String, Object>> reviewThenWork() {
        return List.of(
                step("review", "HUMAN_INPUT", Map.of(), List.of(), null),
                work("after", List.of("review"), null));
    }

    @Test
    @DisplayName("TC-WF-042 판단값과 사유를 단계 결과에 남기고 뒤 단계가 참조한다")
    void storesValues() throws Exception {
        WorkflowRunEntity run = start("dag", reviewThenWork());
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("decision", "REISSUE");
        values.put("quantity", 3);
        values.put("memo", null);

        engine.resume(run.getId(), true, "외경 측정값 누락", "kim", values);

        await(run, "completed");
        assertThat(result(run, "review")).containsOnlyKeys("status", "approved_at", "reason", "structured_data")
                .containsEntry("status", "approved")
                .containsEntry("reason", "외경 측정값 누락")
                .containsEntry("structured_data", values);
        assertThat(result(run, "after")).containsEntry("output", "REISSUE/외경 측정값 누락");
    }

    @Test
    @DisplayName("TC-WF-043 판단값이 없거나 빈 객체면 단계 결과가 전과 같다")
    void withoutValuesKeepsResultShape() throws Exception {
        List<Map<String, Object>> sent = new ArrayList<>();
        sent.add(null);
        sent.add(Map.of());
        for (Map<String, Object> values : sent) {
            WorkflowRunEntity run = start("dag", reviewThenWork());
            engine.resume(run.getId(), true, "확인", null, values);
            await(run, "completed");
            assertThat(result(run, "review")).containsOnlyKeys("status", "approved_at");
        }
    }

    @Test
    @DisplayName("TC-WF-044 거절은 판단값을 보내도 실행을 끝낸다")
    void rejectionStillFails() throws Exception {
        WorkflowRunEntity run = start("dag", reviewThenWork());

        engine.resume(run.getId(), false, "불가", null, Map.of("decision", "REJECT"));

        assertThat(run.getStatus()).isEqualTo("failed");
        assertThat(run.getError()).containsEntry("reason", "Human approval rejected");
        assertThat(run.getStepResults()).doesNotContainKey("review");
        assertThat(executed).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"PASS,store", "REISSUE,reissue"})
    @DisplayName("TC-WF-045 dag 의 CONDITION 이 판단값에 따라 다른 단계를 실행한다")
    void dagConditionBranches(String decision, String expected) throws Exception {
        WorkflowRunEntity run = start("dag", List.of(
                step("review", "HUMAN_INPUT", Map.of(), List.of(), null),
                step("check", "CONDITION", Map.of("expression", "{{review.structured_data.decision}} equals 'PASS'",
                        "true_step", "store", "false_step", "reissue"), List.of("review"), null),
                work("store", List.of("check"), null),
                work("reissue", List.of("check"), null)));

        engine.resume(run.getId(), true, null, null, Map.of("decision", decision));

        await(run, "completed");
        assertThat(executed).containsExactly(expected);
    }

    private static List<Map<String, Object>> cyclicReview() {
        return List.of(
                work("draft", List.of(), "review"),
                step("review", "HUMAN_INPUT", Map.of(), List.of("draft"), "route"),
                step("route", "ROUTER", Map.of("routes", List.of(
                        Map.of("when", "{{review.structured_data.decision}} equals 'PASS'", "to", "store"),
                        Map.of("when", "{{review.structured_data.decision}} equals 'REISSUE'", "to", "draft"),
                        Map.of("default", true, "to", "discard"))), List.of("review"), null),
                work("store", List.of("route"), null),
                work("discard", List.of("route"), null));
    }

    @ParameterizedTest
    @CsvSource({"PASS,store", "REJECT,discard"})
    @DisplayName("TC-WF-046 cyclic 의 ROUTER 가 판단값에 따라 다른 단계를 실행한다")
    void cyclicRouterBranches(String decision, String expected) throws Exception {
        WorkflowRunEntity run = start("cyclic", cyclicReview());

        engine.resume(run.getId(), true, null, null, Map.of("decision", decision));

        await(run, "completed");
        assertThat(executed).containsExactly("draft", expected);
    }

    @Test
    @DisplayName("TC-WF-047 cyclic 에서 같은 사람 판단에 다시 도달하면 다시 묻는다")
    void cyclicAsksAgain() throws Exception {
        WorkflowRunEntity run = start("cyclic", cyclicReview());

        engine.resume(run.getId(), true, "다시 발행", null, Map.of("decision", "REISSUE"));
        await(run, "pending_approval");
        assertThat(executed).containsExactly("draft", "draft");

        engine.resume(run.getId(), true, null, null, Map.of("decision", "PASS"));
        await(run, "completed");

        assertThat(executed).containsExactly("draft", "draft", "store");
        assertThat(result(run, "review")).containsEntry("structured_data", Map.of("decision", "PASS"))
                .doesNotContainKey("reason");
        verify(approvalRepository, times(2)).save(any(PendingApprovalEntity.class));
    }

    @Test
    @DisplayName("TC-WF-048 cyclic 에서 승인 직후의 단계는 다시 묻지 않는다")
    void cyclicPassesJustApprovedStep() throws Exception {
        WorkflowRunEntity run = start("cyclic", List.of(
                step("review", "HUMAN_INPUT", Map.of(), List.of(), "after"),
                work("after", List.of("review"), null)));

        engine.resume(run.getId(), true, "확인");

        await(run, "completed");
        assertThat(executed).containsExactly("after");
        verify(approvalRepository, times(1)).save(any(PendingApprovalEntity.class));
    }
}
