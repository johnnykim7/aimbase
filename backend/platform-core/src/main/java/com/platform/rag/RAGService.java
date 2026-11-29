package com.platform.rag;

import com.platform.domain.KnowledgeSourceEntity;
import com.platform.domain.RetrievalConfigEntity;
import com.platform.rag.model.RetrievedChunk;
import com.platform.repository.KnowledgeSourceRepository;
import com.platform.repository.RetrievalConfigRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

/**
 * RAG 컨텍스트를 LLM에 주입할 문자열로 빌드하는 서비스.
 *
 * B9: RetrievalConfig가 존재하면 해당 설정(topK, similarityThreshold, contextTemplate 등)을 적용.
 */
@Component
public class RAGService {

    private static final Logger log = LoggerFactory.getLogger(RAGService.class);
    private static final int DEFAULT_TOP_K = 5;
    private static final BigDecimal DEFAULT_SIMILARITY_THRESHOLD = new BigDecimal("0.0");

    /**
     * {@link #buildContextWithCitations} 결과에서 응답 캐시 열쇠용 자료 문장의 키(CR-208, BIZ-307).
     * 모델에게 주는 {@code context} 와 같고 출처 줄의 유사도만 뺐다. 유사도는 질문 문장마다 조금씩 달라
     * 열쇠에 넣으면 같은 조각을 받은 비슷한 질문끼리도 열쇠가 갈린다.
     */
    public static final String CACHE_CONTEXT = "cache_context";

    private final VectorSearcher vectorSearcher;
    private final RetrievalConfigRepository retrievalConfigRepository;
    private final MCPRagClient mcpRagClient;
    private final com.platform.service.PromptTemplateService promptTemplateService;
    private final KnowledgeSourceRepository knowledgeSourceRepository;

    public RAGService(VectorSearcher vectorSearcher,
                      RetrievalConfigRepository retrievalConfigRepository,
                      MCPRagClient mcpRagClient,
                      com.platform.service.PromptTemplateService promptTemplateService,
                      KnowledgeSourceRepository knowledgeSourceRepository) {
        this.vectorSearcher = vectorSearcher;
        this.retrievalConfigRepository = retrievalConfigRepository;
        this.mcpRagClient = mcpRagClient;
        this.promptTemplateService = promptTemplateService;
        this.knowledgeSourceRepository = knowledgeSourceRepository;
    }

