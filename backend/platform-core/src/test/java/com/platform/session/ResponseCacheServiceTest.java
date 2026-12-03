package com.platform.session;

import com.platform.config.PlatformSettingsService;
import com.platform.domain.ResponseCacheEntity;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.rag.EmbeddingService;
import com.platform.repository.ResponseCacheRepository;
import com.platform.tenant.TenantContext;
import com.platform.tenant.TenantDataSourceManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 응답 캐시 저장과 조회(CR-208, BIZ-307). 출처를 답과 함께 두고 돌려주며, 비슷한 질문 찾기는 같은 범위 안에서만 한다.
 */
class ResponseCacheServiceTest {

    private static final String QUESTION = "주문 상태 알려줘";
    private static final List<Map<String, Object>> CITATIONS =
            List.of(Map.of("document_id", "doc-1", "source_id", "src-a"));

    private ResponseCacheRepository repository;
    private EmbeddingService embeddingService;
    private PlatformSettingsService settings;
    private TransactionTemplate transactions;
    private ResponseCacheService service;

    @BeforeEach
    void setUp() {
        repository = mock(ResponseCacheRepository.class);
        embeddingService = mock(EmbeddingService.class);
        settings = mock(PlatformSettingsService.class);
        transactions = mock(TransactionTemplate.class);
        service = new ResponseCacheService(repository, embeddingService,
                mock(TenantDataSourceManager.class), transactions, settings);
        doAnswer(inv -> {
            inv.<Consumer<TransactionStatus>>getArgument(0).accept(null);
            return null;
        }).when(transactions).executeWithoutResult(any());

        when(settings.getInt(eq(ResponseCacheService.TTL_MINUTES_KEY), anyInt())).thenReturn(60);
        when(settings.getDouble(eq(ResponseCacheService.SEMANTIC_THRESHOLD_KEY), anyDouble())).thenReturn(0.95);
        when(repository.findByCacheKeyAndExpiresAtAfter(anyString(), any())).thenReturn(Optional.empty());
        when(repository.findByCacheKey(anyString())).thenReturn(Optional.empty());
        when(repository.findSemanticallySimilar(any(), anyDouble(), any())).thenReturn(Optional.empty());
        when(repository.save(any(ResponseCacheEntity.class))).thenAnswer(inv -> {
            ResponseCacheEntity e = inv.getArgument(0);
            if (e.getId() == null) e.setId(UUID.randomUUID());
            return e;
        });
    }

    @Test
    void 저장할_때_범위_열쇠와_출처와_자료_사용_여부를_함께_둔다() {
        ResponseCacheKey key = textKey("src-a");

        service.put(key, "model", QUESTION, new ResponseCacheService.CachedAnswer("답", CITATIONS, true), 10);

        ArgumentCaptor<ResponseCacheEntity> saved = ArgumentCaptor.forClass(ResponseCacheEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getCacheKey()).isEqualTo(key.cacheKey());
        assertThat(saved.getValue().getScopeKey()).isEqualTo(key.scopeKey());
        assertThat(saved.getValue().getCitations()).isEqualTo(CITATIONS);
        assertThat(saved.getValue().isRagUsed()).isTrue();
    }

    @Test
    void 보관_시간은_설정_값을_따른다() {
        when(settings.getInt(eq(ResponseCacheService.TTL_MINUTES_KEY), anyInt())).thenReturn(15);

        service.put(textKey("src-a"), "model", QUESTION,
                new ResponseCacheService.CachedAnswer("답", null, false), 10);

        ArgumentCaptor<ResponseCacheEntity> saved = ArgumentCaptor.forClass(ResponseCacheEntity.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getExpiresAt())
                .isCloseTo(OffsetDateTime.now().plusMinutes(15), within(5, java.time.temporal.ChronoUnit.SECONDS));
    }

    @Test
    void 같은_질문으로_꺼낸_답에도_출처가_실린다() {
        ResponseCacheKey key = textKey("src-a");
        ResponseCacheEntity row = row(key, CITATIONS, true);
        when(repository.findByCacheKeyAndExpiresAtAfter(eq(key.cacheKey()), any())).thenReturn(Optional.of(row));

        Optional<ResponseCacheService.CachedAnswer> hit = service.get(key, QUESTION);

        assertThat(hit).isPresent();
        assertThat(hit.get().text()).isEqualTo("답");
        assertThat(hit.get().citations()).isEqualTo(CITATIONS);
        assertThat(hit.get().ragUsed()).isTrue();
        assertThat(row.getHitCount()).isEqualTo(1);
    }

