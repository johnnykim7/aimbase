package com.platform.workflow.step;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.companydb.CompanyDbScopes;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.*;
import com.platform.llm.router.ModelRouter;
import com.platform.schema.SchemaValidator;
import com.platform.service.PromptTemplateService;
import com.platform.tenant.TenantContext;
import com.platform.tool.builtin.CompanyDbQueryTool;
import com.platform.workflow.StepContext;
import com.platform.workflow.model.WorkflowStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("LLM_CALL 단계의 회사 시스템 조회 범위와 통로 (CR-215 TC-CDB-012)")
class LlmCallStepExecutorCompanyDbTest {

    private static final String RUN = "run-215";

    private final CompanyDbScopes scopes = new CompanyDbScopes();
    private final List<LLMRequest> requests = new ArrayList<>();
    private final List<Set<String>> scopeDuringCall = new ArrayList<>();
    private LlmCallStepExecutor executor;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ConnectionAdapterFactory factory = mock(ConnectionAdapterFactory.class);
        LLMAdapter cli = recordingAdapter();
        LLMAdapter api = recordingAdapter();
        when(factory.getAdapter("cli")).thenReturn(cli);
        when(factory.getAdapter("api")).thenReturn(api);
        when(factory.isCliConnection("cli")).thenReturn(true);
        when(factory.isCliConnection("api")).thenReturn(false);
        when(factory.resolveModel(anyString(), anyString())).thenReturn("anthropic/claude-sonnet-4-5");
        ObjectProvider<CompanyDbScopes> scopesProvider = mock(ObjectProvider.class);
        when(scopesProvider.getIfAvailable()).thenReturn(scopes);
        executor = new LlmCallStepExecutor(mock(ModelRouter.class), factory, mock(PromptTemplateService.class),
                null, null, new SchemaValidator(new ObjectMapper()), null, null, null, null, null, scopesProvider);
        TenantContext.setTenantId("bp_office");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private LLMAdapter recordingAdapter() {
        LLMAdapter adapter = mock(LLMAdapter.class);
        when(adapter.chat(any(LLMRequest.class))).thenAnswer(inv -> {
            requests.add(inv.getArgument(0));
            scopeDuringCall.add(scopes.allowed("bp_office", RUN));
            return CompletableFuture.completedFuture(new LLMResponse("m", "anthropic/claude-sonnet-4-5",
                    List.of(new ContentBlock.Text("ok")), List.of(), new TokenUsage(1, 1),
                    LLMResponse.FinishReason.END, 1L, 0.0));
        });
        return adapter;
    }

    private void run(String connectionId, Object dbConnections, Map<String, Object> input) {
        Map<String, Object> config = new HashMap<>();
        config.put("connection_id", connectionId);
        config.put("prompt", "read");
        if (dbConnections != null) config.put("db_connections", dbConnections);
        WorkflowStep step = new WorkflowStep("s1", "s1", WorkflowStep.StepType.LLM_CALL, config, List.of(), null, null, null);
        executor.execute(step, new StepContext(RUN, "wf", "sess", input, Map.of()));
    }

    @Test
    void templateListOpensScopeAndChannelForTheStepOnly() {
        run("cli", "{{input.cs}}", Map.of("cs", List.of("a", "b", "a")));

        assertThat(requests.get(0).dataSessionId()).isEqualTo(RUN);
        assertThat(requests.get(0).channelTools()).containsExactly(CompanyDbQueryTool.NAME);
        assertThat(scopeDuringCall.get(0)).isEqualTo(Set.of("a", "b"));
        assertThat(scopes.allowed("bp_office", RUN)).isEmpty();
    }

    @Test
    void commaTextIsSplit() {
        run("cli", "{{input.cs}}", Map.of("cs", "a, b"));
        assertThat(scopeDuringCall.get(0)).isEqualTo(Set.of("a", "b"));
        assertThat(LlmCallStepExecutor.companyDbConnections(List.of("x", " ", "y"),
                new StepContext(RUN, "wf", "sess", Map.of(), Map.of()))).containsExactly("x", "y");
    }

    @Test
    void emptyListOrMissingFieldLeavesTheStepAsBefore() {
        run("cli", "{{input.cs}}", Map.of("cs", List.of()));
        run("cli", null, Map.of());
        assertThat(requests).allSatisfy(r -> assertThat(r.dataSessionId()).isNull());
        assertThat(scopeDuringCall).allSatisfy(s -> assertThat(s).isEmpty());
    }

    @Test
    void apiConnectionGetsNoChannel() {
        run("api", List.of("a"), Map.of());
        assertThat(requests.get(0).dataSessionId()).isNull();
        assertThat(requests.get(0).channelTools()).isNull();
    }
}