    /**
     * 쿼리와 유사한 청크를 검색하여 LLM 시스템 프롬프트용 컨텍스트 문자열 생성.
     * 활성화된 RetrievalConfig가 존재하면 해당 설정(topK, similarityThreshold, contextTemplate)을 적용.
     *
     * @param query    사용자 쿼리
     * @param sourceId 검색 대상 지식 소스 ID
     * @param topK     최대 청크 수 (0 이하면 기본값 5 사용, RetrievalConfig가 있으면 무시)
     * @return 시스템 프롬프트로 주입할 컨텍스트 문자열
     */
    public String buildContext(String query, String sourceId, int topK) {
        // B9: 활성 RetrievalConfig 로드 (sourceId를 config ID로 조회, 없으면 첫 번째 활성 설정 사용)
        RetrievalConfigEntity config = resolveConfig(sourceId);

        int k = DEFAULT_TOP_K;
        BigDecimal similarityThreshold = DEFAULT_SIMILARITY_THRESHOLD;
        String contextTemplate = null;

        if (config != null) {
            k = config.getTopK();
            similarityThreshold = config.getSimilarityThreshold() != null
                    ? config.getSimilarityThreshold() : DEFAULT_SIMILARITY_THRESHOLD;
            contextTemplate = config.getContextTemplate();
            log.debug("Using RetrievalConfig '{}': topK={}, threshold={}, searchType={}",
                    config.getId(), k, similarityThreshold, config.getSearchType());
        } else {
            k = topK > 0 ? topK : DEFAULT_TOP_K;
        }

        // PRD-119: Query Transform 오케스트레이션
        String searchType = config != null ? config.getSearchType() : null;
        String effectiveQuery = query;
        List<String> additionalQueries = List.of();

        String transformStrategy = config != null && config.getQueryProcessing() != null
                ? (String) config.getQueryProcessing().get("transform_strategy") : null;

        if (transformStrategy != null && mcpRagClient.isAvailable()) {
            String strategy = transformStrategy;
            try {
                Map<String, Object> transformResult = mcpRagClient.transformQuery(query, strategy);
                Object transformed = transformResult.get("transformed_queries");
                if (transformed instanceof List<?> tList && !tList.isEmpty()) {
                    @SuppressWarnings("unchecked")
                    List<String> tQueries = (List<String>) tList;
                    effectiveQuery = tQueries.get(0);
                    additionalQueries = tQueries.size() > 1 ? tQueries.subList(1, tQueries.size()) : List.of();
                    log.debug("Query transform '{}': {} → {} queries", strategy, query, tQueries.size());
                }
            } catch (Exception e) {
                log.warn("Query transform failed, using original query: {}", e.getMessage());
            }
        }

        // PRD-117: parent_child 검색 타입이면 계층적 검색
        List<RetrievedChunk> chunks;
        if ("parent_child".equals(searchType)) {
            chunks = vectorSearcher.searchParentChild(effectiveQuery, sourceId, k);
        } else {
            chunks = vectorSearcher.search(effectiveQuery, sourceId, k);
        }

        // Multi-Query: 추가 쿼리로 검색 후 결과 병합 (중복 제거)
        if (!additionalQueries.isEmpty()) {
            Set<String> seenContents = new LinkedHashSet<>();
            chunks.forEach(c -> seenContents.add(c.content()));

            for (String addQuery : additionalQueries) {
                List<RetrievedChunk> addResults = "parent_child".equals(searchType)
                        ? vectorSearcher.searchParentChild(addQuery, sourceId, k)
                        : vectorSearcher.search(addQuery, sourceId, k);
                for (RetrievedChunk r : addResults) {
                    if (seenContents.add(r.content())) {
                        chunks = new ArrayList<>(chunks);
                        chunks.add(r);
                    }
                }
            }

            // 점수 내림차순 재정렬 후 topK 제한
            chunks = chunks.stream()
                    .sorted((a, b) -> Double.compare(b.score(), a.score()))
                    .limit(k)
                    .toList();
        }

        chunks = filterBySimilarity(chunks, similarityThreshold);

        if (chunks.isEmpty()) {
            log.debug("No relevant chunks found for query='{}' in sourceId='{}'", query, sourceId);
            return "";
        }

        log.debug("Building RAG context from {} chunks for query='{}'", chunks.size(), query);

        // 컨텍스트 템플릿이 설정되어 있으면 사용, 아니면 기본 RAG 시스템 프롬프트
        StringBuilder sb = new StringBuilder();

        if (contextTemplate != null && !contextTemplate.isBlank()) {
            sb.append(contextTemplate).append("\n\n");
        } else {
            // CR-036: DB 외부화된 RAG 기본 프롬프트
            String ragDefault = promptTemplateService.getTemplate("rag.default.system");
            if (ragDefault != null) {
                sb.append(ragDefault).append("\n\n");
            } else {
                sb.append("You are an AI assistant that answers accurately based on the provided documents.\n\n");
                sb.append("## Rules\n");
                sb.append("1. You must answer solely based on the [Reference Documents] below.\n");
                sb.append("2. If the information is not found, respond with \"The requested information could not be found in the provided documents.\"\n");
                sb.append("3. Cite sources using [1], [2] format in your answers.\n");
                sb.append("4. You may synthesize content from multiple documents, but must clearly attribute each source.\n");
                sb.append("5. Do not use speculation or external knowledge.\n\n");
            }
        }

        sb.append("## 참고 문서\n\n");

        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk chunk = chunks.get(i);
            sb.append("[").append(i + 1).append("] ")
              .append(chunk.content())
              .append(sourceLine(chunk))
              .append("\n\n");
        }

