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
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.ObservedToolEvent;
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
import com.platform.session.ResponseCacheKey;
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
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 세션 없는 비스트림 대화의 응답 캐시(CR-208, BIZ-307). 자료가 다르면 다른 열쇠로 찾고, 캐시 답에도 출처를 싣는다.
 */
class OrchestratorResponseCacheTest {

    private static final String CONN = "cli-runner-lexflow";
    private static final String QUESTION = "임대차 계약 해지 사유를 알려 주세요";
    private static final String PARAPHRASE = "임대차 계약을 해지할 수 있는 사유를 알려 주세요";
    private static final List<Map<String, Object>> CITATIONS =
            List.of(Map.of("document_id", "doc-1", "source_id", "src-a"));

    private final ConnectionAdapterFactory factory = mock(ConnectionAdapterFactory.class);
    private final LLMAdapter adapter = mock(LLMAdapter.class);
    private final HookDispatcher hooks = mock(HookDispatcher.class);
    private final ContextAssemblyEngine contextAssembly = mock(ContextAssemblyEngine.class);
    private final ResponseCacheService responseCache = mock(ResponseCacheService.class);
    private final CancellationRegistry cancellation = mock(CancellationRegistry.class);
    private final ContextWindowManager contextWindow = mock(ContextWindowManager.class);
    private final RAGService rag = mock(RAGService.class);
    private final ChatRunRecorder chatRuns = mock(ChatRunRecorder.class);
    private OrchestratorEngine engine;

    @BeforeEach
    void setUp() {
        when(hooks.dispatch(any(), any())).thenReturn(HookOutput.PASSTHROUGH);
        when(contextAssembly.assemble(anyString(), any(), any())).thenAnswer(inv -> {
            ChatRequest req = inv.getArgument(2);
            return new AssemblyResult(req.messages(),
                    new AssemblyTrace("r", "test", List.of(), List.of(), List.of(), 10, 1000, 0));
        });
        when(contextWindow.trim(any())).thenAnswer(inv -> new ArrayList<>((List<UnifiedMessage>) inv.getArgument(0)));
        when(factory.getAdapter(CONN)).thenReturn(adapter);
        when(factory.resolveModel(eq(CONN), any())).thenReturn("claude-cli/sonnet");
        when(factory.resolveModelConfig(CONN)).thenReturn(ModelConfig.defaults());
        when(factory.isCliConnection(CONN)).thenReturn(true);
        when(responseCache.get(any(), any())).thenReturn(Optional.empty());
        when(cancellation.register(anyString())).thenReturn(new AtomicBoolean(false));
        when(adapter.getProvider()).thenReturn("claude-cli");
        when(adapter.chat(any())).thenReturn(CompletableFuture.completedFuture(answer(null)));
        when(rag.buildContextWithCitations(anyString(), eq("src-a"), anyInt()))
                .thenReturn(Map.of("context", "참고 자료: 사무소 A 의 판례", "citations", CITATIONS));
        when(rag.buildContextWithCitations(anyString(), eq("src-b"), anyInt()))
                .thenReturn(Map.of("context", "참고 자료: 사무소 B 의 판례", "citations",
                        List.of(Map.of("document_id", "doc-9", "source_id", "src-b"))));

        TurnInstructions turnInstructions = mock(TurnInstructions.class);
        when(turnInstructions.attach(any(), any(), any())).thenAnswer(inv -> inv.getArgument(0));
        WidgetPreferenceService prefs = mock(WidgetPreferenceService.class);
        when(prefs.attach(any(), any())).thenAnswer(inv -> inv.getArgument(0));
        engine = new OrchestratorEngine(
                mock(ModelRouter.class), mock(FallbackChainExecutor.class), factory,
                mock(ConnectionGroupSelector.class), mock(SessionStore.class), contextWindow,
                mock(PolicyEngine.class), mock(ActionExecutor.class), mock(AuditLogger.class),
                mock(UsageLogRepository.class), mock(ToolCallHandler.class), mock(ToolRegistry.class),
                rag, mock(MCPSafetyClient.class), mock(PlatformMetrics.class),
                mock(TraceService.class), mock(SchemaRegistry.class), mock(SchemaValidator.class),
                new ObjectMapper(), responseCache, mock(MemoryService.class), mock(QuotaService.class),
                contextAssembly, mock(RuntimeRegistry.class), hooks, mock(MemoryAutoExtractService.class),
                cancellation, chatRuns, turnInstructions,
                new ChatFeatureSupport(mock(com.platform.attachment.AttachmentService.class),
                        mock(com.platform.service.PromptTemplateService.class)),
                mock(com.platform.session.ChatWorkspaceAssigner.class),
                new FileCreateToolGate(mock(com.platform.config.PlatformSettingsService.class)),
                prefs,
                new com.platform.orchestrator.approval.ChatTurnRegistry());
    }

