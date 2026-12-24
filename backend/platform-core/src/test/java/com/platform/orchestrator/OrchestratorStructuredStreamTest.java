package com.platform.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.action.ActionExecutor;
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
import com.platform.orchestrator.approval.ChatTurnRegistry;
import com.platform.orchestrator.stream.ReceiverGoneException;
import com.platform.orchestrator.stream.StreamEvent;
import com.platform.policy.AuditLogger;
import com.platform.policy.MCPSafetyClient;
import com.platform.policy.PolicyEngine;
import com.platform.rag.RAGService;
import com.platform.repository.UsageLogRepository;
import com.platform.runtime.RuntimeRegistry;
import com.platform.schema.SchemaRegistry;
import com.platform.schema.SchemaValidator;
import com.platform.service.PromptTemplateService;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CR-260 TC-CHT-252 ~ 258, 261: 정형 응답 스트림과 같은 대화의 새 질문.
 */
class OrchestratorStructuredStreamTest {

    private static final String CONN = "conn-1";
    private static final String SESSION = "s-1";
    private static final Map<String, Object> SCHEMA = Map.of("title", "reply", "type", "object",
            "properties", Map.of("speech", Map.of("type", "string"), "note", Map.of("type", "string")),
            "required", List.of("speech"));

    private final ConnectionAdapterFactory factory = mock(ConnectionAdapterFactory.class);
    private final LLMAdapter adapter = mock(LLMAdapter.class);
    private final HookDispatcher hooks = mock(HookDispatcher.class);
    private final ContextAssemblyEngine contextAssembly = mock(ContextAssemblyEngine.class);
    private final ResponseCacheService responseCache = mock(ResponseCacheService.class);
    private final CancellationRegistry cancellation = new CancellationRegistry(5_000);
    private final ContextWindowManager contextWindow = mock(ContextWindowManager.class);
    private final WidgetPreferenceService prefs = mock(WidgetPreferenceService.class);
    private final PromptTemplateService templates = mock(PromptTemplateService.class);
    private final ToolCallHandler toolCallHandler = mock(ToolCallHandler.class);
    private final ToolRegistry toolRegistry = mock(ToolRegistry.class);
    private final SessionStore sessions = mock(SessionStore.class);
    private final ChatTurnRegistry turns = new ChatTurnRegistry();
    private final List<StreamEvent> events = new CopyOnWriteArrayList<>();
    private OrchestratorEngine engine;