        return sb.toString().strip();
    }

    /**
     * PRD-124: 시맨틱 캐시를 포함한 컨텍스트 빌드.
     * 캐시 히트 시 DB 검색 없이 즉시 반환, 미스 시 검색 후 캐시 저장.
     */
    @SuppressWarnings("unchecked")
    public String buildContextWithCache(String query, String sourceId, int topK) {
        if (mcpRagClient.isAvailable()) {
            try {
                // 캐시 조회
                Map<String, Object> cacheResult = mcpRagClient.callToolRaw("cache_lookup", Map.of(
                        "query", query, "source_id", sourceId, "threshold", 0.95));
                if (Boolean.TRUE.equals(cacheResult.get("hit"))) {
                    log.info("Semantic cache HIT for query='{}', similarity={}",
                            query, cacheResult.get("similarity"));
                    return (String) cacheResult.get("response_text");
                }
            } catch (Exception e) {
                log.debug("Cache lookup failed: {}", e.getMessage());
            }
        }

        // 캐시 미스: 일반 검색
        String context = buildContext(query, sourceId, topK);

        // 검색 결과를 캐시에 저장
        if (!context.isEmpty() && mcpRagClient.isAvailable()) {
            try {
                mcpRagClient.callToolRaw("cache_store", Map.of(
                        "query", query, "source_id", sourceId,
                        "response_text", context, "metadata", "{}", "ttl_hours", 24));
            } catch (Exception e) {
                log.debug("Cache store failed: {}", e.getMessage());
            }
        }

        return context;
    }

    /**
     * PRD-125 / CR-058: 인용 번호 포함 컨텍스트 빌드.
     *
     * <p>검색된 청크를 직접 사용해 {@code context} 문자열(LLM system prompt용)과
     * {@code citations} 메타데이터(UI용)를 함께 반환한다. 기존 시그니처는 유지하며
     * 포맷만 CR-058 위젯 스펙({@code chunk_id, document_name, score, content_preview,
     * page_number}) 으로 확장했다.
     *
     * @return {context: String, citations: List&lt;Map&gt;}
     */
    public Map<String, Object> buildContextWithCitations(String query, String sourceId, int topK) {
        // 1) 검색 (buildContext 와 동일한 설정 해석 + 검색 로직을 최소 재사용)
        RetrievalConfigEntity config = resolveConfig(sourceId);
        int k;
        java.math.BigDecimal threshold = DEFAULT_SIMILARITY_THRESHOLD;
        if (config != null) {
            k = config.getTopK();
            if (config.getSimilarityThreshold() != null) threshold = config.getSimilarityThreshold();
        } else {
            k = topK > 0 ? topK : DEFAULT_TOP_K;
        }

        String searchType = config != null ? config.getSearchType() : null;
        List<RetrievedChunk> chunks = "parent_child".equals(searchType)
                ? vectorSearcher.searchParentChild(query, sourceId, k)
                : vectorSearcher.search(query, sourceId, k);

        chunks = filterBySimilarity(chunks, threshold);

        // 2) 문서명 단일 조회 (sourceId → name). 존재하지 않으면 sourceId 자체를 fallback.
        String safeSourceId = sourceId != null ? sourceId : "";
        String documentName = knowledgeSourceRepository != null && !safeSourceId.isEmpty()
                ? knowledgeSourceRepository.findById(safeSourceId)
                    .map(KnowledgeSourceEntity::getName)
                    .orElse(safeSourceId)
                : safeSourceId;

        // 3) LLM 시스템 프롬프트용 컨텍스트 문자열 조립. CR-208: 응답 캐시 열쇠용 문장을 같은 머리말과 조각으로 함께 만든다
        String context = "";
        String cacheContext = "";
        if (!chunks.isEmpty()) {
            StringBuilder header = new StringBuilder();
            String contextTemplate = config != null ? config.getContextTemplate() : null;
            if (contextTemplate != null && !contextTemplate.isBlank()) {
                header.append(contextTemplate).append("\n\n");
            } else {
                String ragDefault = promptTemplateService.getTemplate("rag.default.system");
                if (ragDefault != null) {
                    header.append(ragDefault).append("\n\n");
                }
            }
            header.append("## 참고 문서\n\n");
            context = referenceList(header, chunks, true);
            cacheContext = referenceList(header, chunks, false);
        }

        // 4) citations 메타데이터 (위젯 렌더 입력)
        List<Map<String, Object>> citations = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk c = chunks.get(i);
            Map<String, Object> cit = new LinkedHashMap<>();
            cit.put("index", i + 1);
            cit.put("chunk_id", c.chunkId());
            cit.put("source_id", c.sourceId());
            cit.put("document_name", documentName);
            cit.put("score", c.score());
            cit.put("content_preview", preview(c.content(), 200));
            Integer page = extractPageNumber(c.metadata());
            if (page != null) cit.put("page_number", page);
            citations.add(cit);
        }

        return Map.of("context", context, CACHE_CONTEXT, cacheContext, "citations", citations);
    }

    private static String referenceList(CharSequence header, List<RetrievedChunk> chunks, boolean withSimilarity) {
        StringBuilder sb = new StringBuilder(header);
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk c = chunks.get(i);
            sb.append("[").append(i + 1).append("] ")
              .append(c.content())
              .append(sourceLine(c, withSimilarity))
              .append("\n\n");
        }
        return sb.toString().strip();
    }

    private static String sourceLine(RetrievedChunk c) {
        return sourceLine(c, true);
    }

    /** 모델에게 주는 청크의 출처 줄. 「유사도」 칸에는 벡터 유사도를 싣는다. 청크의 {@code score} 는
     * 재정렬 점수일 수 있어 유사도가 아니다(CR-207). 벡터 유사도를 모르는 청크와 응답 캐시 열쇠용
     * 문장(CR-208)은 유사도 칸을 뺀다. */
    private static String sourceLine(RetrievedChunk c, boolean withSimilarity) {
        if (!withSimilarity || c.vectorScore() == null) return "\n(출처: " + c.sourceId() + ")";
        return "\n(출처: " + c.sourceId() + String.format(", 유사도: %.3f)", c.vectorScore());
    }

    /**
     * 검색 설정의 유사도 문턱(POL-011)으로 청크를 거른다.
     *
     * <p>문턱은 코사인 유사도 척도의 값이라 청크의 벡터 유사도와 견준다. 청크의 {@code score} 는
     * 순서를 정하는 점수이고 경로마다 척도가 다르다(재정렬 점수는 범위가 없고, 재정렬이 실패하면
     * 남는 하이브리드 합산 점수는 0.02 를 넘지 못한다). 그 점수와 견주면 문턱 0.7 에서 청크가 모두
     * 빠졌다(CR-207). 벡터 유사도를 모르는 청크는 문턱을 넘었는지 알 수 없어 뺀다.</p>
     */
    private static List<RetrievedChunk> filterBySimilarity(List<RetrievedChunk> chunks, BigDecimal threshold) {
        if (threshold == null || threshold.compareTo(BigDecimal.ZERO) <= 0) {
            return chunks;
        }
        List<RetrievedChunk> kept = chunks.stream()
                .filter(c -> c.vectorScore() != null
                        && BigDecimal.valueOf(c.vectorScore()).compareTo(threshold) >= 0)
                .toList();
        long unknown = chunks.stream().filter(c -> c.vectorScore() == null).count();
        if (unknown > 0) {
            log.warn("Dropped {} chunk(s) without vector similarity under similarity threshold {}",
                    unknown, threshold);
        }
        return kept;
    }

    private static String preview(String content, int max) {
        if (content == null) return "";
        String normalized = content.strip().replaceAll("\\s+", " ");
        if (normalized.length() <= max) return normalized;
        return normalized.substring(0, max) + "…";
    }

    private static Integer extractPageNumber(Map<String, Object> metadata) {
        if (metadata == null) return null;
        for (String key : new String[]{"page_number", "page", "pageNo"}) {
            Object v = metadata.get(key);
            if (v instanceof Number n) return n.intValue();
            if (v instanceof String s) {
                try { return Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) {}
            }
        }
        return null;
    }

    /**
     * sourceId에 매칭되는 RetrievalConfig를 찾거나, 첫 번째 활성 설정을 반환.
     */
    private RetrievalConfigEntity resolveConfig(String sourceId) {
        // 1. sourceId와 동일한 ID의 config가 있으면 사용
        var byId = retrievalConfigRepository.findById(sourceId);
        if (byId.isPresent() && byId.get().isActive()) {
            return byId.get();
        }
        // 2. 활성 config 중 첫 번째 사용 (전역 기본 설정)
        List<RetrievalConfigEntity> activeConfigs = retrievalConfigRepository.findByIsActiveTrue();
        return activeConfigs.isEmpty() ? null : activeConfigs.get(0);
    }
}