    @Test
    void 출처가_있는_답은_출처와_자료_사용_여부를_함께_저장한다() {
        ChatResponse resp = engine.chat(request(null, "src-a"));

        ArgumentCaptor<ResponseCacheService.CachedAnswer> stored =
                ArgumentCaptor.forClass(ResponseCacheService.CachedAnswer.class);
        verify(responseCache).put(any(ResponseCacheKey.class), any(), eq(QUESTION), stored.capture(), any());
        assertThat(stored.getValue().text()).isEqualTo("답");
        assertThat(stored.getValue().citations()).isEqualTo(CITATIONS);
        assertThat(stored.getValue().ragUsed()).isTrue();
        assertThat(resp.citations()).isEqualTo(CITATIONS);
    }

    @Test
    void 캐시_답에도_출처와_자료_사용_여부가_실리고_실행_기록을_만들지_않는다() {
        when(responseCache.get(any(), any()))
                .thenReturn(Optional.of(new ResponseCacheService.CachedAnswer("캐시 답", CITATIONS, true)));

        ChatResponse resp = engine.chat(request(null, "src-a"));

        assertThat(resp.id()).isEqualTo("cache-hit");
        assertThat(((ContentBlock.Text) resp.content().get(0)).text()).isEqualTo("캐시 답");
        assertThat(resp.citations()).isEqualTo(CITATIONS);
        assertThat(resp.ragUsed()).isTrue();
        verify(adapter, never()).chat(any());
        verify(chatRuns, never()).start(any(), any(), any());
    }

    @Test
    void 자료가_다르면_다른_열쇠로_찾는다() {
        engine.chat(request(null, "src-a"));
        engine.chat(request(null, "src-b"));

        ArgumentCaptor<ResponseCacheKey> keys = ArgumentCaptor.forClass(ResponseCacheKey.class);
        verify(responseCache, times(2)).get(keys.capture(), eq(QUESTION));
        assertThat(keys.getAllValues().get(1).cacheKey()).isNotEqualTo(keys.getAllValues().get(0).cacheKey());
        assertThat(keys.getAllValues().get(1).scopeKey()).isNotEqualTo(keys.getAllValues().get(0).scopeKey());
    }

    /** TC-CACHE-012: 같은 조각을 받은 비슷한 질문은 유사도만 달라 범위 열쇠가 같고, 모델에는 유사도가 그대로 간다. */
    @Test
    void 같은_조각을_받은_비슷한_질문은_유사도가_달라도_범위_열쇠가_같다() {
        ragFor(QUESTION, "src-c", "참고 자료: 사무소 C 의 판례", "0.912");
        ragFor(PARAPHRASE, "src-c", "참고 자료: 사무소 C 의 판례", "0.887");

        engine.chat(request(null, "src-c", QUESTION));
        engine.chat(request(null, "src-c", PARAPHRASE));

        List<ResponseCacheKey> keys = lookedUpKeys(2);
        assertThat(keys.get(1).scopeKey()).isEqualTo(keys.get(0).scopeKey());
        assertThat(keys.get(1).cacheKey()).isNotEqualTo(keys.get(0).cacheKey());

        ArgumentCaptor<LLMRequest> sent = ArgumentCaptor.forClass(LLMRequest.class);
        verify(adapter, times(2)).chat(sent.capture());
        assertThat(texts(sent.getAllValues().get(0))).contains("유사도: 0.912");
        assertThat(texts(sent.getAllValues().get(1))).contains("유사도: 0.887");
    }

