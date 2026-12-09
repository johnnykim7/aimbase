package com.platform.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.action.ActionExecutor;
import com.platform.context.AssemblyResult;
import com.platform.context.AssemblyTrace;
import com.platform.context.ContextAssemblyEngine;
import com.platform.hook.HookDispatcher;
import com.platform.hook.HookOutput;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.ConnectionGroupSelector;
import com.platform.llm.adapter.ClaudeCliAdapter;
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.LLMStreamChunk;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.TokenUsage;
import com.platform.llm.model.UnifiedMessage;
import com.platform.llm.router.FallbackChainExecutor;
import com.platform.llm.router.ModelRouter;
import com.platform.monitoring.PlatformMetrics;
import com.platform.monitoring.TraceService;
import com.platform.policy.AuditLogger;
import com.platform.policy.MCPSafetyClient;
import com.platform.policy.PolicyEngine;
import com.platform.rag.RAGService;
import com.platform.repository.UsageLogRepository;
import com.platform.runtime.RuntimeRegistry;
import com.platform.schema.SchemaRegistry;
import com.platform.schema.SchemaValidator;
import com.platform.session.CancellationRegistry;
import com.platform.session.ContextWindowManager;
import com.platform.session.MemoryAutoExtractService;
import com.platform.session.MemoryService;
import com.platform.session.ResponseCacheService;
import com.platform.session.SessionStore;
import com.platform.session.WidgetPreferenceService;
import com.platform.tenant.quota.QuotaService;
import com.platform.tool.ToolCallHandler;
import com.platform.tool.ToolRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;
import com.platform.orchestrator.approval.ChatTurnRegistry;
import com.platform.orchestrator.screen.ScreenTools;
import com.platform.service.PromptTemplateService;
import com.platform.tool.ToolFilterContext;
import org.junit.jupiter.api.DisplayName;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import static org.mockito.ArgumentMatchers.anyBoolean;

/**
 * CR-230 TC-CHT-190: 화면 조작을 켠 위젯 스트림 대화에만 화면 조작 도구 다섯과 안내 틀이 붙는다(BIZ-330).
 */
class OrchestratorScreenActionsTest {

    private static final String CONN = "conn-1";
    private static final String SESSION = "widget-s-1";

    private final ConnectionAdapterFactory factory = mock(ConnectionAdapterFactory.class);
    private final LLMAdapter adapter = mock(LLMAdapter.class);
    private final HookDispatcher hooks = mock(HookDispatcher.class);
    private final ContextAssemblyEngine contextAssembly = mock(ContextAssemblyEngine.class);
    private final ResponseCacheService responseCache = mock(ResponseCacheService.class);
    private final CancellationRegistry cancellation = mock(CancellationRegistry.class);
    private final ContextWindowManager contextWindow = mock(ContextWindowManager.class);
    private final WidgetPreferenceService prefs = mock(WidgetPreferenceService.class);
    private final PromptTemplateService templates = mock(PromptTemplateService.class);
    private final ToolCallHandler toolCallHandler = mock(ToolCallHandler.class);
    private final ToolRegistry toolRegistry = mock(ToolRegistry.class);
    private final ChatTurnRegistry turns = new ChatTurnRegistry();
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicReference<Boolean> turnScreenActions = new AtomicReference<>();
    private OrchestratorEngine engine;