    @Test
    void 비슷한_질문_찾기는_범위_열쇠와_설정한_기준값으로_한다() {
        when(embeddingService.isAvailable()).thenReturn(true);
        when(embeddingService.embed(anyString())).thenReturn(new float[]{0.1f});
        when(embeddingService.vectorToString(any())).thenReturn("[0.1]");
        when(settings.getDouble(eq(ResponseCacheService.SEMANTIC_THRESHOLD_KEY), anyDouble())).thenReturn(0.9);
        ResponseCacheKey key = textKey("src-a");

        service.get(key, QUESTION);

        verify(repository).findSemanticallySimilar("[0.1]", 0.9, key.scopeKey());
    }

    @Test
    void 그림이_붙은_질문은_비슷한_질문_찾기와_임베딩을_하지_않는다() {
        when(embeddingService.isAvailable()).thenReturn(true);
        ResponseCacheKey key = ResponseCacheKey.of(scope("src-a"), List.of(UnifiedMessage.ofUserContent(List.of(
                new ContentBlock.Image("image/png", "AAAA", null), new ContentBlock.Text(QUESTION)))));

        service.get(key, QUESTION);
        service.put(key, "model", QUESTION, new ResponseCacheService.CachedAnswer("답", null, false), 10);

        verify(repository, never()).findSemanticallySimilar(any(), anyDouble(), any());
        verify(embeddingService, after(300).never()).embed(anyString());
    }

    @Test
    void 임베딩이_없으면_조회에서_의미_비교를_건너뛴다() {
        when(embeddingService.isAvailable()).thenReturn(false);

        Optional<ResponseCacheService.CachedAnswer> hit = service.get(textKey("src-a"), QUESTION);

        assertThat(hit).isEmpty();
        verify(embeddingService, never()).embed(anyString());
        verify(repository, never()).findSemanticallySimilar(any(), anyDouble(), any());
    }

    @Test
    void 임베딩이_없으면_저장에서_임베딩을_만들지_않는다() {
        when(embeddingService.isAvailable()).thenReturn(false);

        service.put(textKey("src-a"), "model", QUESTION,
                new ResponseCacheService.CachedAnswer("답", null, false), 10);

        verify(repository).save(any(ResponseCacheEntity.class));
        verify(embeddingService, after(300).never()).embed(anyString());
        verify(repository, never()).updateEmbedding(any(), any());
    }

    @Test
    void 임베딩이_있으면_저장에서_임베딩을_쓴다() {
        when(embeddingService.isAvailable()).thenReturn(true);
        when(embeddingService.embed(anyString())).thenReturn(new float[]{0.1f});
        when(embeddingService.vectorToString(any())).thenReturn("[0.1]");

        service.put(textKey("src-a"), "model", QUESTION,
                new ResponseCacheService.CachedAnswer("답", null, false), 10);

        verify(repository, timeout(2000)).updateEmbedding(any(UUID.class), any());
    }

    /** TC-CACHE-013: 임베딩은 따로 도는 스레드에서 저장해도 요청의 테넌트 DB 에, 트랜잭션 안에서 적는다. */
    @Test
    void 임베딩은_요청의_테넌트와_트랜잭션_안에서_저장한다() throws InterruptedException {
        when(embeddingService.isAvailable()).thenReturn(true);
        when(embeddingService.embed(anyString())).thenReturn(new float[]{0.1f});
        when(embeddingService.vectorToString(any())).thenReturn("[0.1]");
        AtomicReference<String> tenantAtUpdate = new AtomicReference<>();
        CountDownLatch updated = new CountDownLatch(1);
        doAnswer(inv -> {
            tenantAtUpdate.set(TenantContext.getTenantId());
            updated.countDown();
            return null;
        }).when(repository).updateEmbedding(any(UUID.class), any());

        TenantContext.setTenantId("lexflow");
        try {
            service.put(textKey("src-a"), "model", QUESTION,
                    new ResponseCacheService.CachedAnswer("답", null, false), 10);
        } finally {
            TenantContext.clear();
        }

        assertThat(updated.await(2, TimeUnit.SECONDS)).isTrue();
        verify(repository).updateEmbedding(any(UUID.class), eq("[0.1]"));
        verify(transactions).executeWithoutResult(any());
        assertThat(tenantAtUpdate.get()).isEqualTo("lexflow");
    }

    private static ResponseCacheKey textKey(String ragSourceId) {
        return ResponseCacheKey.of(scope(ragSourceId), List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, QUESTION)));
    }

    private static ResponseCacheKey.Scope scope(String ragSourceId) {
        return new ResponseCacheKey.Scope("tenant", "conn", "model", ragSourceId, ModelConfig.defaults(),
                false, null, null, null, null, false, false, null, null);
    }

    private static ResponseCacheEntity row(ResponseCacheKey key, List<Map<String, Object>> citations, boolean ragUsed) {
        ResponseCacheEntity e = new ResponseCacheEntity();
        e.setId(UUID.randomUUID());
        e.setCacheKey(key.cacheKey());
        e.setScopeKey(key.scopeKey());
        e.setResponseText("답");
        e.setCitations(citations);
        e.setRagUsed(ragUsed);
        e.setHitCount(0);
        return e;
    }
}