    /** TC-CACHE-012: 같은 자료라도 받은 조각 내용이 다르면 범위 열쇠가 다르다. */
    @Test
    void 받은_조각_내용이_다르면_범위_열쇠가_다르다() {
        ragFor(QUESTION, "src-c", "참고 자료: 사무소 C 의 판례", "0.912");
        ragFor(PARAPHRASE, "src-c", "참고 자료: 사무소 C 의 상담 안내", "0.912");

        engine.chat(request(null, "src-c", QUESTION));
        engine.chat(request(null, "src-c", PARAPHRASE));

        List<ResponseCacheKey> keys = lookedUpKeys(2);
        assertThat(keys.get(1).scopeKey()).isNotEqualTo(keys.get(0).scopeKey());
    }

    @Test
    void 도구를_실행한_답은_저장하지_않는다() {
        when(adapter.chat(any())).thenReturn(CompletableFuture.completedFuture(
                answer(List.of(new ObservedToolEvent("Read", Map.of("file_path", "a.txt"), "내용", 3L)))));

        engine.chat(request(null, "src-a"));

        verify(responseCache, never()).put(any(), any(), any(), any(), any());
    }

    @Test
    void 세션_대화는_캐시를_쓰지_않는다() {
        engine.chat(request("s-1", "src-a"));

        verify(responseCache, never()).get(any(), any());
        verify(responseCache, never()).put(any(), any(), any(), any(), any());
    }

    @Test
    void 응답_형식을_정한_요청은_캐시를_쓰지_않는다() {
        ChatRequest structured = new ChatRequest(null, null,
                List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, QUESTION)),
                false, false, null, "src-a", CONN, null, null,
                new ChatRequest.ResponseFormat("json_schema", null, Map.of("type", "object")), null, null);

        engine.chat(structured);

        verify(responseCache, never()).get(any(), any());
        verify(responseCache, never()).put(any(), any(), any(), any(), any());
    }

    private static ChatRequest request(String sessionId, String ragSourceId) {
        return request(sessionId, ragSourceId, QUESTION);
    }

    private static ChatRequest request(String sessionId, String ragSourceId, String question) {
        return new ChatRequest(null, sessionId,
                List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, question)),
                false, false, null, ragSourceId, CONN, null, null, null, null, null);
    }

    /** 자료 검색 결과. 모델용 문장의 출처 줄에는 유사도가 있고 열쇠용 문장에는 없다. */
    private void ragFor(String question, String sourceId, String chunk, String similarity) {
        when(rag.buildContextWithCitations(eq(question), eq(sourceId), anyInt())).thenReturn(Map.of(
                "context", chunk + "\n(출처: " + sourceId + ", 유사도: " + similarity + ")",
                RAGService.CACHE_CONTEXT, chunk + "\n(출처: " + sourceId + ")",
                "citations", List.of(Map.of("document_id", "doc-c", "source_id", sourceId))));
    }

    private List<ResponseCacheKey> lookedUpKeys(int times) {
        ArgumentCaptor<ResponseCacheKey> keys = ArgumentCaptor.forClass(ResponseCacheKey.class);
        verify(responseCache, times(times)).get(keys.capture(), any());
        return keys.getAllValues();
    }

    private static String texts(LLMRequest request) {
        StringBuilder sb = new StringBuilder();
        for (UnifiedMessage m : request.messages()) {
            for (ContentBlock b : m.content()) {
                if (b instanceof ContentBlock.Text t) sb.append(t.text()).append('\n');
            }
        }
        return sb.toString();
    }

    private static LLMResponse answer(List<ObservedToolEvent> toolEvents) {
        return new LLMResponse("r1", "claude-cli/sonnet", List.of(new ContentBlock.Text("답")), List.of(),
                new TokenUsage(10, 5), LLMResponse.FinishReason.END, 0, 0, toolEvents);
    }
}