    @BeforeEach
    void setUp() {
        List<UnifiedMessage> msgs = List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "질문"));
        when(hooks.dispatch(any(), any())).thenReturn(HookOutput.PASSTHROUGH);
        when(prefs.attach(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        when(contextWindow.trim(any())).thenReturn(msgs);
        when(factory.getAdapter(CONN)).thenReturn(adapter);
        when(factory.resolveModel(eq(CONN), any())).thenReturn("m");
        when(factory.resolveModelConfig(CONN)).thenReturn(ModelConfig.defaults());
        when(adapter.getProvider()).thenReturn(ClaudeCliAdapter.PROVIDER);

        TurnInstructions turnInstructions = mock(TurnInstructions.class);
        when(turnInstructions.attach(any(), any(), any())).thenAnswer(inv -> inv.getArgument(0));
        engine = new OrchestratorEngine(
                mock(ModelRouter.class), mock(FallbackChainExecutor.class), factory,
                mock(ConnectionGroupSelector.class), sessions, contextWindow,
                mock(PolicyEngine.class), mock(ActionExecutor.class), mock(AuditLogger.class),
                mock(UsageLogRepository.class), toolCallHandler, toolRegistry,
                mock(RAGService.class), mock(MCPSafetyClient.class), mock(PlatformMetrics.class),
                mock(TraceService.class), mock(SchemaRegistry.class), new SchemaValidator(new ObjectMapper()),
                new ObjectMapper(), responseCache, mock(MemoryService.class), mock(QuotaService.class),
                contextAssembly, mock(RuntimeRegistry.class), hooks, mock(MemoryAutoExtractService.class),
                cancellation, mock(ChatRunRecorder.class), turnInstructions,
                new ChatFeatureSupport(mock(com.platform.attachment.AttachmentService.class), templates),
                mock(com.platform.session.ChatWorkspaceAssigner.class),
                new FileCreateToolGate(mock(com.platform.config.PlatformSettingsService.class)),
                prefs, turns);
    }

    private static ChatRequest request(String question, boolean structured, boolean tools) {
        return new ChatRequest(null, SESSION, List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, question)),
                true, tools, null, null, CONN, null, null,
                structured ? new ChatRequest.ResponseFormat("json_schema", null, SCHEMA) : null, null, null);
    }

    private static LLMStreamChunk text(String delta) {
        return LLMStreamChunk.text("r1", "m", delta);
    }

    private static LLMStreamChunk end() {
        return new LLMStreamChunk("r1", "m", null, true, new TokenUsage(10, 5));
    }

    @SuppressWarnings("unchecked")
    private void answers(LLMStreamChunk... chunks) {
        doAnswer(inv -> {
            Consumer<LLMStreamChunk> sink = inv.getArgument(1);
            for (LLMStreamChunk chunk : chunks) sink.accept(chunk);
            sink.accept(end());
            return null;
        }).when(adapter).chatStream(any(), any(Consumer.class));
    }

    private String deltas() {
        StringBuilder sb = new StringBuilder();
        for (StreamEvent ev : events) if (ev instanceof StreamEvent.TextDelta t) sb.append(t.delta());
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private List<String> savedAnswers() {
        ArgumentCaptor<List<UnifiedMessage>> saved = ArgumentCaptor.forClass(List.class);
        verify(sessions, atLeastOnce()).appendTurn(eq(SESSION), saved.capture(), any(), any(), any(), any());
        return saved.getAllValues().stream().map(m -> ((ContentBlock.Text) m.getLast().content().getFirst()).text()).toList();
    }

    @SuppressWarnings("unchecked")
    private LLMRequest sent() {
        ArgumentCaptor<LLMRequest> sent = ArgumentCaptor.forClass(LLMRequest.class);
        verify(adapter).chatStream(sent.capture(), any(Consumer.class));
        return sent.getValue();
    }

    private StreamEvent.StructuredError error() {
        StreamEvent beforeLast = events.get(events.size() - 2);
        assertThat(events.getLast()).isInstanceOf(StreamEvent.Done.class);
        assertThat(beforeLast).isInstanceOf(StreamEvent.StructuredError.class);
        return (StreamEvent.StructuredError) beforeLast;
    }

    @Test
    @DisplayName("TC-CHT-253 검증한 정형 블록이 done 앞에 한 번 오고 생각 글과 설명은 조각에 없다")
    void validAnswer() {
        answers(text("확인하겠습니다. "), LLMStreamChunk.thinking("r1", "m", "생각"),
                text("{\"speech\": \"네"), text("\", \"note\": null}\n끝"));

        engine.chatStream(request("질문", true, false), events::add);

        String json = "{\"speech\": \"네\", \"note\": null}";
        assertThat(deltas()).isEqualTo(json);
        assertThat(events.stream().filter(StreamEvent.StructuredResult.class::isInstance)).hasSize(1);
        assertThat(events.get(events.size() - 2))
                .isEqualTo(new StreamEvent.StructuredResult("reply", Map.of("speech", "네")));
        assertThat(events.getLast()).isInstanceOf(StreamEvent.Done.class);
        assertThat(savedAnswers()).containsExactly(json);
    }

    @Test
    @DisplayName("TC-CHT-252 객체가 없으면 structured_missing 이고 다시 부르지 않는다")
    void missingObject() {
        answers(text("답할 수 없습니다"));

        engine.chatStream(request("질문", true, false), events::add);

        assertThat(error().code()).isEqualTo("structured_missing");
        assertThat(deltas()).isEmpty();
        assertThat(savedAnswers()).containsExactly("답할 수 없습니다");
        verify(adapter, never()).chat(any());
    }

    @Test
    @DisplayName("TC-CHT-252 끝나지 않은 객체는 structured_incomplete")
    void incompleteObject() {
        answers(text("{\"speech\": \"네"));

        engine.chatStream(request("질문", true, false), events::add);

        assertThat(error().code()).isEqualTo("structured_incomplete");
        assertThat(savedAnswers()).containsExactly("{\"speech\": \"네");
    }

    @Test
    @DisplayName("TC-CHT-252 필수 칸이 없으면 structured_invalid 와 이유")
    void invalidObject() {
        answers(text("{\"note\": \"네\"}"));

        engine.chatStream(request("질문", true, false), events::add);

        assertThat(error().code()).isEqualTo("structured_invalid");
        assertThat(error().errors()).isNotEmpty();
        verify(adapter, never()).chat(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("TC-CHT-254 중지하면 정형 결과 없이 끝나고 보낸 글이 중지 표시와 함께 남는다")
    void stopped() {
        doAnswer(inv -> {
            Consumer<LLMStreamChunk> sink = inv.getArgument(1);
            sink.accept(text("설명 {\"speech\": \"네"));
            cancellation.cancel(SESSION);
            sink.accept(text("에\"}"));
            sink.accept(end());
            return null;
        }).when(adapter).chatStream(any(), any(Consumer.class));

        engine.chatStream(request("질문", true, false), events::add);

        assertThat(events).hasSize(2);
        assertThat(deltas()).isEqualTo("{\"speech\": \"네");
        assertThat(events.getLast()).isInstanceOf(StreamEvent.Done.class);
        assertThat(savedAnswers()).containsExactly("[중단됨] {\"speech\": \"네");
    }

    @Test
    @DisplayName("TC-CHT-255 형식이 없는 스트림의 글과 이벤트는 그대로다")
    void withoutFormat() {
        answers(text("설명 "), text("{\"speech\": 1}"), text(" 끝"));

        engine.chatStream(request("질문", false, false), events::add);

        assertThat(events).hasSize(4);
        assertThat(deltas()).isEqualTo("설명 {\"speech\": 1} 끝");
        assertThat(sent().responseSchema()).isNull();
    }

    @Test
    @DisplayName("TC-CHT-256 CLI 실행기로 바로 가는 요청에는 스키마를 싣고 메시지는 그대로 둔다")
    void schemaToRunner() {
        answers(text("{\"speech\": \"네\"}"));

        engine.chatStream(request("질문", true, false), events::add);

        assertThat(sent().responseSchema()).isEqualTo(SCHEMA);
        assertThat(((ContentBlock.Text) sent().messages().getLast().content().getFirst()).text()).isEqualTo("질문");
    }

    @Test
    @DisplayName("TC-CHT-256 그 밖의 연결은 마지막 질문에 지시를 붙이고 기록에는 남기지 않는다")
    @SuppressWarnings("unchecked")
    void directiveInMessage() {
        when(adapter.getProvider()).thenReturn("openai");
        answers(text("{\"speech\": \"네\"}"));

        engine.chatStream(request("질문", true, false), events::add);

        assertThat(sent().responseSchema()).isNull();
        assertThat(((ContentBlock.Text) sent().messages().getLast().content().getFirst()).text())
                .startsWith("질문\n\n---\n").contains("JSON Schema:");
        ArgumentCaptor<List<UnifiedMessage>> saved = ArgumentCaptor.forClass(List.class);
        verify(sessions).appendTurn(eq(SESSION), saved.capture(), any(), any(), any(), any());
        assertThat(((ContentBlock.Text) saved.getValue().getFirst().content().getFirst()).text()).isEqualTo("질문");
    }

    @Test
    @DisplayName("TC-CHT-256 도구 고리도 지시를 받고, 조각 없이 돌아온 답을 조각과 정형 블록으로 보낸다")
    @SuppressWarnings("unchecked")
    void toolLoop() {
        when(toolRegistry.hasTools()).thenReturn(true);
        when(toolCallHandler.executeLoopStream(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
                any())).thenReturn(new LLMResponse("r1", "m",
                List.of(new ContentBlock.Text("{\"speech\": \"네\"}")), List.of(), new TokenUsage(1, 1),
                LLMResponse.FinishReason.END, 0, 0));

        engine.chatStream(request("질문", true, true), events::add);

        ArgumentCaptor<List<UnifiedMessage>> messages = ArgumentCaptor.forClass(List.class);
        verify(toolCallHandler).executeLoopStream(any(), any(), messages.capture(), any(), any(), any(), any(), any(),
                any(), any(), any());
        assertThat(((ContentBlock.Text) messages.getValue().getLast().content().getFirst()).text())
                .contains("JSON Schema:");
        assertThat(deltas()).isEqualTo("{\"speech\": \"네\"}");
        assertThat(events.get(1)).isInstanceOf(StreamEvent.StructuredResult.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("TC-CHT-258 연달아 셋이면 둘째는 모델에 가지 않고 셋째는 첫 답이 저장된 뒤 진행한다")
    void onlyNewestQuestionIsAnswered() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        List<String> asked = new CopyOnWriteArrayList<>();
        AtomicInteger calls = new AtomicInteger();
        when(contextWindow.trim(any())).thenAnswer(inv -> inv.getArgument(0));
        doAnswer(inv -> {
            interrupted.countDown();
            return null;
        }).when(adapter).interrupt(SESSION);
        doAnswer(inv -> {
            LLMRequest sent = inv.getArgument(0);
            asked.add(((ContentBlock.Text) sent.messages().getLast().content().getFirst()).text());
            if (calls.incrementAndGet() == 1) {
                firstStarted.countDown();
                release.await(5, TimeUnit.SECONDS);
            }
            ((Consumer<LLMStreamChunk>) inv.getArgument(1)).accept(end());
            return null;
        }).when(adapter).chatStream(any(), any(Consumer.class));

        Thread first = Thread.ofVirtual().start(() -> engine.chatStream(request("첫째", false, false), ev -> { }));
        assertThat(firstStarted.await(5, TimeUnit.SECONDS)).isTrue();
        Thread second = Thread.ofVirtual().start(() -> engine.chatStream(request("둘째", false, false), ev -> { }));
        assertThat(interrupted.await(5, TimeUnit.SECONDS)).isTrue();
        Thread third = Thread.ofVirtual().start(() -> engine.chatStream(request("셋째", false, false), ev -> { }));
        Thread.sleep(200);
        assertThat(asked).containsExactly("첫째");
        release.countDown();
        for (Thread t : List.of(first, second, third)) t.join(5_000);

        assertThat(asked).containsExactly("첫째", "셋째");
        assertThat(savedAnswers()).hasSize(3).filteredOn(a -> a.startsWith("[중단됨]")).hasSize(2);
        assertThat(cancellation.isActive(SESSION)).isFalse();
    }

    @Test
    @DisplayName("TC-CHT-257 앞 답이 실패로 끝나도 다음 질문이 기다리지 않는다")
    @SuppressWarnings("unchecked")
    void failedAnswerIsReleased() {
        doThrow(new RuntimeException("runner down")).when(adapter).chatStream(any(), any(Consumer.class));
        assertThatThrownBy(() -> engine.chatStream(request("첫째", true, false), events::add))
                .hasMessageContaining("runner down");
        answers(text("{\"speech\": \"네\"}"));

        long began = System.nanoTime();
        engine.chatStream(request("둘째", true, false), events::add);

        assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began)).isLessThan(2_000);
        assertThat(deltas()).isEqualTo("{\"speech\": \"네\"}");
    }

    @Test
    @SuppressWarnings("unchecked")
    @DisplayName("TC-CHT-261 받는 쪽이 끊으면 실행기에 멈춤을 보내고 더 보내지 않는다")
    void receiverGone() throws Exception {
        CountDownLatch interrupted = new CountDownLatch(1);
        doAnswer(inv -> {
            interrupted.countDown();
            return null;
        }).when(adapter).interrupt(SESSION);
        answers(text("{\"speech\": \"네"), text("에\"}"));
        AtomicInteger tries = new AtomicInteger();

        engine.chatStream(request("질문", true, false), ev -> {
            tries.incrementAndGet();
            throw new ReceiverGoneException(new IOException("closed"));
        });

        assertThat(tries.get()).isEqualTo(1);
        assertThat(interrupted.await(2, TimeUnit.SECONDS)).isTrue();
        assertThat(savedAnswers()).containsExactly("[중단됨] {\"speech\": \"네");
    }
}
