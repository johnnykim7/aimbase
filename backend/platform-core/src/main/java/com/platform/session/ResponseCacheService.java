package com.platform.session;

import com.platform.config.PlatformSettingsService;
import com.platform.domain.ResponseCacheEntity;
import com.platform.rag.EmbeddingService;
import com.platform.repository.ResponseCacheRepository;
import com.platform.tenant.TenantContext;
import com.platform.tenant.TenantDataSourceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 응답 캐시 서비스 (PRD-128: Exact Match, PRD-129: Semantic Match).
 *
 * <p>열쇠는 {@link ResponseCacheKey} 가 모델에 가는 입력 전부로 만든다(CR-208, BIZ-307).
 * 비슷한 질문 찾기는 범위 열쇠가 같은 캐시끼리만 견주고, 답과 함께 둔 출처를 그대로 돌려준다.
 */
@Service
public class ResponseCacheService {

    private static final Logger log = LoggerFactory.getLogger(ResponseCacheService.class);

    static final String TTL_MINUTES_KEY = "chat.response-cache-ttl-minutes";
    static final String SEMANTIC_THRESHOLD_KEY = "chat.response-cache-semantic-threshold";
    /** 설정 행이 없을 때만 쓴다. 값은 마스터 V97 이 넣은 행과 같다. */
    private static final int DEFAULT_TTL_MINUTES = 60;
    private static final double DEFAULT_SEMANTIC_THRESHOLD = 0.95;

    /** 캐시에서 꺼낸 답. 처음 답과 같은 출처를 싣는다. */
    public record CachedAnswer(String text, List<Map<String, Object>> citations, boolean ragUsed) {
    }

    private final ResponseCacheRepository cacheRepository;
    private final EmbeddingService embeddingService;
    private final TenantDataSourceManager tenantDataSourceManager;
    private final TransactionTemplate transactionTemplate;
    private final PlatformSettingsService platformSettings;

    public ResponseCacheService(ResponseCacheRepository cacheRepository,
                                 EmbeddingService embeddingService,
                                 TenantDataSourceManager tenantDataSourceManager,
                                 TransactionTemplate transactionTemplate,
                                 PlatformSettingsService platformSettings) {
        this.cacheRepository = cacheRepository;
        this.embeddingService = embeddingService;
        this.tenantDataSourceManager = tenantDataSourceManager;
        this.transactionTemplate = transactionTemplate;
        this.platformSettings = platformSettings;
    }

    /**
     * 캐시 조회: 같은 질문 열쇠, 없으면 같은 범위 안의 비슷한 질문.
     */
    public Optional<CachedAnswer> get(ResponseCacheKey key, String question) {
        Optional<CachedAnswer> exact = cacheRepository
                .findByCacheKeyAndExpiresAtAfter(key.cacheKey(), OffsetDateTime.now())
                .map(entity -> {
                    countHit(entity);
                    log.debug("Exact 캐시 히트: key={}, hits={}", key.cacheKey().substring(0, 12), entity.getHitCount());
                    return toAnswer(entity);
                });
        if (exact.isPresent() || !key.semanticAllowed()) return exact;

        return getSemanticMatch(key, question);
    }

