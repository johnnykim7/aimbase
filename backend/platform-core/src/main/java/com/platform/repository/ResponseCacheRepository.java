package com.platform.repository;

import com.platform.domain.ResponseCacheEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ResponseCacheRepository extends JpaRepository<ResponseCacheEntity, UUID> {

    Optional<ResponseCacheEntity> findByCacheKeyAndExpiresAtAfter(String cacheKey, OffsetDateTime now);

    /**
     * 만료 여부와 무관하게 찾는다. cache_key 에 UNIQUE(idx_response_cache_key)가 걸려 있어
     * 저장 시에는 만료된 행도 찾아 갱신해야 한다 — 조회(만료 제외)만 보고 새 행을 넣으면
     * 중복키로 터진다.
     */
    Optional<ResponseCacheEntity> findByCacheKey(String cacheKey);

    @Modifying
    @Query("DELETE FROM ResponseCacheEntity e WHERE e.expiresAt < :now")
    int deleteExpired(OffsetDateTime now);

    @Query("SELECT COALESCE(SUM(e.hitCount), 0) FROM ResponseCacheEntity e")
    long sumHitCount();

    /** PRD-129: 임베딩 벡터 업데이트 */
    @Modifying
    @Query(value = "UPDATE response_cache SET query_embedding = CAST(:embedding AS vector) WHERE id = :id",
            nativeQuery = true)
    void updateEmbedding(UUID id, String embedding);

    /**
     * PRD-129: Semantic Match. 범위 열쇠가 같고 만료되지 않은 캐시 중 유사도가 문턱 이상인 가장 가까운 1건.
     * 범위 열쇠가 다르면 자료, 연결, 모델, 앞선 대화가 다른 답이라 견주지 않는다(CR-208, BIZ-307).
     */
    @Query(value = """
            SELECT * FROM response_cache
            WHERE scope_key = :scopeKey
              AND query_embedding IS NOT NULL
              AND expires_at > NOW()
              AND 1 - (query_embedding <=> CAST(:embedding AS vector)) >= :threshold
            ORDER BY query_embedding <=> CAST(:embedding AS vector)
            LIMIT 1
            """, nativeQuery = true)
    Optional<ResponseCacheEntity> findSemanticallySimilar(String embedding, double threshold, String scopeKey);
}
