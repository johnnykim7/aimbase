package com.platform.repository;

import com.platform.domain.WorkflowRunEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface WorkflowRunRepository extends JpaRepository<WorkflowRunEntity, UUID> {
    Page<WorkflowRunEntity> findByWorkflowIdOrderByStartedAtDesc(String workflowId, Pageable pageable);

    /**
     * CR-102: 전체 워크플로우 횡단 run 목록 — workflow_id / status 필터 옵션, 최신순.
     * CR-130: {@code runType} 추가 — "chat"=채팅 run(workflowId IS NULL),
     * "workflow"=워크플로우 run(workflowId IS NOT NULL), null=전체.
     * 서버측 필터라 현재 페이지가 아니라 전체 기준으로 걸러진다.
     */
    @Query("""
            SELECT r FROM WorkflowRunEntity r
            WHERE (:workflowId IS NULL OR r.workflowId = :workflowId)
              AND (:status IS NULL OR r.status = :status)
              AND (:runType IS NULL
                   OR (:runType = 'chat' AND r.workflowId IS NULL)
                   OR (:runType = 'workflow' AND r.workflowId IS NOT NULL))
            ORDER BY r.startedAt DESC
            """)
    Page<WorkflowRunEntity> searchRuns(@Param("workflowId") String workflowId,
                                       @Param("status") String status,
                                       @Param("runType") String runType,
                                       Pageable pageable);
    List<WorkflowRunEntity> findBySessionId(String sessionId);
    Page<WorkflowRunEntity> findByStatusOrderByStartedAtDesc(String status, Pageable pageable);

    /** CR-065: 부모 run 의 자식 서브워크플로우 run 트리 조회. */
    List<WorkflowRunEntity> findByParentRunIdOrderByStartedAtAsc(UUID parentRunId);

    void deleteByWorkflowId(String workflowId);

    /** CR-235 BIZ-352: 이 서버에서 도는 진행 중 실행의 살아 있음 기록을 고친다. 끝난 실행은 건드리지 않는다. */
    @Modifying
    @Transactional
    @Query(value = "UPDATE workflow_runs SET heartbeat_at = :at WHERE id IN (:ids) AND status IN ('running', 'RUNNING')",
            nativeQuery = true)
    int touchHeartbeat(@Param("ids") Collection<UUID> ids, @Param("at") OffsetDateTime at);

    /** CR-235 BIZ-353: 살아 있음 기록(비었으면 시작 시각)이 기준 시각보다 오래된 진행 중 실행. */
    @Query(value = "SELECT * FROM workflow_runs WHERE status IN ('running', 'RUNNING') "
            + "AND COALESCE(heartbeat_at, started_at) < :cutoff", nativeQuery = true)
    List<WorkflowRunEntity> findStaleRunning(@Param("cutoff") OffsetDateTime cutoff);

    /**
     * CR-235 BIZ-353: 조회 때 상태 그대로이고 기록이 여전히 오래됐을 때만 끝 상태로 닫는다. 그 사이 실행 스레드나
     * 강제 취소가 먼저 쓴 끝 상태, 다시 살아난 기록은 덮지 않는다. 반환은 바꾼 행 수.
     */
    @Modifying
    @Transactional
    @Query(value = "UPDATE workflow_runs SET status = :to, completed_at = :at, error = CAST(:error AS jsonb) "
            + "WHERE id = :id AND status = :from AND COALESCE(heartbeat_at, started_at) < :cutoff", nativeQuery = true)
    int closeIfStale(@Param("id") UUID id, @Param("from") String from, @Param("to") String to,
                     @Param("at") OffsetDateTime at, @Param("error") String errorJson,
                     @Param("cutoff") OffsetDateTime cutoff);
}