    private static final LLMResponse ANSWER = new LLMResponse(
            "r1", "m", List.of(new ContentBlock.Text("답")), List.of(),
            new TokenUsage(10, 5), LLMResponse.FinishReason.END, 0, 0);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        List<UnifiedMessage> msgs = List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, "SYS"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "주문번호 필드에 ORD-1 을 넣고 조회해 주세요"));
        when(hooks.dispatch(any(), any())).thenReturn(HookOutput.PASSTHROUGH);
        when(prefs.attach(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        when(contextAssembly.assemble(anyString(), any(), any())).thenReturn(new AssemblyResult(msgs,
                new AssemblyTrace("r", "test", List.of(), List.of(), List.of(), 10, 1000, 0)));
        when(contextWindow.trim(any())).thenReturn(msgs);
        when(factory.getAdapter(CONN)).thenReturn(adapter);
        when(factory.resolveModel(eq(CONN), any())).thenReturn("m");
        when(factory.resolveModelConfig(CONN)).thenReturn(ModelConfig.defaults());
        when(responseCache.get(any(), any())).thenReturn(Optional.empty());
        when(cancellation.register(anyString())).thenReturn(cancelled);
        when(templates.getTemplate("widget.screen-actions")).thenReturn("SCREEN");
        when(toolRegistry.hasTools()).thenReturn(true);
        when(adapter.chat(any())).thenReturn(CompletableFuture.completedFuture(ANSWER));
        doAnswer(inv -> {
            ChatTurnRegistry.ChatTurn turn = turns.get(SESSION);
            turnScreenActions.set(turn != null && turn.screenActions());
            Consumer<LLMStreamChunk> sink = inv.getArgument(1);
            sink.accept(new LLMStreamChunk("r1", "m", null, true, new TokenUsage(10, 5)));
            return null;
        }).when(adapter).chatStream(any(), any(Consumer.class));
        when(toolCallHandler.executeLoopStream(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any())).thenAnswer(inv -> {
            ChatTurnRegistry.ChatTurn turn = turns.get(SESSION);
            turnScreenActions.set(turn != null && turn.screenActions());
            return ANSWER;
        });

        TurnInstructions turnInstructions = mock(TurnInstructions.class);
        when(turnInstructions.attach(any(), any(), any())).thenAnswer(inv -> inv.getArgument(0));
        engine = new OrchestratorEngine(
                mock(ModelRouter.class), mock(FallbackChainExecutor.class), factory,
                mock(ConnectionGroupSelector.class), mock(SessionStore.class), contextWindow,
                mock(PolicyEngine.class), mock(ActionExecutor.class), mock(AuditLogger.class),
                mock(UsageLogRepository.class), toolCallHandler, toolRegistry,
                mock(RAGService.class), mock(MCPSafetyClient.class), mock(PlatformMetrics.class),
                mock(TraceService.class), mock(SchemaRegistry.class), mock(SchemaValidator.class),
                new ObjectMapper(), responseCache, mock(MemoryService.class), mock(QuotaService.class),
                contextAssembly, mock(RuntimeRegistry.class), hooks, mock(MemoryAutoExtractService.class),
                cancellation, mock(ChatRunRecorder.class), turnInstructions,
                new ChatFeatureSupport(mock(com.platform.attachment.AttachmentService.class), templates),
                mock(com.platform.session.ChatWorkspaceAssigner.class),
                new FileCreateToolGate(mock(com.platform.config.PlatformSettingsService.class)),
                prefs, turns);
    }

    private static ChatRequest request(boolean stream, boolean actionsEnabled, boolean screenActions) {
        return new ChatRequest(null, SESSION,
                List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "주문번호 필드에 ORD-1 을 넣고 조회해 주세요")),
                stream, actionsEnabled, null, null, CONN, null, null, null, null, null)
                .withWidgetTurn(new ChatRequest.WidgetTurn("tester-a", null,
                        Map.of("text", "주문번호 필드에 ORD-1 을 넣고 조회해 주세요", "attachments", List.of()), true,
                        null, screenActions))
                .withChatFeatures(true, List.of());
    }

    @SuppressWarnings("unchecked")
    private LLMRequest streamedRequest() {
        ArgumentCaptor<LLMRequest> sent = ArgumentCaptor.forClass(LLMRequest.class);
        verify(adapter).chatStream(sent.capture(), any(Consumer.class));
        return sent.getValue();
    }

    private ToolFilterContext loopFilter() {
        ArgumentCaptor<ToolFilterContext> filter = ArgumentCaptor.forClass(ToolFilterContext.class);
        verify(toolCallHandler).executeLoopStream(any(), any(), any(), any(), any(), any(), filter.capture(), any(),
                any(), any(), any());
        return filter.getValue();
    }

    private static List<String> channel(LLMRequest sent) {
        return sent.channelTools() == null ? List.of() : sent.channelTools();
    }

    private static List<String> texts(List<UnifiedMessage> messages, UnifiedMessage.Role role) {
        return messages.stream().filter(m -> m.role() == role)
                .map(m -> ((ContentBlock.Text) m.content().get(0)).text()).toList();
    }

    @Test
    @DisplayName("IT-42-002 2 TC-CHT-190 화면 조작을 켠 CLI 스트림 대화는 통로 도구에 화면 조작 도구 다섯을 싣고 안내 틀을 붙인다")
    void cliStream_screenOn_channelHasFiveTools() {
        when(adapter.getProvider()).thenReturn(ClaudeCliAdapter.PROVIDER);

        engine.chatStream(request(true, false, true), ev -> { });

        LLMRequest sent = streamedRequest();
        assertThat(sent.channelTools()).containsAll(ScreenTools.NAMES);
        assertThat(sent.dataSessionId()).isEqualTo(SESSION);
        assertThat(texts(sent.messages(), UnifiedMessage.Role.SYSTEM)).last().isEqualTo("\n\nSCREEN");
        assertThat(turnScreenActions.get()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-190 화면 조작을 켠 API 스트림 대화는 도구를 끈 대화에서도 다섯 도구를 붙여 도구 고리를 돈다")
    void apiStream_screenOn_actionsOff_attachesFiveTools() {
        when(adapter.getProvider()).thenReturn("anthropic");

        engine.chatStream(request(true, false, true), ev -> { });

        ToolFilterContext filter = loopFilter();
        for (String name : ScreenTools.NAMES) assertThat(filter.attaches(name)).as(name).isTrue();
        assertThat(filter.allowedTools()).containsExactlyInAnyOrderElementsOf(ScreenTools.NAMES);
        assertThat(turnScreenActions.get()).isTrue();
        verify(adapter, never()).chatStream(any(), any(Consumer.class));
    }

    @Test
    @DisplayName("IT-42-013 3 TC-CHT-190 화면 조작을 끈 대화는 API 도구 목록과 CLI 통로 도구에 화면 조작 도구가 없다")
    void screenOff_noScreenTools() {
        when(adapter.getProvider()).thenReturn("anthropic");
        engine.chatStream(request(true, true, false), ev -> { });
        ToolFilterContext filter = loopFilter();
        for (String name : ScreenTools.NAMES) assertThat(filter == null || !filter.attaches(name)).as(name).isTrue();
        assertThat(turnScreenActions.get()).isFalse();

        when(adapter.getProvider()).thenReturn(ClaudeCliAdapter.PROVIDER);
        engine.chatStream(request(true, false, false), ev -> { });
        LLMRequest sent = streamedRequest();
        assertThat(channel(sent)).noneMatch(n -> n.startsWith("screen_"));
        assertThat(texts(sent.messages(), UnifiedMessage.Role.SYSTEM)).doesNotContain("\n\nSCREEN");
    }

    @Test
    @DisplayName("TC-CHT-190 스트림이 아닌 요청은 화면 조작을 켜도 붙이지 않는다")
    void nonStream_screenOn_notAttached() {
        when(adapter.getProvider()).thenReturn(ClaudeCliAdapter.PROVIDER);

        engine.chat(request(false, false, true));

        ArgumentCaptor<LLMRequest> sent = ArgumentCaptor.forClass(LLMRequest.class);
        verify(adapter).chat(sent.capture());
        assertThat(channel(sent.getValue())).noneMatch(n -> n.startsWith("screen_"));
    }
}