    /**
     * PRD-129: Semantic Match. 범위 열쇠가 다른 캐시(다른 자료, 연결, 모델, 앞선 대화)와는 견주지 않는다.
     */
    private Optional<CachedAnswer> getSemanticMatch(ResponseCacheKey key, String question) {
        if (question == null || question.isBlank() || !embeddingService.isAvailable()) {
            return Optional.empty();
        }
        try {
            float[] embedding = embeddingService.embed(question);
            String embeddingStr = embeddingService.vectorToString(embedding);
            double threshold = platformSettings.getDouble(SEMANTIC_THRESHOLD_KEY, DEFAULT_SEMANTIC_THRESHOLD);
            return cacheRepository.findSemanticallySimilar(embeddingStr, threshold, key.scopeKey())
                    .map(entity -> {
                        countHit(entity);
                        log.info("Semantic 캐시 히트: 원본='{}', 캐시='{}'",
                                truncate(question, 30), truncate(entity.getUserMessage(), 30));
                        return toAnswer(entity);
                    });
        } catch (Exception e) {
            log.debug("Semantic 캐시 조회 실패 (무시): {}", e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 캐시 저장. 출처를 답과 함께 두고, 비슷한 질문 찾기가 허용된 열쇠만 임베딩을 만든다.
     */
    public void put(ResponseCacheKey key, String model, String question,
                    CachedAnswer answer, Integer tokenCount) {
        // 만료분까지 찾아 갱신한다. cache_key 가 UNIQUE 라 만료 행을 두고 새 행을 넣으면 중복키로 터진다.
        ResponseCacheEntity found = cacheRepository.findByCacheKey(key.cacheKey())
                .orElseGet(ResponseCacheEntity::new);
        found.setCacheKey(key.cacheKey());
        found.setScopeKey(key.scopeKey());
        found.setModel(model);
        found.setUserMessage(question);
        found.setResponseText(answer.text());
        found.setCitations(answer.citations());
        found.setRagUsed(answer.ragUsed());
        found.setTokenCount(tokenCount);
        found.setExpiresAt(OffsetDateTime.now().plusMinutes(
                platformSettings.getInt(TTL_MINUTES_KEY, DEFAULT_TTL_MINUTES)));

        final ResponseCacheEntity entity = cacheRepository.save(found);

        if (key.semanticAllowed() && embeddingService.isAvailable()) {
            // CR-208: 새 스레드는 요청의 테넌트를 물려받지 않고 트랜잭션도 없다. 그대로 부르면 수정 쿼리가 트랜잭션 없음으로
            // 거부되고, 테넌트 없이는 master DB 로 간다. 그래서 임베딩이 한 번도 저장되지 않아 비슷한 질문 찾기가 걸린 적이 없었다
            String tenantId = TenantContext.getTenantId();
            Thread.ofVirtual().start(() -> {
                try {
                    float[] embedding = embeddingService.embed(question);
                    String embeddingStr = embeddingService.vectorToString(embedding);
                    TenantContext.setTenantId(tenantId);
                    transactionTemplate.executeWithoutResult(
                            status -> cacheRepository.updateEmbedding(entity.getId(), embeddingStr));
                    log.debug("캐시 임베딩 저장: key={}", key.cacheKey().substring(0, 12));
                } catch (Exception e) {
                    log.debug("캐시 임베딩 저장 실패 (무시): {}", e.getMessage());
                } finally {
                    TenantContext.clear();
                }
            });
        }

        log.debug("캐시 저장: key={}, model={}", key.cacheKey().substring(0, 12), model);
    }

    private void countHit(ResponseCacheEntity entity) {
        entity.setHitCount(entity.getHitCount() + 1);
        cacheRepository.save(entity);
    }

    private static CachedAnswer toAnswer(ResponseCacheEntity entity) {
        return new CachedAnswer(entity.getResponseText(), entity.getCitations(), entity.isRagUsed());
    }

    /**
     * 매시 30분, 만료 캐시 삭제.
     *
     * <p>{@code response_cache} 는 테넌트 테이블이므로 테넌트별로 순회한다. CR-122 가
     * {@code tool_result_storage} 에서 겪은 것과 같은 함정이다. {@link TenantContext} 없이 부르면
     * master DB 로 라우팅되는데 master 엔 이 테이블이 없어 매번 조용히 실패한다.
     *
     * <p>순회 메서드에는 {@code @Transactional} 을 걸지 않는다. 트랜잭션이 첫 테넌트 커넥션에
     * 묶이면 이후 테넌트 라우팅이 어긋난다. 테넌트별 삭제만 {@link TransactionTemplate} 으로 감싼다.
     *
     * <p>순회 대상은 DataSource 가 이미 만들어진 테넌트뿐이다(CR-122 와 동일). 기동 후 한 번도
     * 트래픽이 없던 테넌트는 캐시에 쌓인 것도 없으므로 문제되지 않는다.
     */
    @Scheduled(cron = "0 30 * * * *")
    public void purgeExpired() {
        for (String tenantId : tenantDataSourceManager.getAllCachedDataSources().keySet()) {
            try {
                TenantContext.setTenantId(tenantId);
                Integer removed = transactionTemplate.execute(
                        status -> cacheRepository.deleteExpired(OffsetDateTime.now()));
                if (removed != null && removed > 0) {
                    log.info("만료 응답캐시 {}건 삭제 (tenant={})", removed, tenantId);
                }
            } catch (Exception e) {
                log.warn("응답캐시 정리 실패 tenant={}: {}", tenantId, e.getMessage());
            } finally {
                TenantContext.clear();
            }
        }
    }

    /** 만료된 캐시 정리 (수동 호출용, 현재 테넌트 컨텍스트 기준) */
    public int evictExpired() {
        return cacheRepository.deleteExpired(OffsetDateTime.now());
    }

    /** 캐시 통계 조회 */
    public java.util.Map<String, Object> getStats() {
        long totalCount = cacheRepository.count();
        long totalHits = cacheRepository.sumHitCount();
        return java.util.Map.of(
                "totalEntries", totalCount,
                "totalHits", totalHits
        );
    }

    private String truncate(String s, int maxLen) {
        if (s == null) return "";
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "...";
    }
}
