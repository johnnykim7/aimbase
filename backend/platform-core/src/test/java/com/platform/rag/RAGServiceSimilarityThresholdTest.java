package com.platform.rag;

import com.platform.domain.RetrievalConfigEntity;
import com.platform.rag.model.RetrievedChunk;
import com.platform.repository.KnowledgeSourceRepository;
import com.platform.repository.RetrievalConfigRepository;
import com.platform.service.PromptTemplateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * CR-207: 검색 설정의 유사도 문턱은 청크의 벡터 유사도와 견준다.
 * TC-RAG-012 ~ 014, 016. CR-208 의 응답 캐시 열쇠용 자료 문장 TC-CACHE-011 도 여기서 본다.
 */
@ExtendWith(MockitoExtension.class)
class RAGServiceSimilarityThresholdTest {

    private static final String SOURCE = "kb_office_a";

    @Mock private VectorSearcher vectorSearcher;
    @Mock private RetrievalConfigRepository retrievalConfigRepository;
    @Mock private MCPRagClient mcpRagClient;
    @Mock private PromptTemplateService promptTemplateService;
    @Mock private KnowledgeSourceRepository knowledgeSourceRepository;

    private RAGService ragService;

    @BeforeEach
    void setUp() {
        ragService = new RAGService(vectorSearcher, retrievalConfigRepository, mcpRagClient,
                promptTemplateService, knowledgeSourceRepository);
        lenient().when(knowledgeSourceRepository.findById(anyString())).thenReturn(Optional.empty());
    }

    private void useConfig(String threshold) {
        RetrievalConfigEntity config = new RetrievalConfigEntity();
        config.setId("default");
        config.setName("기본 검색 설정");
        config.setTopK(5);
        config.setSearchType("hybrid");
        config.setSimilarityThreshold(new BigDecimal(threshold));
        config.setActive(true);
        when(retrievalConfigRepository.findById(SOURCE)).thenReturn(Optional.empty());
        when(retrievalConfigRepository.findByIsActiveTrue()).thenReturn(List.of(config));
    }

    private static RetrievedChunk chunk(String id, double orderScore, Double cosine) {
        return new RetrievedChunk(id, "내용 " + id, orderScore, Map.of(), SOURCE, "doc-" + id, cosine);
    }

    @SuppressWarnings("unchecked")
    private static List<String> citedChunkIds(Map<String, Object> result) {
        return ((List<Map<String, Object>>) result.get("citations")).stream()
                .map(c -> (String) c.get("chunk_id"))
                .toList();
    }

    @Test
    void tcRag012_rerankFailed_hybridScoreIsNotComparedWithThreshold() {
        useConfig("0.70");
        when(vectorSearcher.search("상속 포기 기한", SOURCE, 5)).thenReturn(List.of(
                chunk("near", 0.0164, 0.82),
                chunk("far", 0.0161, 0.55)));

        Map<String, Object> result = ragService.buildContextWithCitations("상속 포기 기한", SOURCE, 0);

        assertThat(citedChunkIds(result)).containsExactly("near");
        assertThat((String) result.get("context")).contains("내용 near").doesNotContain("내용 far");
    }

    @Test
    void tcRag013_rerankSucceeded_rerankScoreIsNotComparedWithThreshold() {
        useConfig("0.70");
        List<RetrievedChunk> reranked = List.of(
                chunk("high-rerank-far", 6.1, 0.62),
                chunk("low-rerank-near", -2.3, 0.74));
        when(vectorSearcher.search("상속 포기 기한", SOURCE, 5)).thenReturn(reranked);

        Map<String, Object> result = ragService.buildContextWithCitations("상속 포기 기한", SOURCE, 0);
        String context = ragService.buildContext("상속 포기 기한", SOURCE, 0);

        assertThat(citedChunkIds(result)).containsExactly("low-rerank-near");
        assertThat(context).contains("내용 low-rerank-near").doesNotContain("내용 high-rerank-far");
    }

    @Test
    void tcRag014_unknownVectorSimilarity_droppedOnlyWhenThresholdIsSet() {
        useConfig("0.70");
        when(vectorSearcher.search("질문", SOURCE, 5)).thenReturn(List.of(chunk("unknown", 0.9, null)));

        assertThat(citedChunkIds(ragService.buildContextWithCitations("질문", SOURCE, 0))).isEmpty();

        useConfig("0");
        assertThat(citedChunkIds(ragService.buildContextWithCitations("질문", SOURCE, 0)))
                .containsExactly("unknown");
    }

    @Test
    void tcRag016_sourceLineSimilarityIsVectorSimilarity() {
        useConfig("0");
        when(vectorSearcher.search("상속 포기 기한", SOURCE, 5)).thenReturn(List.of(
                chunk("reranked", -2.3, 0.74),
                chunk("unknown", 0.9, null)));

        String withCitations = (String) ragService.buildContextWithCitations("상속 포기 기한", SOURCE, 0).get("context");
        String plain = ragService.buildContext("상속 포기 기한", SOURCE, 0);

        for (String context : List.of(withCitations, plain)) {
            assertThat(context).contains("(출처: " + SOURCE + ", 유사도: 0.740)")
                    .contains("(출처: " + SOURCE + ")")
                    .doesNotContain("-2.300")
                    .doesNotContain("0.900");
        }
    }

    /** CR-208 TC-CACHE-011: 응답 캐시 열쇠용 자료 문장은 모델에게 주는 문장에서 유사도만 뺀 것이다. */
    @Test
    void tcCache011_cacheContextDropsOnlySimilarity() {
        useConfig("0");
        when(vectorSearcher.search("상속 포기 기한", SOURCE, 5)).thenReturn(List.of(
                chunk("scored", 0.8, 0.74),
                chunk("unknown", 0.9, null)));

        Map<String, Object> result = ragService.buildContextWithCitations("상속 포기 기한", SOURCE, 0);
        String context = (String) result.get("context");
        String cacheContext = (String) result.get(RAGService.CACHE_CONTEXT);

        assertThat(context).contains(", 유사도: 0.740)");
        assertThat(cacheContext).doesNotContain("유사도")
                .contains("[1] 내용 scored").contains("[2] 내용 unknown")
                .isEqualTo(context.replace(", 유사도: 0.740)", ")"));
    }
}
