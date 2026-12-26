package com.platform.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.domain.PendingApprovalEntity;
import com.platform.domain.WorkflowEntity;
import com.platform.domain.WorkflowRunEntity;
import com.platform.domain.master.PlatformWorkflowEntity;
import com.platform.monitoring.PlatformMetrics;
import com.platform.repository.PendingApprovalRepository;
import com.platform.repository.WorkflowRepository;
import com.platform.repository.WorkflowRunRepository;
import com.platform.tenant.TenantContext;
import com.platform.workflow.model.ErrorHandling;
import com.platform.workflow.model.GraphMode;
import com.platform.workflow.model.WorkflowStep;
import com.platform.workflow.step.StepExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 워크플로우 DAG 실행 엔진.
 *
 * 주요 기능:
 * - Virtual Thread 기반 비동기 실행
 * - dependsOn 기반 위상 정렬 (Kahn's Algorithm)
 * - 스텝별 재시도 (ErrorHandling.retryMaxAttempts)
 * - CONDITION 스텝 → true/false 분기 캐스케이드 스킵
 * - HUMAN_INPUT 스텝 → PendingApproval 생성 후 일시 중단 / resume() 으로 재개
 */
@Component
public class WorkflowEngine {

    private static final Logger log = LoggerFactory.getLogger(WorkflowEngine.class);

    /**
     * CR-218 BIZ-325: 공용 워크플로우 실행 기록의 워크플로우 번호 접두사. 실행 기록 표의 외래키(테넌트 V99)가
     * 이 접두사로 시작하는 번호를 테넌트 워크플로우 번호로 보지 않으므로, 테넌트 워크플로우 번호로는 쓸 수 없다.
     */
    public static final String PLATFORM_WORKFLOW_ID_PREFIX = "platform:";

    private static final String WORKFLOW_APPROVAL_CHANNEL = "workflow";
    private static final String APPROVAL_PENDING = "pending";

    private final WorkflowRepository workflowRepository;
    private final WorkflowRunRepository workflowRunRepository;
    private final PendingApprovalRepository pendingApprovalRepository;
    private final ObjectMapper objectMapper;
    private final Map<WorkflowStep.StepType, StepExecutor> executors;
    private final PlatformMetrics platformMetrics;
    /** CR-058: 스텝/런 상태 전이 이벤트 브로드캐스터. null 이면 발행 스킵(테스트 편의). */
    private final com.platform.workflow.event.WorkflowEventPublisher eventPublisher;
    /** CR-090: workflow_run_events 비동기 기록. null 허용(테스트 편의). */
    private final com.platform.workflow.event.WorkflowRunEventRecorder eventRecorder;

    // CR-107: run 의 격리 workspace 경로(세션 workspaceRef)를 StepContext 에 주입하기 위한 의존.
    // 옵셔널 — 미가용 시 workspacePath=null(기존 폴백 동작).
    private final com.platform.session.SessionStore sessionStore;

    // CR-107 후속: 워크플로우 run 마다 격리 workspace 경로를 만들기 위한 base. 옵셔널.
    private final com.platform.config.WorkspaceProperties workspaceProperties;

    // CR-116: 강제 취소 시 run→CLI worker 역추적 + worker kill 용. 옵셔널(미주입 시 force 는 협조적 표식만).
    private final com.platform.agent.ActiveCliWorkerRegistry activeCliWorkerRegistry;
    private final com.platform.llm.ConnectionAdapterFactory connectionAdapterFactory;

    /**
     * CR-105/CR-121: 협조적 중지 요청 레지스트리 — {@link #requestCancel(UUID)} 가 runId 를 넣고,
     * DAG/cyclic 실행 루프가 스텝 경계에서, LARGE_INPUT 실행기가 청크 경계에서 검사한다.
     * CR-121 에서 별도 빈({@link WorkflowCancellationRegistry})으로 분리해 스텝 실행기와 표식을 공유한다.
     * 같은 JVM 인스턴스에서 도는 run 만 인터셉트 가능(VT fire-and-forget 모델, 멀티노드 시 인스턴스 로컬).
     */
    private final WorkflowCancellationRegistry cancelRegistry;

    /** CR-147: 단계 지정 스킬 고정. 미주입 환경(일부 단위 테스트)이면 고정하지 않고 실행기가 스스로 해석한다. */
    private final com.platform.skill.StepSkillService stepSkills;

    /** CR-164: 실행 입력 _dev_work_item 을 개발 작업에 잇는다. 미주입 환경(일부 단위 테스트)이면 잇지 않는다. */
    private final com.platform.devwork.DevWorkItemRunBinding devWorkRunBinding;
    /** CR-174: 실행 입력 _callback 의 칸을 run 을 만들기 전에 검사한다. 회신 자체는 RunCompleted 를 받아 보낸다. */
    private final com.platform.workflow.callback.RunCompletionCallback runCallback;

    public WorkflowEngine(WorkflowRepository workflowRepository,
                          WorkflowRunRepository workflowRunRepository,
                          PendingApprovalRepository pendingApprovalRepository,
                          ObjectMapper objectMapper,
                          List<StepExecutor> stepExecutors,
                          PlatformMetrics platformMetrics,
                          com.platform.workflow.event.WorkflowEventPublisher eventPublisher,
                          org.springframework.beans.factory.ObjectProvider<com.platform.workflow.event.WorkflowRunEventRecorder> eventRecorderProvider,
                          org.springframework.beans.factory.ObjectProvider<com.platform.session.SessionStore> sessionStoreProvider,
                          org.springframework.beans.factory.ObjectProvider<com.platform.config.WorkspaceProperties> workspacePropertiesProvider,
                          org.springframework.beans.factory.ObjectProvider<com.platform.agent.ActiveCliWorkerRegistry> activeCliWorkerRegistryProvider,
                          org.springframework.beans.factory.ObjectProvider<com.platform.llm.ConnectionAdapterFactory> connectionAdapterFactoryProvider,
                          org.springframework.beans.factory.ObjectProvider<WorkflowCancellationRegistry> cancelRegistryProvider,
                          org.springframework.beans.factory.ObjectProvider<com.platform.skill.StepSkillService> stepSkillsProvider,
                          org.springframework.beans.factory.ObjectProvider<com.platform.devwork.DevWorkItemRunBinding> devWorkRunBindingProvider,
                          org.springframework.beans.factory.ObjectProvider<com.platform.workflow.callback.RunCompletionCallback> runCallbackProvider) {
        this.workflowRepository = workflowRepository;
        this.workflowRunRepository = workflowRunRepository;
        this.pendingApprovalRepository = pendingApprovalRepository;
        this.objectMapper = objectMapper;
        this.executors = stepExecutors.stream()
                .collect(Collectors.toMap(StepExecutor::supports, e -> e));
        this.platformMetrics = platformMetrics;
        this.eventPublisher = eventPublisher;
        // ObjectProvider 로 옵셔널 주입 — 기존 테스트가 5-arg/6-arg 생성자 mock 으로 호환 유지
        this.eventRecorder = eventRecorderProvider != null ? eventRecorderProvider.getIfAvailable() : null;
        this.sessionStore = sessionStoreProvider != null ? sessionStoreProvider.getIfAvailable() : null;
        this.workspaceProperties = workspacePropertiesProvider != null ? workspacePropertiesProvider.getIfAvailable() : null;
        // CR-116: 옵셔널 — 미주입 환경(일부 단위 테스트)에서는 force 가 협조적 표식만 남긴다.
        this.activeCliWorkerRegistry = activeCliWorkerRegistryProvider != null ? activeCliWorkerRegistryProvider.getIfAvailable() : null;
        this.connectionAdapterFactory = connectionAdapterFactoryProvider != null ? connectionAdapterFactoryProvider.getIfAvailable() : null;
        // CR-121: 미주입 환경(일부 단위 테스트)이면 자체 인스턴스로 폴백 — 스텝 실행기와 공유 안 되지만 엔진 자체 동작은 유지.
        WorkflowCancellationRegistry cr = cancelRegistryProvider != null ? cancelRegistryProvider.getIfAvailable() : null;
        this.cancelRegistry = cr != null ? cr : new WorkflowCancellationRegistry();
        this.stepSkills = stepSkillsProvider != null ? stepSkillsProvider.getIfAvailable() : null;
        this.devWorkRunBinding = devWorkRunBindingProvider != null ? devWorkRunBindingProvider.getIfAvailable() : null;
        this.runCallback = runCallbackProvider != null ? runCallbackProvider.getIfAvailable() : null;
        log.info("WorkflowEngine initialized with executors: {}", this.executors.keySet());
    }

    /**
     * run 종료(정상/예외/취소) 시 CLI 워커 잔여 정리.
     *
     * <p>CR-071 에서 한 번 no-op 로 비웠으나(어댑터가 success/timeout 경로에서 sessionId 단위 정리),
     * CR-121 에서 LARGE_INPUT 청크 sessionId 가 제각각이라 sessionId 단위 정리만으로는 누락 잔여가
     * 좀비로 남는 것이 확인됨(취소된 run 의 청크 워커가 어느 경로로도 안 닫힘). 그래서 run 종료의
     * 최종 안전망으로 부모 runId 접두사 일괄 정리를 건다. best-effort.
     */
    private void shutdownCliWorkers(String runId) {
        try {
            cleanupWorkersByPrefix(UUID.fromString(runId), null);
        } catch (Exception e) {
            log.warn("CR-121: run 종료 prefix cleanup 실패 (run={}): {}", runId, e.getMessage());
        }
    }

    // ─── 협조적 중지 (CR-105) ─────────────────────────────────────────────

    /**
     * 진행 중인 run 에 협조적 중지를 요청한다. 실행 루프가 다음 스텝 경계에서 이 요청을 감지해
     * 현재 스텝까지만 마치고 status=cancelled 로 종료한다(진행 중 스텝은 강제로 끊지 않음).
     *
     * <p>같은 JVM 에서 도는 run 에만 표식을 남긴다. 멀티노드 환경에서 다른 인스턴스가 실행 중인
     * run 은 이 메모리 플래그로 잡히지 않는다(향후 DB 폴링 보강 여지).
     *
     * @return 표식 등록 여부(이미 등록돼 있었으면 false)
     */
    public boolean requestCancel(UUID runId) {
        boolean added = cancelRegistry.request(runId.toString());
        log.info("Cancel requested for run '{}' (newlyMarked={})", runId, added);
        return added;
    }

    /**
     * 워크플로우 run 중지(협조적). 컨트롤러 진입점.
     *
     * <ul>
     *   <li><b>running</b>: 중지 표식만 세운다. 백그라운드 실행 루프가 다음 스텝 경계에서
     *       감지해 cancelled 로 종료한다(현재 스텝은 끝까지 수행).</li>
     *   <li><b>pending_approval</b>: 백그라운드 스레드가 없으므로(승인 대기 중) 즉시 cancelled 로
     *       전이하고 종료 이벤트를 발행한다. 대기 중인 승인 엔티티도 정리한다.</li>
     *   <li>그 외(completed/failed/cancelled): 이미 종료된 run — 변경 없이 그대로 반환.</li>
     * </ul>
     *
     * @return 중지 처리 후의 run 엔티티
     * @throws IllegalArgumentException run 미존재 시
     */
    public WorkflowRunEntity cancelRun(UUID runId) {
        return cancelRun(runId, false);
    }

    /**
     * 워크플로우 run 중지. CR-116: {@code force=true} 면 협조적 표식에 더해 해당 run 이 띄운 CLI worker 를
     * 즉시 kill 하고 run 을 즉시 cancelled 로 종료한다(스텝 경계까지 기다리지 않음).
     *
     * <p>협조적 cancel(force=false)은 백그라운드 루프가 스텝 경계에서만 표식을 검사하므로, hang 한
     * CLI worker(예: CLI-INIT 미도달 600s 대기)를 기다리는 스텝 안에 막혀 있으면 즉효가 없다. force 는
     * {@link ActiveCliWorkerRegistry}로 worker(childSessionId)를 역추적해 직접 kill 하여 그 교착을 끊는다.
     */
    public WorkflowRunEntity cancelRun(UUID runId, boolean force) {
        WorkflowRunEntity run = workflowRunRepository.findById(runId)
                .orElseThrow(() -> new IllegalArgumentException("Workflow run not found: " + runId));

        String status = run.getStatus();
        if ("completed".equals(status) || "failed".equals(status) || "cancelled".equals(status)) {
            log.info("Cancel ignored for run '{}': already terminal (status={})", runId, status);
            return run;
        }

        if ("pending_approval".equals(status)) {
            // 대기 중인 승인 엔티티 정리
            pendingApprovalRepository.findByActionLogId(runId).stream()
                    .filter(a -> "pending".equals(a.getStatus()))
                    .forEach(a -> {
                        a.setStatus("cancelled");
                        a.setReason("workflow run cancelled");
                        a.setResolvedAt(OffsetDateTime.now());
                        pendingApprovalRepository.save(a);
                    });
            run.setStatus("cancelled");
            run.setCompletedAt(OffsetDateTime.now());
            workflowRunRepository.saveAndFlush(run);
            platformMetrics.recordWorkflowExecution("cancelled");
            if (eventPublisher != null) {
                eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "cancelled", runDurationMs(run));
            }
            log.info("Run '{}' cancelled immediately from pending_approval", runId);
            return run;
        }

        // running (또는 그 외 진행 상태) — 협조적 표식은 항상 세운다(백그라운드 루프 폴백 + 멀티노드 안전).
        requestCancel(runId);

        if (force) {
            return forceCancel(runId, run);
        }
        return run;
    }

    /**
     * CR-116, CR-216(BIZ-319): 강제 취소. 맨 위 run 잠금 안에서 다시 읽어 아직 끝나지 않았을 때만 취소됨을 쓰고
     * 강제 표식을 세운다. 처음 읽은 값으로 판단하면 그 사이 실행 스레드가 쓴 완료를 취소됨으로 덮는다.
     * 표식은 실행 스레드가 끝날 때 지운다. 그 전에 지우면 스레드가 돌던 단계를 이어 가고 끝에 완료로 덮는다.
     * CLI 일꾼은 표식을 세운 뒤에 닫아, 닫힌 요청의 실패가 돌아올 때 스레드가 이미 표식을 보게 한다.
     */
    private WorkflowRunEntity forceCancel(UUID runId, WorkflowRunEntity loaded) {
        String key = runId.toString();
        WorkflowRunEntity[] current = {loaded};
        boolean changed = cancelRegistry.locked(key, () -> {
            WorkflowRunEntity fresh = workflowRunRepository.findById(runId).orElse(loaded);
            current[0] = fresh;
            if (isTerminal(fresh.getStatus()) || "pending_approval".equals(fresh.getStatus())) return false;
            fresh.setStatus("cancelled");
            fresh.setCompletedAt(OffsetDateTime.now());
            current[0] = workflowRunRepository.saveAndFlush(fresh);
            cancelRegistry.markForceCancelled(key);
            return true;
        });
        WorkflowRunEntity run = current[0];
        if (!changed) {
            if (!cancelRegistry.isActive(key)) {
                clearCancel(key);
            }
            if ("pending_approval".equals(run.getStatus())) {
                // 첫 확인 뒤 승인 대기로 들어간 run 이다. 대기 중인 승인을 함께 닫는 그 길로 보낸다
                return cancelRun(runId, false);
            }
            log.info("Force cancel left run '{}' as is: already terminal (status={})", runId, run.getStatus());
            return run;
        }
        platformMetrics.recordWorkflowExecution("cancelled");
        if (eventPublisher != null) {
            eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "cancelled", runDurationMs(run));
        }
        killWorkersForRun(runId);
        for (String child : cancelRegistry.descendantsOf(key)) {
            killWorkersForRun(UUID.fromString(child));
        }
        // 이 서버에 실행 스레드가 없으면(재기동 뒤 남은 run) 표식을 지울 곳이 없다
        if (!cancelRegistry.isActive(key)) {
            clearCancel(key);
        }
        log.info("Run '{}' force-cancelled (CLI workers killed)", runId);
        return run;
    }

    private static boolean isTerminal(String status) {
        return "completed".equals(status) || "failed".equals(status) || "cancelled".equals(status);
    }

    /**
     * CR-216(BIZ-319): 실행 스레드가 run 기록을 저장하는 유일한 길. 강제 취소로 끝난 run 이면 쓰지 않고
     * {@link WorkflowRunCancelledException} 으로 물러난다. 강제 취소와 같은 잠금 안에서 보므로 그 쓰기를 덮지 않는다.
     */
    private void persistRun(WorkflowRunEntity run, boolean flush) {
        String key = run.getId().toString();
        cancelRegistry.locked(key, () -> {
            if (cancelRegistry.isForceCancelled(key)) {
                throw new WorkflowRunCancelledException(key);
            }
            return flush ? workflowRunRepository.saveAndFlush(run) : workflowRunRepository.save(run);
        });
    }

    /** CR-216: 강제 취소로 끝난 run 의 실패는 쓰지 않고 물러난다. 끝 상태와 끝 이벤트는 강제 취소가 이미 냈다. */
    private boolean stoppedByForceCancel(WorkflowRunEntity run, Exception e) {
        if (!(e instanceof WorkflowRunCancelledException) && !cancelRegistry.isForceCancelled(run.getId().toString())) {
            return false;
        }
        log.info("Run '{}': force-cancelled, run thread stops without writing ({})", run.getId(), e.getMessage());
        return true;
    }

    /** CR-216: 강제 취소로 끝난 run 이면 LLM 을 부르거나 다시 시도하기 전에 물러난다. */
    private void ensureNotForceCancelled(String runId) {
        if (runId != null && cancelRegistry.isForceCancelled(runId)) {
            throw new WorkflowRunCancelledException(runId);
        }
    }

    /**
     * CR-116: 해당 run 이 현재 띄운 CLI worker(AGENT_CALL)를 모두 kill 한다(best-effort).
     * {@link ActiveCliWorkerRegistry}에서 (childSessionId, connectionId)를 역추적하고, connectionId 의
     * 어댑터 {@code cleanupSession(childSessionId)}(=Runner cancel 신호, CR-114 와 동일 부품)으로 정리한다.
     * registry/adapterFactory 가 주입되지 않은 환경(일부 테스트)이면 무동작 — 협조적 표식만 남는다.
     */
    private void killWorkersForRun(UUID runId) {
        if (activeCliWorkerRegistry == null || connectionAdapterFactory == null) {
            log.warn("CR-116: force cancel 요청됐으나 worker registry/adapterFactory 미주입 — 협조적 표식만 적용 (run={})", runId);
            return;
        }
        var workers = activeCliWorkerRegistry.workersOf(runId.toString());
        // CR-116: registry 에 등록된 worker(AGENT_CALL + CR-121 LARGE_INPUT 청크)를 개별 kill.
        java.util.Set<String> connIds = new java.util.LinkedHashSet<>();
        for (var w : workers) {
            if (w.connectionId() == null || w.connectionId().isBlank()) continue;
            connIds.add(w.connectionId());
            try {
                connectionAdapterFactory.getAdapter(w.connectionId()).cleanupSession(w.childSessionId());
                log.info("CR-116: killed CLI worker run={} childSession={}", runId, w.childSessionId());
            } catch (Exception e) {
                log.warn("CR-116: worker kill 실패 run={} childSession={}: {}", runId, w.childSessionId(), e.getMessage());
            }
        }
        // CR-121: registry 에 안 잡힌 잔여(청크 등록/해제 타이밍 누락 등)까지 부모 runId 접두사로 일괄 회수.
        cleanupWorkersByPrefix(runId, connIds);
    }

    /**
     * CR-121: run 의 모든 CLI 워커를 부모 runId 접두사로 일괄 정리한다. LARGE_INPUT 은 청크/재시도마다
     * sessionId 가 {@code {runId}-li-...} 로 달라 pool 에 제각각 등록되므로, run 종료(취소/정상/실패) 시
     * 이 한 번의 prefix cancel 로 남은 워커를 모두 회수해 좀비 누수를 막는다. best-effort.
     *
     * @param knownConnIds 이미 알고 있는 connection(없으면 registry 에서 보강 시도)
     */
    private void cleanupWorkersByPrefix(UUID runId, java.util.Set<String> knownConnIds) {
        if (connectionAdapterFactory == null) return;
        java.util.Set<String> connIds = new java.util.LinkedHashSet<>(
                knownConnIds != null ? knownConnIds : java.util.Set.of());
        if (connIds.isEmpty() && activeCliWorkerRegistry != null) {
            for (var w : activeCliWorkerRegistry.workersOf(runId.toString())) {
                if (w.connectionId() != null && !w.connectionId().isBlank()) connIds.add(w.connectionId());
            }
        }
        for (String connId : connIds) {
            try {
                connectionAdapterFactory.getAdapter(connId).cleanupSessionsByPrefix(runId.toString());
            } catch (Exception e) {
                log.warn("CR-121: prefix cleanup 실패 run={} conn={}: {}", runId, connId, e.getMessage());
            }
        }
    }

    /** 실행 루프 체크포인트 — 이 run 에 중지 요청이 걸려 있는지. */
    private boolean isCancelRequested(String runId) {
        return cancelRegistry.isCancelRequested(runId);
    }

    /** run 종료 시 표식 정리(메모리 누수 방지). */
    private void clearCancel(String runId) {
        cancelRegistry.clear(runId);
    }

    /**
     * 중지 요청이 감지되었을 때 run 을 cancelled 로 종료한다.
     * 현재까지의 stepResults 를 보존하고 종료 이벤트를 발행한다.
     */
    private void finishCancelled(WorkflowRunEntity run, StepContext context) {
        if (cancelRegistry.isForceCancelled(run.getId().toString())) {
            // CR-216: 강제 취소가 이미 취소됨과 끝 이벤트를 냈다
            log.info("Run '{}': force-cancelled, stops at step boundary without writing", run.getId());
            return;
        }
        log.info("Run '{}': cancellation honored at step boundary", run.getId());
        // CR-121: 협조적 취소가 스텝 경계에서 honored 될 때, 그 사이 떠 있던 CLI 워커 잔여를 prefix 로 회수.
        cleanupWorkersByPrefix(run.getId(), null);
        run.setStatus("cancelled");
        run.setCompletedAt(OffsetDateTime.now());
        if (context != null) {
            run.setStepResults(new LinkedHashMap<>(context.stepResults()));
        }
        persistRun(run, true);
        platformMetrics.recordWorkflowExecution("cancelled");
        if (eventPublisher != null) {
            eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "cancelled", runDurationMs(run));
        }
    }

    // ─── 공개 API ─────────────────────────────────────────────────────────

    /**
     * 워크플로우 비동기 실행 시작. WorkflowRunEntity를 즉시 반환하고 백그라운드에서 DAG 실행.
     */
    public WorkflowRunEntity execute(String workflowId, Map<String, Object> input, String sessionId) {
        // BIZ-116: 크론, 원격 트리거처럼 컨트롤러를 거치지 않는 진입점도 여기서 삭제된 워크플로우를 막는다
        WorkflowEntity workflowEntity = workflowRepository.findByIdAndIsActiveTrue(workflowId)
                .orElseThrow(() -> new IllegalArgumentException("Workflow not found: " + workflowId));

        WorkflowRunEntity run = new WorkflowRunEntity();
        run.setWorkflowId(workflowId);
        run.setSessionId(resolveSessionId(sessionId));
        run.setStatus("running");
        Map<String, Object> effectiveInput = input != null ? input : Map.of();
        // CR-164 BIZ-130: 칸이 틀린 _dev_work_item 은 run 을 만들기 전에 막는다
        if (devWorkRunBinding != null) devWorkRunBinding.validate(effectiveInput);
        // CR-174 BIZ-143: 칸이 틀린 _callback 도 run 을 만들기 전에 막는다
        if (runCallback != null) runCallback.validate(effectiveInput);
        run.setInputData(effectiveInput);
        run.setStepResults(new LinkedHashMap<>());
        // 디버그: inputData 키 및 값 길이 로깅
        log.info("Workflow '{}' run started. inputData keys: {}, value lengths: {}",
                workflowId,
                effectiveInput.keySet(),
                effectiveInput.entrySet().stream()
                        .collect(java.util.stream.Collectors.toMap(
                                Map.Entry::getKey,
                                e -> e.getValue() != null ? String.valueOf(e.getValue()).length() : 0)));
        WorkflowRunEntity saved = workflowRunRepository.save(run);
        // CR-164 BIZ-130: 실행 스레드보다 먼저 남겨야 진행 중이 끝 상태 뒤에 오지 않는다
        if (devWorkRunBinding != null) devWorkRunBinding.onRunStarted(saved);

        // Virtual Thread에 TenantContext 전파
        String tenantId = TenantContext.getTenantId();
        String runIdForShutdown = saved.getId().toString();
        cancelRegistry.begin(runIdForShutdown);
        Thread.ofVirtual()
                .name("workflow-run-" + saved.getId())
                .start(() -> {
                    if (tenantId != null) TenantContext.setTenantId(tenantId);
                    try {
                        doExecuteAsync(workflowEntity, saved);
                    } finally {
                        // CR-050 PRD-309: 정상/예외 무관 CLI 워커 정리 (프로세스 누수 방지)
                        shutdownCliWorkers(runIdForShutdown);
                        clearCancel(runIdForShutdown); // 중지 표식 정리 (메모리 누수 방지)
                        TenantContext.clear();
                    }
                });

        return saved;
    }

    /** CR-218 BIZ-325: 공용 워크플로우를 바로 실행하거나 하위로 부를 때 실행 기록에 남기는 워크플로우 번호. */
    public static String platformWorkflowRunId(String platformWorkflowId) {
        return PLATFORM_WORKFLOW_ID_PREFIX + platformWorkflowId;
    }

    /**
     * 플랫폼 공용 워크플로우 실행.
     * Master DB의 PlatformWorkflowEntity를 사용하며, 실행 기록(WorkflowRunEntity)은 현재 테넌트 DB에 저장.
     */
    public WorkflowRunEntity executePlatform(PlatformWorkflowEntity platform,
                                              Map<String, Object> input, String sessionId) {
        // PlatformWorkflowEntity → WorkflowEntity로 변환 (기존 DAG 엔진 재사용)
        WorkflowEntity proxy = new WorkflowEntity();
        proxy.setId(platformWorkflowRunId(platform.getId()));
        proxy.setName(platform.getName());
        proxy.setSteps(platform.getSteps());
        proxy.setErrorHandling(platform.getErrorHandling());
        proxy.setOutputSchema(platform.getOutputSchema());
        proxy.setTriggerConfig(platform.getTriggerConfig() != null ? platform.getTriggerConfig() : Map.of());

        WorkflowRunEntity run = new WorkflowRunEntity();
        run.setWorkflowId(proxy.getId());
        run.setSessionId(resolveSessionId(sessionId));
        run.setStatus("running");
        if (runCallback != null) runCallback.validate(input != null ? input : Map.of());
        run.setInputData(input != null ? input : Map.of());
        run.setStepResults(new LinkedHashMap<>());
        WorkflowRunEntity saved = workflowRunRepository.save(run);

        String tenantId = TenantContext.hasTenant() ? TenantContext.getTenantId() : null;
        String runIdForShutdown = saved.getId().toString();
        cancelRegistry.begin(runIdForShutdown);
        Thread.ofVirtual()
                .name("platform-workflow-run-" + saved.getId())
                .start(() -> {
                    if (tenantId != null) TenantContext.setTenantId(tenantId);
                    try {
                        doExecuteAsync(proxy, saved);
                    } finally {
                        shutdownCliWorkers(runIdForShutdown);
                        clearCancel(runIdForShutdown); // 중지 표식 정리 (메모리 누수 방지)
                        TenantContext.clear();
                    }
                });

        return saved;
    }

    /**
     * HUMAN_INPUT 스텝에서 일시 중단된 실행을 승인/거부 후 재개.
     */
    public WorkflowRunEntity resume(UUID runId, boolean approved, String reason) {
        return resume(runId, approved, reason, null);
    }

    /**
     * CR-185 BIZ-245: 정한 사람(decidedBy)을 남긴다. 대기 줄은 pending 일 때만 바뀌는 한 번의 갱신으로 닫아,
     * 둘이 함께 정하면 하나만 지나고 늦은 쪽은 approval_closed 를 받는다.
     */
    public WorkflowRunEntity resume(UUID runId, boolean approved, String reason, String decidedBy) {
        return resume(runId, approved, reason, decidedBy, null);
    }

    /**
     * CR-265 BIZ-398: 판단값(values)이 있는 승인은 판단값과 사유를 단계 결과에 남겨 뒤 단계와 조건식이 참조한다.
     * 거절은 판단값과 관계없이 run 을 끝낸다.
     */
    public WorkflowRunEntity resume(UUID runId, boolean approved, String reason, String decidedBy,
                                    Map<String, Object> values) {
        WorkflowRunEntity run = workflowRunRepository.findById(runId)
                .orElseThrow(() -> new IllegalArgumentException("Workflow run not found: " + runId));

        if (!"pending_approval".equals(run.getStatus())) {
            throw new IllegalStateException("Workflow run is not pending approval: " + runId);
        }

        List<PendingApprovalEntity> waiting = pendingApprovalRepository.findByActionLogId(runId).stream()
                .filter(a -> WORKFLOW_APPROVAL_CHANNEL.equals(a.getApprovalChannel()))
                .toList();
        if (!waiting.isEmpty()) {
            int closed = pendingApprovalRepository.closeWorkflowIfPending(
                    runId, approved ? "approved" : "rejected", decidedBy, reason, OffsetDateTime.now());
            if (closed == 0) {
                String current = pendingApprovalRepository.findByActionLogId(runId).stream()
                        .filter(a -> WORKFLOW_APPROVAL_CHANNEL.equals(a.getApprovalChannel()))
                        .map(PendingApprovalEntity::getStatus).findFirst().orElse(null);
                throw new com.platform.orchestrator.approval.ApprovalDecisionException(
                        org.springframework.http.HttpStatus.CONFLICT, "approval_closed", current);
            }
        }

        if (!approved) {
            run.setStatus("failed");
            run.setError(WorkflowRunError.ofReason(Map.of(
                    "reason", "Human approval rejected",
                    "detail", reason != null ? reason : ""
            ), reason != null && !reason.isBlank() ? "Human approval rejected: " + reason : "Human approval rejected"));
            run.setCompletedAt(OffsetDateTime.now());
            WorkflowRunEntity rejected = workflowRunRepository.save(run);
            // CR-164: 거절도 run 의 끝이라 종료 신호를 받는 쪽(실행 구독, 개발 작업)이 알아야 한다
            if (eventPublisher != null) {
                eventPublisher.runCompleted(rejected.getId(), rejected.getParentRunId(), "failed", runDurationMs(rejected), rejected.getError());
            }
            return rejected;
        }

        // 승인 → HUMAN_INPUT 스텝 결과를 stepResults에 추가 후 재개
        String pausedAtStep = run.getCurrentStep();
        Map<String, Object> stepResults = new LinkedHashMap<>(
                run.getStepResults() != null ? run.getStepResults() : Map.of());
        if (pausedAtStep != null) {
            stepResults.put(pausedAtStep, approvedStepResult(reason, values));
        }
        run.setStepResults(stepResults);
        run.setStatus("running");
        workflowRunRepository.save(run);
        // CR-235 BIZ-353: 승인을 기다리는 동안 기록이 멈춰 있었다. 다른 서버의 감시기가 다시 도는 run 을 닫지 않게 지금 시각으로 쓴다
        workflowRunRepository.touchHeartbeat(List.of(run.getId()), OffsetDateTime.now());

        WorkflowEntity workflowEntity = workflowRepository.findById(run.getWorkflowId())
                .orElseThrow(() -> new IllegalStateException("Workflow not found: " + run.getWorkflowId()));

        // Virtual Thread에 TenantContext 전파
        String tenantId = TenantContext.getTenantId();
        String runIdForShutdown = run.getId().toString();
        cancelRegistry.begin(runIdForShutdown);
        Thread.ofVirtual()
                .name("workflow-resume-" + runId)
                .start(() -> {
                    if (tenantId != null) TenantContext.setTenantId(tenantId);
                    try {
                        doExecuteAsync(workflowEntity, run);
                    } finally {
                        shutdownCliWorkers(runIdForShutdown);
                        clearCancel(runIdForShutdown); // 중지 표식 정리 (메모리 누수 방지)
                        TenantContext.clear();
                    }
                });

        return run;
    }

    private static Map<String, Object> approvedStepResult(String reason, Map<String, Object> values) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "approved");
        result.put("approved_at", OffsetDateTime.now().toString());
        // 판단값 없는 승인의 결과 모양은 바꾸지 않는다
        if (values != null && !values.isEmpty()) {
            if (reason != null) result.put("reason", reason);
            result.put("structured_data", new LinkedHashMap<>(values));
        }
        return result;
    }

    /**
     * 스텝 ID로 단일 스텝을 실행. {@link com.platform.workflow.step.ParallelStepExecutor}에서 사용.
     */
    public Map<String, Object> executeStepById(String stepId, StepContext context) {
        WorkflowEntity workflowEntity = workflowRepository.findById(context.workflowId())
                .orElseThrow(() -> new IllegalStateException("Workflow not found: " + context.workflowId()));

        List<WorkflowStep> steps = parseSteps(workflowEntity);
        WorkflowStep step = steps.stream()
                .filter(s -> stepId.equals(s.id()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Step not found in workflow: " + stepId));

        // CR-147: 병렬 가지는 STEP_START 를 남기지 않지만 재시도가 같은 판을 쓰도록 여기서 고정한다.
        StepContext stepContext = stepSkills != null ? context.withSkillPins(stepSkills.pin(step)) : context;
        return executeWithRetry(step, stepContext, parseErrorHandling(workflowEntity));
    }

    /**
     * CR-065: SUB_WORKFLOW 스텝이 호출하는 자식 워크플로우 동기 실행 진입점.
     *
     * <p>{@link com.platform.workflow.step.SubWorkflowStepExecutor} 가
     * {@link org.springframework.context.ApplicationContext} 지연 로드로 호출한다
     * ({@link com.platform.workflow.step.ParallelStepExecutor} 와 동일한 순환의존 회피 패턴).
     *
     * <p>기존 인라인 실행(executor 안에서 서브스텝 순차 실행)을 자식
     * {@link WorkflowRunEntity} 별도 레코드로 승격한다. 자식 run 은
     * {@code parent_run_id} / {@code parent_step_id} 가 채워져 실존 트리로 저장되며,
     * 자식 전용 stepResults 기록 + STEP_START/END 이벤트(부모 runId 와 분리)가 발행된다.
     *
     * <p><b>동기</b> 실행이다 — 부모 스텝이 자식의 최종 output 을 받아 다음 스텝에 넘겨야
     * 하므로 VirtualThread 를 띄우지 않는다. 호출 스레드의 TenantContext 를 그대로 사용한다.
     *
     * <p><b>자식 HUMAN_INPUT 금지</b>: 동기 경로라 일시중단/재개가 불가능하므로 자식
     * 워크플로우에 HUMAN_INPUT 스텝이 있으면 즉시 거부한다.
     *
     * @param platform     실행할 플랫폼 공용 워크플로우 (active 검증은 호출부 책임)
     * @param subInput     변수치환 완료된 서브 워크플로우 입력
     * @param parentRunId  부모 run UUID
     * @param parentStepId 이 자식을 트리거한 부모 스텝 ID
     * @param sessionId    부모 run 의 sessionId (자식도 동일 세션 공유)
     * @return 자식 마지막 스텝 output + {@code sub_workflow_id}(기존 호환) + {@code sub_workflow_run_id}(신규 자식 UUID)
     */
    public Map<String, Object> executeSubWorkflowSync(PlatformWorkflowEntity platform,
                                                      Map<String, Object> subInput,
                                                      UUID parentRunId,
                                                      String parentStepId,
                                                      String sessionId) {
        String workflowId = platformWorkflowRunId(platform.getId());

        // PlatformWorkflowEntity → WorkflowEntity 프록시 (executePlatform 과 동일 변환)
        WorkflowEntity proxy = new WorkflowEntity();
        proxy.setId(workflowId);
        proxy.setName(platform.getName());
        proxy.setSteps(platform.getSteps());
        proxy.setErrorHandling(platform.getErrorHandling());
        proxy.setOutputSchema(platform.getOutputSchema());
        proxy.setTriggerConfig(platform.getTriggerConfig() != null ? platform.getTriggerConfig() : Map.of());

        List<WorkflowStep> steps = parseSteps(proxy);

        // 자식 run 레코드 생성 — parent_run_id / parent_step_id 채워 실존 트리로 저장
        WorkflowRunEntity child = new WorkflowRunEntity();
        child.setWorkflowId(workflowId);
        child.setSessionId(resolveSessionId(sessionId));
        child.setStatus("running");
        child.setInputData(subInput != null ? subInput : Map.of());
        child.setStepResults(new LinkedHashMap<>());
        child.setParentRunId(parentRunId);
        child.setParentStepId(parentStepId);
        WorkflowRunEntity savedChild = workflowRunRepository.save(child);

        log.info("SUB_WORKFLOW child run '{}' created (parent={}, step={}, workflow={}, {} steps)",
                savedChild.getId(), parentRunId, parentStepId, workflowId, steps.size());

        // CR-216: 자식 단계도 부모의 강제 취소 표식과 잠금을 보게 잇는다
        String childKey = savedChild.getId().toString();
        cancelRegistry.linkChild(childKey, parentRunId.toString());
        try {
            return runLinkedChild(platform, proxy, steps, savedChild, parentRunId);
        } finally {
            cancelRegistry.unlinkChild(childKey);
        }
    }

    private Map<String, Object> runLinkedChild(PlatformWorkflowEntity platform, WorkflowEntity proxy,
                                               List<WorkflowStep> steps, WorkflowRunEntity savedChild,
                                               UUID parentRunId) {
        if (steps.isEmpty()) {
            savedChild.setStatus("completed");
            savedChild.setCompletedAt(OffsetDateTime.now());
            persistRun(savedChild, false);
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("output", "");
            empty.put("sub_workflow_id", platform.getId());
            empty.put("sub_workflow_run_id", savedChild.getId().toString());
            return empty;
        }

        // 자식에 HUMAN_INPUT 이 있으면 동기 경로상 처리 불가 → 거부 (자식 run 도 failed 로 마감)
        boolean hasHumanInput = steps.stream()
                .anyMatch(s -> s.type() == WorkflowStep.StepType.HUMAN_INPUT);
        if (hasHumanInput) {
            savedChild.setStatus("failed");
            savedChild.setError(WorkflowRunError.ofReason(Map.of("reason", "sub_workflow_human_input_unsupported"),
                    "Sub workflow contains a HUMAN_INPUT step, which synchronous child execution does not support"));
            savedChild.setCompletedAt(OffsetDateTime.now());
            persistRun(savedChild, true);
            throw new IllegalStateException(
                    "SUB_WORKFLOW '" + platform.getId()
                            + "' contains HUMAN_INPUT step which is not supported in synchronous child execution");
        }

        ErrorHandling errorHandling = parseErrorHandling(proxy);

        // CR-007: output_schema → 마지막 LLM_CALL 스텝 자동 주입 (부모 경로와 동일)
        if (proxy.getOutputSchema() != null && !proxy.getOutputSchema().isEmpty()) {
            injectOutputSchemaToLastLlmStep(steps, proxy.getOutputSchema());
        }

        try {
            Map<String, Object> lastResult = runChildSteps(savedChild, steps, errorHandling);

            savedChild.setStatus("completed");
            savedChild.setCompletedAt(OffsetDateTime.now());
            persistRun(savedChild, true);
            if (eventPublisher != null) {
                long durationMs = savedChild.getCompletedAt() != null && savedChild.getStartedAt() != null
                        ? savedChild.getCompletedAt().toInstant().toEpochMilli()
                                - savedChild.getStartedAt().toInstant().toEpochMilli()
                        : 0L;
                eventPublisher.runCompleted(savedChild.getId(), parentRunId, "completed", durationMs);
            }

            // 마지막 스텝 output + 기존 호환 필드 + 신규 자식 run id
            Map<String, Object> result = new LinkedHashMap<>(lastResult);
            result.put("sub_workflow_id", platform.getId());
            result.put("sub_workflow_run_id", savedChild.getId().toString());
            return result;

        } catch (Exception e) {
            if (e instanceof WorkflowRunCancelledException
                    || cancelRegistry.isForceCancelled(savedChild.getId().toString())) {
                // CR-216: 부모가 강제 취소됐다. 자식 기록은 실패가 아니라 취소됨으로 닫고 부모 스레드도 물러나게 한다
                closeChildCancelled(savedChild);
                throw e instanceof WorkflowRunCancelledException c ? c
                        : new WorkflowRunCancelledException(savedChild.getId().toString());
            }
            savedChild.setStatus("failed");
            savedChild.setError(WorkflowRunError.of(null, e));
            savedChild.setCompletedAt(OffsetDateTime.now());
            persistRun(savedChild, true);
            if (eventPublisher != null) {
                long durationMs = savedChild.getStartedAt() != null
                        ? System.currentTimeMillis() - savedChild.getStartedAt().toInstant().toEpochMilli() : 0L;
                eventPublisher.runCompleted(savedChild.getId(), parentRunId, "failed", durationMs, savedChild.getError());
            }
            // 부모 스텝 실패로 전파
            throw new RuntimeException(
                    "SUB_WORKFLOW child run '" + savedChild.getId() + "' failed: " + e.getMessage(), e);
        }
    }

    /** CR-216: 부모가 강제 취소된 자식 run 기록을 취소됨으로 닫는다. 이미 끝났으면 두지 않고 그대로 둔다. */
    private void closeChildCancelled(WorkflowRunEntity child) {
        WorkflowRunEntity closed = cancelRegistry.locked(child.getId().toString(), () -> {
            WorkflowRunEntity fresh = workflowRunRepository.findById(child.getId()).orElse(child);
            if (isTerminal(fresh.getStatus())) return null;
            fresh.setStatus("cancelled");
            fresh.setCompletedAt(OffsetDateTime.now());
            return workflowRunRepository.saveAndFlush(fresh);
        });
        if (closed == null) return;
        platformMetrics.recordWorkflowExecution("cancelled");
        if (eventPublisher != null) {
            eventPublisher.runCompleted(closed.getId(), closed.getParentRunId(), "cancelled", runDurationMs(closed));
        }
    }

    /**
     * CR-065: 자식 run 의 DAG 스텝을 동기 1-pass 실행한다.
     *
     * <p>{@link #doExecuteAsync} 의 핵심 루프(위상정렬 + 순차 + executeWithRetry +
     * CONDITION 분기 + STEP_START/END 이벤트)를 자식 run 컨텍스트에 적용한 동기 버전.
     * HUMAN_INPUT 은 호출부에서 사전 차단되므로 여기서는 다루지 않는다.
     *
     * @return 마지막으로 성공한 스텝의 결과 (없으면 {@code {"output":""}})
     */
    private Map<String, Object> runChildSteps(WorkflowRunEntity child, List<WorkflowStep> steps,
                                              ErrorHandling errorHandling) {
        Map<String, WorkflowStep> stepMap = steps.stream()
                .collect(Collectors.toMap(WorkflowStep::id, s -> s, (a, b) -> a, LinkedHashMap::new));

        StepContext context = new StepContext(
                child.getId().toString(),
                child.getWorkflowId(),
                child.getSessionId(),
                child.getInputData() != null ? child.getInputData() : Map.of(),
                new LinkedHashMap<>()).withWorkspacePath(
                        resolveWorkspacePath(child.getId().toString(), child.getSessionId()));

        List<WorkflowStep> sortedSteps = topologicalSort(steps);
        Set<String> skippedSteps = new HashSet<>();
        Map<String, Object> lastResult = Map.of("output", "");

        for (WorkflowStep step : sortedSteps) {
            if (skippedSteps.contains(step.id())) {
                log.debug("Child run '{}': skipping step '{}' (not on active path)", child.getId(), step.id());
                continue;
            }

            child.setCurrentStep(step.id());
            persistRun(child, false);

            long stepStart = System.currentTimeMillis();
            Instant startedAt = Instant.ofEpochMilli(stepStart);
            if (eventPublisher != null) {
                eventPublisher.stepRunning(child.getId(), child.getParentRunId(), step.id(), startedAt);
            }
            StepContext stepContext = startStep(child.getId(), step, context);

            Map<String, Object> result = executeWithRetry(step, stepContext, errorHandling);
            long stepEnd = System.currentTimeMillis();
            Instant completedAt = Instant.ofEpochMilli(stepEnd);

            Map<String, Object> enriched = new LinkedHashMap<>(result);
            enriched.put("_startedAt", startedAt.toString());
            enriched.put("_completedAt", completedAt.toString());
            enriched.put("_durationMs", stepEnd - stepStart);

            context = applyStepResult(step, context, enriched);
            lastResult = result;

            child.setStepResults(new LinkedHashMap<>(context.stepResults()));
            persistRun(child, false);

            if (eventPublisher != null) {
                Object subRef = step.type() == WorkflowStep.StepType.SUB_WORKFLOW
                        ? result.get("sub_workflow_id") : null;
                eventPublisher.stepCompleted(
                        child.getId(), child.getParentRunId(), step.id(),
                        startedAt, completedAt,
                        subRef != null ? subRef.toString() : null,
                        previewOutput(result));
            }
            if (eventRecorder != null) {
                eventRecorder.stepEnd(child.getId(), step.id(), stepEnd - stepStart, estimateResultSize(result), resultBody(result));
            }

            if (step.type() == WorkflowStep.StepType.CONDITION) {
                applyConditionSkips(step, result, stepMap, skippedSteps);
            }
        }

        return lastResult;
    }

    // ─── 내부 DAG 실행 ────────────────────────────────────────────────────

    private void doExecuteAsync(WorkflowEntity workflowEntity, WorkflowRunEntity run) {
        try {
            List<WorkflowStep> steps = parseSteps(workflowEntity);

            if (steps.isEmpty()) {
                log.warn("Workflow '{}' has no steps defined", workflowEntity.getId());
                run.setStatus("completed");
                run.setCompletedAt(OffsetDateTime.now());
                persistRun(run, false);
                // CR-164: 단계가 없어도 run 의 끝이다
                if (eventPublisher != null) {
                    eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "completed", runDurationMs(run));
                }
                return;
            }

            ErrorHandling errorHandling = parseErrorHandling(workflowEntity);

            // CR-007: output_schema가 있으면 마지막 LLM_CALL 스텝에 자동 주입
            if (workflowEntity.getOutputSchema() != null && !workflowEntity.getOutputSchema().isEmpty()) {
                injectOutputSchemaToLastLlmStep(steps, workflowEntity.getOutputSchema());
            }

            // CR-084 P3: graph_mode 분기. "cyclic" 명시 시에만 워크리스트 스케줄러.
            // null/"dag" 는 아래 기존 1-pass 로직 그대로 — 하위호환 절대 보장.
            if (isCyclicMode(workflowEntity)) {
                executeCyclic(workflowEntity, run, steps, errorHandling);
                return;
            }

            Map<String, WorkflowStep> stepMap = steps.stream()
                    .collect(Collectors.toMap(WorkflowStep::id, s -> s, (a, b) -> a, LinkedHashMap::new));

            // 저장된 stepResults로 컨텍스트 재구성 (HUMAN_INPUT 재개 시 이전 결과 유지)
            Map<String, Object> savedResults = run.getStepResults() != null
                    ? new LinkedHashMap<>(run.getStepResults()) : new LinkedHashMap<>();
            StepContext context = new StepContext(
                    run.getId().toString(),
                    workflowEntity.getId(),
                    run.getSessionId(),
                    run.getInputData() != null ? run.getInputData() : Map.of(),
                    savedResults
            ).withWorkspacePath(resolveWorkspacePath(run.getId().toString(), run.getSessionId()));

            List<WorkflowStep> sortedSteps = topologicalSort(steps);
            Set<String> skippedSteps = new HashSet<>();

            for (WorkflowStep step : sortedSteps) {
                // 이미 완료된 스텝 스킵 (재개 시). CONDITION이면 분기 재적용.
                if (context.stepResults().containsKey(step.id())) {
                    if (step.type() == WorkflowStep.StepType.CONDITION) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> prevResult = (Map<String, Object>) context.stepResults().get(step.id());
                        applyConditionSkips(step, prevResult, stepMap, skippedSteps);
                    }
                    continue;
                }

                if (skippedSteps.contains(step.id())) {
                    log.debug("Run '{}': skipping step '{}' (not on active path)", run.getId(), step.id());
                    continue;
                }

                // 협조적 중지 체크포인트 — 다음 스텝 실행 전에 중지 요청을 감지하면 cancelled 로 종료.
                if (isCancelRequested(run.getId().toString())) {
                    finishCancelled(run, context);
                    return;
                }

                // HUMAN_INPUT → PendingApproval 생성 후 실행 중단
                if (step.type() == WorkflowStep.StepType.HUMAN_INPUT) {
                    handleHumanInput(step, run, context);
                    return;
                }

                // 현재 스텝 DB 업데이트
                run.setCurrentStep(step.id());
                persistRun(run, false);
                log.debug("Run '{}': executing step '{}' (type={})", run.getId(), step.id(), step.type());

                try {
                    long stepStart = System.currentTimeMillis();
                    Instant startedAt = Instant.ofEpochMilli(stepStart);
                    // CR-058: 스텝 시작 이벤트.
                    if (eventPublisher != null) {
                        eventPublisher.stepRunning(run.getId(), run.getParentRunId(), step.id(), startedAt);
                    }
                    // CR-090: STEP_START, CR-147: 단계 지정 스킬 고정
                    StepContext stepContext = startStep(run.getId(), step, context);

                    Map<String, Object> result = executeWithRetry(step, stepContext, errorHandling);
                    long stepEnd = System.currentTimeMillis();
                    Instant completedAt = Instant.ofEpochMilli(stepEnd);

                    // 타이밍 메타데이터 추가
                    Map<String, Object> enriched = new LinkedHashMap<>(result);
                    enriched.put("_startedAt", startedAt.toString());
                    enriched.put("_completedAt", completedAt.toString());
                    enriched.put("_durationMs", stepEnd - stepStart);

                    context = applyStepResult(step, context, enriched);  // CR-085 P2: 채널 reducer

                    // 진행 상태 DB에 저장
                    run.setStepResults(new LinkedHashMap<>(context.stepResults()));
                    persistRun(run, false);

                    log.debug("Run '{}': step '{}' succeeded ({}ms)", run.getId(), step.id(), stepEnd - stepStart);

                    // CR-058: 스텝 완료 이벤트. subWorkflowId 는 SUB_WORKFLOW 스텝 결과에서 추출.
                    if (eventPublisher != null) {
                        Object subRef = step.type() == WorkflowStep.StepType.SUB_WORKFLOW
                                ? result.get("sub_workflow_id") : null;
                        eventPublisher.stepCompleted(
                                run.getId(), run.getParentRunId(), step.id(),
                                startedAt, completedAt,
                                subRef != null ? subRef.toString() : null,
                                previewOutput(result));
                    }
                    // CR-090: STEP_END / CR-102: 결과 본문
                    if (eventRecorder != null) {
                        eventRecorder.stepEnd(run.getId(), step.id(), stepEnd - stepStart, estimateResultSize(result), resultBody(result));
                    }

                    // CONDITION 분기 처리
                    if (step.type() == WorkflowStep.StepType.CONDITION) {
                        applyConditionSkips(step, result, stepMap, skippedSteps);
                    }

                } catch (Exception e) {
                    if (stoppedByForceCancel(run, e)) return;
                    log.error("Run '{}': step '{}' failed permanently: {}", run.getId(), step.id(), e.getMessage());
                    long failedAtMs = System.currentTimeMillis();
                    run.setStatus("failed");
                    run.setError(WorkflowRunError.of(step.id(), e));
                    run.setCompletedAt(OffsetDateTime.now());
                    persistRun(run, true);
                    platformMetrics.recordWorkflowExecution("failed");
                    // CR-058: 스텝 실패 + 런 종료 이벤트.
                    if (eventPublisher != null) {
                        eventPublisher.stepFailed(run.getId(), run.getParentRunId(), step.id(),
                                null, Instant.ofEpochMilli(failedAtMs), e.getMessage());
                        long durationMs = run.getStartedAt() != null
                                ? failedAtMs - run.getStartedAt().toInstant().toEpochMilli() : 0L;
                        eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "failed", durationMs, run.getError());
                    }
                    // CR-090: STEP_FAILED (attempts 는 executeWithRetry 안 retry 횟수 반영 — 메시지 파싱 대신 errorHandling.retryMaxAttempts+1 상한으로 근사)
                    if (eventRecorder != null) {
                        eventRecorder.stepFailed(run.getId(), step.id(),
                                run.getStartedAt() != null
                                        ? failedAtMs - run.getStartedAt().toInstant().toEpochMilli() : 0L,
                                e.getMessage(),
                                errorHandling.retryMaxAttempts() + 1);
                    }
                    return;
                }
            }

            // 모든 스텝 완료
            run.setStatus("completed");
            run.setCompletedAt(OffsetDateTime.now());
            run.setStepResults(new LinkedHashMap<>(context.stepResults()));
            persistRun(run, true);
            platformMetrics.recordWorkflowExecution("completed");
            // CR-058: 런 종료 이벤트.
            if (eventPublisher != null) {
                long durationMs = run.getCompletedAt() != null && run.getStartedAt() != null
                        ? run.getCompletedAt().toInstant().toEpochMilli() - run.getStartedAt().toInstant().toEpochMilli()
                        : 0L;
                eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "completed", durationMs);
            }
            log.info("Run '{}' (workflow='{}') completed: {} step results",
                    run.getId(), workflowEntity.getId(), context.stepResults().size());

        } catch (Exception e) {
            if (stoppedByForceCancel(run, e)) return;
            log.error("Run '{}' encountered unexpected error: {}", run.getId(), e.getMessage(), e);
            run.setStatus("failed");
            run.setError(WorkflowRunError.of(null, e));
            run.setCompletedAt(OffsetDateTime.now());
            persistRun(run, true);
            if (eventPublisher != null) {
                long durationMs = run.getCompletedAt() != null && run.getStartedAt() != null
                        ? run.getCompletedAt().toInstant().toEpochMilli() - run.getStartedAt().toInstant().toEpochMilli()
                        : 0L;
                eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "failed", durationMs, run.getError());
            }
        }
    }

    private void handleHumanInput(WorkflowStep step, WorkflowRunEntity run, StepContext context) {
        // CR-216: 강제 취소된 run 에 대기 승인을 만들지 않는다
        ensureNotForceCancelled(run.getId().toString());
        log.info("Run '{}': paused at HUMAN_INPUT step '{}'", run.getId(), step.id());

        String reason = humanInputReason(step);
        PendingApprovalEntity approval = new PendingApprovalEntity();
        approval.setActionLogId(run.getId());   // runId를 역참조 키로 사용
        approval.setPolicyId(step.id());         // 대기 중인 스텝 ID 기록
        approval.setApprovalChannel(WORKFLOW_APPROVAL_CHANNEL);
        // 구독 때 승인 대기를 다시 보낼 때 정의가 그 사이 바뀌어도 처음 물은 문구를 그대로 보이려고 같이 둔다
        approval.setRequestMessage(reason);

        List<String> approvers = List.of();
        if (step.config() != null && step.config().get("approvers") instanceof List<?> rawApprovers) {
            approvers = rawApprovers.stream().map(Object::toString).toList();
            approval.setApprovers(approvers);
        }

        if (step.timeoutMs() != null && step.timeoutMs() > 0) {
            approval.setTimeoutAt(OffsetDateTime.now().plusSeconds(step.timeoutMs() / 1000));
        }

        pendingApprovalRepository.save(approval);

        run.setCurrentStep(step.id());
        run.setStatus("pending_approval");
        run.setStepResults(new LinkedHashMap<>(context.stepResults()));
        persistRun(run, false);

        // CR-058: 위젯이 소비앱 결재 플로우를 트리거할 수 있도록 approval 이벤트 발행.
        if (eventPublisher != null) {
            eventPublisher.approvalRequired(
                    run.getId(), run.getParentRunId(), step.id(),
                    step.id(),  // policyId 대용 (HUMAN_INPUT 은 스텝 자체가 정책)
                    reason,
                    approvers,
                    approval.getTimeoutAt() != null ? approval.getTimeoutAt().toInstant() : null,
                    approval.getId());
        }
    }

    private static String humanInputReason(WorkflowStep step) {
        return step.config() != null && step.config().get("reason") instanceof String r ? r : null;
    }

    /**
     * 이 런에서 아직 정해지지 않은 HUMAN_INPUT 승인을 실시간 알림과 같은 모양으로 돌려준다.
     * 승인 대기에 들어간 뒤 구독한 화면은 그 알림을 받지 못했으므로 구독 응답이 이것으로 다시 보낸다.
     */
    public List<com.platform.workflow.event.WorkflowEvents.ApprovalRequired> pendingApprovalEvents(WorkflowRunEntity run) {
        return pendingApprovalRepository.findByActionLogId(run.getId()).stream()
                .filter(a -> WORKFLOW_APPROVAL_CHANNEL.equals(a.getApprovalChannel()))
                .filter(a -> APPROVAL_PENDING.equals(a.getStatus()))
                .map(a -> new com.platform.workflow.event.WorkflowEvents.ApprovalRequired(
                        run.getId(), run.getParentRunId(), a.getPolicyId(), a.getPolicyId(),
                        a.getRequestMessage(),
                        a.getApprovers() != null ? a.getApprovers() : List.of(),
                        a.getTimeoutAt() != null ? a.getTimeoutAt().toInstant() : null,
                        a.getId()))
                .toList();
    }

    /**
     * CR-058: 스텝 결과에서 위젯 표시용 미리보기만 추출 (outputPreview).
     * 큰 필드/내부 타이밍 메타는 제외하여 SSE payload 크기를 제한한다.
     */
    private Map<String, Object> previewOutput(Map<String, Object> result) {
        if (result == null || result.isEmpty()) return null;
        Map<String, Object> preview = new LinkedHashMap<>();
        int count = 0;
        for (Map.Entry<String, Object> e : result.entrySet()) {
            if (e.getKey().startsWith("_")) continue;        // 타이밍 메타 제외
            if (count++ >= 5) break;                          // 상위 5필드만
            Object v = e.getValue();
            if (v instanceof String s && s.length() > 200) {
                preview.put(e.getKey(), s.substring(0, 200) + "…");
            } else {
                preview.put(e.getKey(), v);
            }
        }
        return preview.isEmpty() ? null : preview;
    }

    /**
     * CR-085 P2: 스텝 결과를 컨텍스트에 병합하되 step.config 의 채널 reducer 를 적용.
     *
     * <p>{@code config.output_channel} 미지정 시 기존 {@link StepContext#withStepResult(String, Map)}
     * 와 100% 동일 동작 — DAG/cyclic 어느 경로든 reducer 미사용 워크플로우는 바이트 동일.
     */
    private StepContext applyStepResult(WorkflowStep step, StepContext context, Map<String, Object> enriched) {
        Map<String, Object> cfg = step.config();
        Object channel = cfg != null ? cfg.get("output_channel") : null;
        if (cfg == null || channel == null || channel.toString().isBlank()) {
            return context.withStepResult(step.id(), enriched);  // 기존 경로 — 동작 변화 0
        }
        Object reduce = cfg.get("reduce");
        return context.withStepResult(step.id(), enriched,
                channel.toString(), reduce != null ? reduce.toString() : "replace");
    }

    /**
     * CR-090: 스텝 결과의 대략적 크기 — payload 크기 미리보기용 메타.
     * 정확한 직렬화 비용 회피를 위해 String.valueOf 길이로 근사한다.
     */
    private int estimateResultSize(Map<String, Object> result) {
        if (result == null || result.isEmpty()) return 0;
        Object out = result.get("output");
        // 구조화 출력이면 output 이 빈 문자열 — resultBody 와 동일하게 result 전체 크기로 폴백 (0 chars 오표시 방지)
        if (out instanceof String s && !s.isBlank()) return s.length();
        return String.valueOf(result).length();
    }

    /**
     * CR-102: 단계 결과 본문 전문 — 품질 분석(단계 간 데이터 전달 검토)용. 절단 없음.
     * output 이 단일 String 이면 그대로(가독), 그 외엔 result 전체를 JSON 직렬화.
     */
    private String resultBody(Map<String, Object> result) {
        if (result == null || result.isEmpty()) return null;
        Object out = result.get("output");
        // 구조화 출력이면 output(textContent)이 빈 문자열 — result 전체 JSON 으로 폴백해야 정독 가능
        if (out instanceof String s && !s.isBlank()) return s;
        try {
            return objectMapper.writeValueAsString(result);
        } catch (Exception e) {
            return String.valueOf(result);
        }
    }

    /**
     * 호출부가 sessionId 를 null/blank 로 넘기면 workflow-run-{uuid} 로 자동 채운다.
     * 워크플로우 내부 스텝 중 일부(예: AGENT_CALL 의 SubagentRunEntity.parent_session_id NOT NULL)
     * 는 sessionId 가 null 이면 INSERT 자체가 거부된다. 호출부 부담을 줄이기 위해 엔진에서 안전망을 둔다.
     */
    private String resolveSessionId(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            return sessionId;
        }
        return "workflow-run-" + UUID.randomUUID();
    }

    /**
     * CR-107 후속: 워크플로우 run 의 격리 workspace 절대경로를 결정한다.
     * TOOL_CALL/AGENT_CALL 스텝이 이 경로를 ToolContext.workspacePath / ChatRequest.workingDirectory
     * 로 전파해, 한 run 의 download_file·file_write·서브에이전트가 모두 같은 디렉토리를 본다.
     *
     * <p>결정 우선순위:
     * <ol>
     *   <li>세션에 명시 workspaceRef 가 있으면(소비앱이 채팅 연동으로 지정) 그걸 사용 — 기존 동작 보존</li>
     *   <li>없으면 {@code {base}/{tenant}/runs/{runId}} 로 run 단위 격리 경로 생성</li>
     * </ol>
     *
     * <p>이게 없으면(이전 동작) workspacePath=null → WorkspaceResolver 가 {@code {base}/{tenant}/general}
     * 공유 폴백 → 모든 run 의 파일이 한 디렉토리에 누적되어 다른 공고 파일을 보던 버그.
     * base 미가용(WorkspaceProperties null)이면 null 반환 → 기존 폴백(하위호환).
     */
    String resolveWorkspacePath(String runId, String sessionId) {
        // 1) 세션 명시 ref 우선 (채팅 연동 워크플로우)
        if (sessionStore != null && sessionId != null && !sessionId.isBlank()) {
            try {
                String existing = sessionStore.getWorkspaceRef(sessionId);
                if (existing != null && !existing.isBlank()) {
                    return existing;
                }
            } catch (RuntimeException e) {
                log.debug("getWorkspaceRef failed for session {}: {}", sessionId, e.getMessage());
            }
        }
        // 2) run 단위 격리 경로 생성: {base}/{tenant}/runs/{runId}
        if (workspaceProperties == null || runId == null || runId.isBlank()) {
            return null; // 하위호환 폴백
        }
        String base = workspaceProperties.getBase();
        if (base == null || base.isBlank()) {
            return null;
        }
        String tenantId = com.platform.tenant.TenantContext.getTenantId();
        if (tenantId == null || tenantId.isBlank()) {
            tenantId = "default";
        }
        return java.nio.file.Path.of(base, tenantId, "runs", runId).toString();
    }

    /**
     * CR-147: STEP_START 를 남기고, 단계 지정 스킬을 판까지 고정한 문맥을 돌려준다(BIZ-121).
     * 돌려준 문맥은 그 단계 실행에만 넘기고 다음 단계로는 넘기지 않는다. 재시도는 같은 고정을 쓴다.
     * 고정에 실패해도 STEP_START 는 남기고 예외를 던져 단계 실패로 처리되게 한다.
     */
    StepContext startStep(UUID runId, WorkflowStep step, StepContext context) {
        com.platform.skill.StepSkillPins pins;
        try {
            pins = stepSkills != null ? stepSkills.pin(step) : null;
        } catch (RuntimeException e) {
            if (eventRecorder != null) {
                eventRecorder.stepStart(runId, step.id(), step.type().name());
            }
            throw e;
        }
        if (eventRecorder != null) {
            eventRecorder.stepStart(runId, step.id(), step.type().name(), pins != null ? pins.refs() : List.of());
        }
        return pins != null ? context.withSkillPins(pins) : context;
    }

    private Map<String, Object> executeWithRetry(WorkflowStep step, StepContext context, ErrorHandling errorHandling) {
        StepExecutor executor = executors.get(step.type());
        if (executor == null) {
            throw new IllegalStateException("No executor registered for step type: " + step.type());
        }

        int maxAttempts = Math.max(1, errorHandling.retryMaxAttempts() + 1);
        long delayMs = errorHandling.retryDelayMs();
        Exception lastException = null;
        // CR-106: 다음 attempt 에 직전 실패 메시지를 전달 — AgentCallStepExecutor 가 turn timeout 류 판정에 사용.
        StepContext attemptContext = context;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            // CR-216(BIZ-319): 강제 취소된 run 은 단계를 띄우지도, 실패 뒤 다시 시도하지도 않는다
            ensureNotForceCancelled(context.workflowRunId());
            try {
                return executor.execute(step, attemptContext);
            } catch (Exception e) {
                if (e instanceof WorkflowRunCancelledException c) throw c;
                ensureNotForceCancelled(context.workflowRunId());
                lastException = e;
                // CR-106: 다음 attempt 컨텍스트에 직전 실패 메시지 주입 (timeout 류 이어하기 판정용).
                attemptContext = context.withRetryFailure(e.getMessage());
                if (attempt < maxAttempts) {
                    log.warn("Step '{}' attempt {}/{} failed: {}. Retrying in {}ms...",
                            step.id(), attempt, maxAttempts, e.getMessage(), delayMs);
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new RuntimeException("Interrupted during retry wait for step: " + step.id(), ie);
                    }
                }
            }
        }

        throw new RuntimeException(
                "Step '" + step.id() + "' failed after " + maxAttempts + " attempt(s): " + lastException.getMessage(),
                lastException);
    }

    // ─── CR-084 P3: Cyclic 워크리스트 스케줄러 ────────────────────────────

    /** 그래프 레벨 무한루프 방어 — run 당 총 스텝 실행 절대 상한 (config override 불가). */
    static final int STEP_BUDGET_CEILING = 200;
    /** config.max_total_steps 미지정 시 기본값. */
    static final int STEP_BUDGET_DEFAULT = 50;

    boolean isCyclicMode(WorkflowEntity entity) {
        return GraphMode.parse(entity.getGraphMode()) == GraphMode.CYCLIC;
    }

    /**
     * CR-084 P3: graph_mode=cyclic 워크플로우 실행기.
     *
     * <p>기존 DAG 1-pass(doExecuteAsync 본문)와 완전 분리된 별도 경로다. 위상정렬 대신
     * 워크리스트(worklist)로 노드를 하나씩 실행하며, 각 노드 실행 후 "다음 노드"를
     * 결정해 worklist 에 push 한다. 같은 노드가 여러 번 실행될 수 있어 임의 cycle 지원.
     *
     * <p>다음 노드 결정 규칙:
     * <ul>
     *   <li>CONDITION / ROUTER → 실행 결과의 {@code next_step} (N-way 분기)</li>
     *   <li>그 외 스텝 → {@code onSuccess} (WorkflowStep 기존 필드를 그래프 엣지로 재사용)</li>
     *   <li>다음 노드가 없거나 "__end__" → 해당 경로 종료</li>
     * </ul>
     *
     * <p>무한루프 방어: run 당 총 스텝 실행 횟수가 budget 초과 시 failed
     * ({@code error.reason=step_budget_exceeded}). budget = config.max_total_steps
     * (기본 {@value #STEP_BUDGET_DEFAULT}, 절대 상한 {@value #STEP_BUDGET_CEILING}).
     * EVALUATOR_LOOP 의 MAX_ITERATIONS_CEILING 과는 독립된 그래프 레벨 방어선.
     *
     * <p><b>P3 범위 한정</b>: HUMAN_INPUT 일시중단 후 재개(resume) 시 worklist 복원은
     * P4 범위. P3 의 cyclic 워크플로우가 HUMAN_INPUT 을 만나면 일시중단까지만 동작하고
     * resume 은 P4 까지 미지원(주석으로 명시).
     */
    private void executeCyclic(WorkflowEntity workflowEntity, WorkflowRunEntity run,
                               List<WorkflowStep> steps, ErrorHandling errorHandling) {
        try {
            Map<String, WorkflowStep> stepMap = steps.stream()
                    .collect(Collectors.toMap(WorkflowStep::id, s -> s, (a, b) -> a, LinkedHashMap::new));

            int budget = resolveStepBudget(workflowEntity);

            Map<String, Object> savedResults = run.getStepResults() != null
                    ? new LinkedHashMap<>(run.getStepResults()) : new LinkedHashMap<>();
            StepContext context = new StepContext(
                    run.getId().toString(),
                    workflowEntity.getId(),
                    run.getSessionId(),
                    run.getInputData() != null ? run.getInputData() : Map.of(),
                    savedResults).withWorkspacePath(resolveWorkspacePath(run.getId().toString(), run.getSessionId()));

            Deque<String> worklist = new ArrayDeque<>();
            int executed;
            // CR-265 BIZ-399: 방금 승인받아 재개한 단계. 한 번 지나가면 비워 다시 도달했을 때 새로 묻는다
            String approvedStepId = null;

            // CR-084 P4: HUMAN_INPUT 중단 후 재개 — pending_worklist 복원 (처음부터 다시 돌지 않음).
            Map<String, Object> pending = run.getPendingWorklist();
            if (pending != null && pending.get("worklist") instanceof List<?> savedList) {
                for (Object n : savedList) worklist.add(String.valueOf(n));
                approvedStepId = worklist.peek();
                Object ex = pending.get("executed");
                executed = ex instanceof Number num ? num.intValue() : 0;
                run.setPendingWorklist(null); // 복원 후 소거 (재중단 시 새로 저장)
                log.info("Cyclic run '{}': resumed from pending_worklist (worklist={}, executed={})",
                        run.getId(), worklist, executed);
            } else {
                // 신규 실행 — 시작 노드: 명시 entry_step → dependsOn 없는 첫 스텝 → steps[0]
                String entry = resolveEntryStep(workflowEntity, steps);
                if (entry == null) {
                    log.warn("Cyclic run '{}': no entry step resolvable", run.getId());
                    completeRun(run, context, "completed");
                    return;
                }
                worklist.add(entry);
                executed = 0;
            }

            // CR-084 P4: stepId 별 cyclic 실행 회차 (이벤트 iterationIndex 용).
            Map<String, Integer> iterationCounts = new HashMap<>();

            while (!worklist.isEmpty()) {
                String stepId = worklist.poll();
                if ("__end__".equals(stepId)) break;

                // 협조적 중지 체크포인트 (cyclic) — 다음 노드 실행 전 감지.
                if (isCancelRequested(run.getId().toString())) {
                    finishCancelled(run, context);
                    return;
                }

                WorkflowStep step = stepMap.get(stepId);
                if (step == null) {
                    log.warn("Cyclic run '{}': step '{}' not found, ending path", run.getId(), stepId);
                    continue;
                }

                // 글로벌 step budget — 무한루프 방어
                if (executed >= budget) {
                    log.warn("Cyclic run '{}': step budget {} exceeded at step '{}'",
                            run.getId(), budget, stepId);
                    run.setStatus("failed");
                    run.setError(WorkflowRunError.ofReason(Map.of(
                            "reason", "step_budget_exceeded",
                            "budget", budget,
                            "lastStep", stepId), "Step budget " + budget + " exceeded at step '" + stepId + "'"));
                    run.setCompletedAt(OffsetDateTime.now());
                    persistRun(run, true);
                    platformMetrics.recordWorkflowExecution("failed");
                    if (eventPublisher != null) {
                        long d = runDurationMs(run);
                        eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "failed", d, run.getError());
                    }
                    // CR-090: STEP_FAILED (cyclic step budget)
                    if (eventRecorder != null) {
                        eventRecorder.stepFailed(run.getId(), stepId, runDurationMs(run),
                                "step_budget_exceeded (budget=" + budget + ")", 0);
                    }
                    return;
                }

                // CR-084 P4: 재개 직후 — 이 HUMAN_INPUT 은 resume() 이 이미 승인 결과를
                // stepResults 에 기록했으므로 재중단하지 않고 다음 노드로 진행.
                if (step.type() == WorkflowStep.StepType.HUMAN_INPUT
                        && step.id().equals(approvedStepId)
                        && context.stepResults().containsKey(step.id())) {
                    approvedStepId = null;
                    String next = resolveNextStep(step, asMap(context.stepResults().get(step.id())));
                    if (next != null && !next.isBlank()) worklist.add(next);
                    continue;
                }

                // HUMAN_INPUT — CR-084 P4: worklist+executed 보존 후 일시중단.
                // 재개 시 이 HUMAN_INPUT 스텝부터 이어가도록 맨 앞에 자신을 다시 넣어 저장.
                if (step.type() == WorkflowStep.StepType.HUMAN_INPUT) {
                    log.info("Cyclic run '{}': HUMAN_INPUT at '{}' — pause, persisting worklist",
                            run.getId(), step.id());
                    List<String> remaining = new ArrayList<>();
                    remaining.add(step.id());            // 재개 시 이 스텝부터 (handleHumanInput 결과는 resume 이 stepResults 에 기록)
                    remaining.addAll(worklist);          // 아직 미실행 후속 노드들
                    Map<String, Object> snapshot = new LinkedHashMap<>();
                    snapshot.put("worklist", remaining);
                    snapshot.put("executed", executed);
                    run.setPendingWorklist(snapshot);
                    handleHumanInput(step, run, context); // 내부 save 가 pendingWorklist 포함하여 영속
                    return;
                }

                run.setCurrentStep(step.id());
                persistRun(run, false);

                // CR-084 P4: 같은 stepId 의 cyclic 회차 (0-based). DAG 경로는 이 코드 미경유.
                int iterationIndex = iterationCounts.merge(step.id(), 1, Integer::sum) - 1;

                long stepStart = System.currentTimeMillis();
                Instant startedAt = Instant.ofEpochMilli(stepStart);
                if (eventPublisher != null) {
                    eventPublisher.stepRunning(run.getId(), run.getParentRunId(), step.id(),
                            startedAt, iterationIndex);
                }
                Map<String, Object> result;
                try {
                    // CR-090: STEP_START (cyclic), CR-147: 고정 실패도 아래에서 단계 실패로 처리한다
                    StepContext stepContext = startStep(run.getId(), step, context);
                    result = executeWithRetry(step, stepContext, errorHandling);
                } catch (Exception e) {
                    if (stoppedByForceCancel(run, e)) return;
                    log.error("Cyclic run '{}': step '{}' failed: {}", run.getId(), step.id(), e.getMessage());
                    long failedAtMs = System.currentTimeMillis();
                    run.setStatus("failed");
                    run.setError(WorkflowRunError.of(step.id(), e));
                    run.setCompletedAt(OffsetDateTime.now());
                    persistRun(run, true);
                    platformMetrics.recordWorkflowExecution("failed");
                    if (eventPublisher != null) {
                        eventPublisher.stepFailed(run.getId(), run.getParentRunId(), step.id(),
                                null, Instant.ofEpochMilli(failedAtMs), e.getMessage());
                        eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "failed", runDurationMs(run), run.getError());
                    }
                    // CR-090: STEP_FAILED (cyclic)
                    if (eventRecorder != null) {
                        eventRecorder.stepFailed(run.getId(), step.id(),
                                failedAtMs - stepStart, e.getMessage(), errorHandling.retryMaxAttempts() + 1);
                    }
                    return;
                }
                long stepEnd = System.currentTimeMillis();
                Instant completedAt = Instant.ofEpochMilli(stepEnd);
                executed++;

                Map<String, Object> enriched = new LinkedHashMap<>(result);
                enriched.put("_startedAt", startedAt.toString());
                enriched.put("_completedAt", completedAt.toString());
                enriched.put("_durationMs", stepEnd - stepStart);
                context = applyStepResult(step, context, enriched);  // CR-085 P2: 채널 reducer
                run.setStepResults(new LinkedHashMap<>(context.stepResults()));
                persistRun(run, false);

                if (eventPublisher != null) {
                    Object subRef = step.type() == WorkflowStep.StepType.SUB_WORKFLOW
                            ? result.get("sub_workflow_id") : null;
                    eventPublisher.stepCompleted(run.getId(), run.getParentRunId(), step.id(),
                            startedAt, completedAt,
                            subRef != null ? subRef.toString() : null,
                            previewOutput(result), iterationIndex);
                }
                // CR-090: STEP_END (cyclic) / CR-102: 결과 본문
                if (eventRecorder != null) {
                    eventRecorder.stepEnd(run.getId(), step.id(), stepEnd - stepStart, estimateResultSize(result), resultBody(result));
                }

                // 다음 노드 결정 → worklist push
                String next = resolveNextStep(step, result);
                if (next != null && !next.isBlank()) {
                    worklist.add(next);
                }
                // next 없음 + worklist 비었으면 루프 자연 종료
            }

            completeRun(run, context, "completed");

        } catch (Exception e) {
            if (stoppedByForceCancel(run, e)) return;
            log.error("Cyclic run '{}' unexpected error: {}", run.getId(), e.getMessage(), e);
            run.setStatus("failed");
            run.setError(WorkflowRunError.of(null, e));
            run.setCompletedAt(OffsetDateTime.now());
            persistRun(run, true);
            if (eventPublisher != null) {
                eventPublisher.runCompleted(run.getId(), run.getParentRunId(), "failed", runDurationMs(run), run.getError());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    /** CONDITION/ROUTER 는 next_step, 그 외는 onSuccess 를 그래프 엣지로 사용. */
    String resolveNextStep(WorkflowStep step, Map<String, Object> result) {
        if (step.type() == WorkflowStep.StepType.CONDITION
                || step.type() == WorkflowStep.StepType.ROUTER) {
            Object ns = result.get("next_step");
            return ns instanceof String s ? s : null;
        }
        return step.onSuccess();
    }

    String resolveEntryStep(WorkflowEntity entity, List<WorkflowStep> steps) {
        Object explicit = entity.getTriggerConfig() != null
                ? entity.getTriggerConfig().get("entry_step") : null;
        if (explicit instanceof String s && !s.isBlank()) return s;
        for (WorkflowStep st : steps) {
            if (st.dependsOn() == null || st.dependsOn().isEmpty()) return st.id();
        }
        return steps.isEmpty() ? null : steps.get(0).id();
    }

    int resolveStepBudget(WorkflowEntity entity) {
        // 워크플로우 errorHandling 옆 graph 설정이 아닌, steps 와 무관한 워크플로우 레벨 설정.
        // triggerConfig 내 max_total_steps 키로 override (없으면 기본). 절대 상한으로 clamp.
        Object v = entity.getTriggerConfig() != null
                ? entity.getTriggerConfig().get("max_total_steps") : null;
        int budget = STEP_BUDGET_DEFAULT;
        if (v instanceof Number n) budget = n.intValue();
        if (budget < 1) budget = STEP_BUDGET_DEFAULT;
        return Math.min(budget, STEP_BUDGET_CEILING);
    }

    private long runDurationMs(WorkflowRunEntity run) {
        if (run.getCompletedAt() == null || run.getStartedAt() == null) return 0L;
        return run.getCompletedAt().toInstant().toEpochMilli()
                - run.getStartedAt().toInstant().toEpochMilli();
    }

    private void completeRun(WorkflowRunEntity run, StepContext context, String status) {
        run.setStatus(status);
        run.setCompletedAt(OffsetDateTime.now());
        run.setStepResults(new LinkedHashMap<>(context.stepResults()));
        persistRun(run, true);
        platformMetrics.recordWorkflowExecution(status);
        if (eventPublisher != null) {
            eventPublisher.runCompleted(run.getId(), run.getParentRunId(), status, runDurationMs(run), run.getError());
        }
        log.info("Cyclic run '{}' completed: {} step results", run.getId(), context.stepResults().size());
    }

    /**
     * CONDITION 스텝 결과에 따라 선택되지 않은 분기와 그 하위 스텝을 스킵 목록에 추가.
     */
    private void applyConditionSkips(WorkflowStep conditionStep, Map<String, Object> result,
                                      Map<String, WorkflowStep> stepMap, Set<String> skippedSteps) {
        if (result == null || conditionStep.config() == null) return;

        String nextStep = result.get("next_step") instanceof String s ? s : null;
        String trueStep = conditionStep.config().get("true_step") instanceof String s ? s : null;
        String falseStep = conditionStep.config().get("false_step") instanceof String s ? s : null;

        if (nextStep == null) return;

        if (nextStep.equals(trueStep) && falseStep != null) {
            cascadeSkip(falseStep, stepMap, skippedSteps);
        } else if (nextStep.equals(falseStep) && trueStep != null) {
            cascadeSkip(trueStep, stepMap, skippedSteps);
        }
    }

    /**
     * 지정 스텝과 그 하위 스텝을 재귀적으로 스킵. 다른 활성 경로에서도 의존하는 스텝은 스킵하지 않음.
     */
    private void cascadeSkip(String stepId, Map<String, WorkflowStep> stepMap, Set<String> skipped) {
        if (skipped.contains(stepId) || !stepMap.containsKey(stepId)) return;
        skipped.add(stepId);

        for (WorkflowStep candidate : stepMap.values()) {
            if (candidate.dependsOn() == null || skipped.contains(candidate.id())) continue;
            if (!candidate.dependsOn().contains(stepId)) continue;

            // 모든 의존 스텝이 스킵 목록에 있을 때만 캐스케이드
            boolean allDepsSkipped = candidate.dependsOn().stream()
                    .allMatch(dep -> skipped.contains(dep) || !stepMap.containsKey(dep));
            if (allDepsSkipped) {
                cascadeSkip(candidate.id(), stepMap, skipped);
            }
        }
    }

    /**
     * CR-007: output_schema를 마지막 LLM_CALL 스텝의 config에 response_schema로 주입.
     * steps 리스트는 mutable이어야 함.
     */
    private void injectOutputSchemaToLastLlmStep(List<WorkflowStep> steps, Map<String, Object> outputSchema) {
        // 마지막 LLM_CALL 스텝 찾기 (역순 탐색)
        for (int i = steps.size() - 1; i >= 0; i--) {
            WorkflowStep step = steps.get(i);
            if (step.type() == WorkflowStep.StepType.LLM_CALL) {
                // 이미 response_schema가 있으면 스킵
                if (step.config() != null && step.config().containsKey("response_schema")) {
                    return;
                }
                // config에 response_schema 주입 (새 WorkflowStep으로 교체)
                Map<String, Object> newConfig = new HashMap<>(step.config() != null ? step.config() : Map.of());
                newConfig.put("response_schema", outputSchema);
                steps.set(i, new WorkflowStep(
                        step.id(), step.name(), step.type(), newConfig,
                        step.dependsOn(), step.onSuccess(), step.onFailure(), step.timeoutMs()));
                log.debug("Injected output_schema into last LLM_CALL step '{}'", step.id());
                return;
            }
        }
    }

    // ─── 파싱 헬퍼 ────────────────────────────────────────────────────────

    private List<WorkflowStep> parseSteps(WorkflowEntity entity) {
        List<Map<String, Object>> rawSteps = entity.getSteps();
        if (rawSteps == null || rawSteps.isEmpty()) return List.of();
        return rawSteps.stream()
                .map(raw -> objectMapper.convertValue(raw, WorkflowStep.class))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private ErrorHandling parseErrorHandling(WorkflowEntity entity) {
        Map<String, Object> raw = entity.getErrorHandling();
        if (raw != null && !ErrorHandling.KEYS.containsAll(raw.keySet())) {
            log.warn("Workflow '{}' errorHandling has unknown fields, ignored: {}", entity.getId(), raw.keySet());
        }
        return ErrorHandling.from(raw);
    }

    // ─── 위상 정렬 (Kahn's Algorithm) ─────────────────────────────────────

    private List<WorkflowStep> topologicalSort(List<WorkflowStep> steps) {
        Map<String, WorkflowStep> stepById = new LinkedHashMap<>();
        Map<String, Integer> inDegree = new LinkedHashMap<>();
        Map<String, List<String>> dependents = new HashMap<>();

        for (WorkflowStep step : steps) {
            stepById.put(step.id(), step);
            inDegree.putIfAbsent(step.id(), 0);
        }

        for (WorkflowStep step : steps) {
            if (step.dependsOn() != null) {
                for (String dep : step.dependsOn()) {
                    inDegree.merge(step.id(), 1, Integer::sum);
                    dependents.computeIfAbsent(dep, k -> new ArrayList<>()).add(step.id());
                }
            }
        }

        Queue<String> queue = new LinkedList<>();
        inDegree.forEach((id, degree) -> {
            if (degree == 0) queue.add(id);
        });

        List<WorkflowStep> sorted = new ArrayList<>(steps.size());
        while (!queue.isEmpty()) {
            String id = queue.poll();
            WorkflowStep step = stepById.get(id);
            if (step != null) sorted.add(step);
            for (String dependent : dependents.getOrDefault(id, List.of())) {
                if (inDegree.merge(dependent, -1, Integer::sum) == 0) {
                    queue.add(dependent);
                }
            }
        }

        if (sorted.size() != steps.size()) {
            log.warn("Topological sort incomplete ({}/{} steps) — possible cycle. Using original order.",
                    sorted.size(), steps.size());
            return new ArrayList<>(steps);
        }

        return sorted;
    }
}
