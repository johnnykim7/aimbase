package com.platform.agent;

import com.platform.domain.PlanEntity;
import com.platform.domain.SubagentRunEntity;
import com.platform.hook.HookDispatcher;
import com.platform.hook.HookEvent;
import com.platform.hook.HookInput;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.TokenUsage;
import com.platform.llm.model.UnifiedMessage;
import com.platform.orchestrator.ChatRequest;
import com.platform.orchestrator.ChatResponse;
import com.platform.orchestrator.OrchestratorEngine;
import com.platform.orchestrator.stream.StreamEvent;
import com.platform.repository.SubagentRunRepository;
import com.platform.tool.ToolFilterContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * CR-030 PRD-207: 서브에이전트 생성 및 실행.
 *
 * - 포그라운드: CompletableFuture.get(timeout) 동기 대기
 * - 백그라운드: Virtual Thread 비동기 실행 → DB 기록으로 결과 조회
 * - 훅 연동: SUBAGENT_START / SUBAGENT_STOP 이벤트 발행
 */
@Component
public class SubagentRunner {

    private static final Logger log = LoggerFactory.getLogger(SubagentRunner.class);

    /**
     * CR-053 Phase 2: 현재 스트리밍 컨텍스트의 StreamEvent 싱크.
     * ChatController.streamResponse()가 Virtual Thread 시작 시 set, 종료 시 clear.
     * 서브에이전트 실행 중 SubagentStart/Done 이벤트를 이 싱크로 발행.
     * null이면 비스트리밍 경로(REST /subagents 등)이므로 이벤트 발행을 생략.
     */
    private static final ThreadLocal<Consumer<StreamEvent>> STREAM_SINK = new ThreadLocal<>();

    public static void setStreamSink(Consumer<StreamEvent> sink) {
        STREAM_SINK.set(sink);
    }

    public static void clearStreamSink() {
        STREAM_SINK.remove();
    }

    private static void emit(StreamEvent event) {
        Consumer<StreamEvent> sink = STREAM_SINK.get();
        if (sink != null) {
            try {
                sink.accept(event);
            } catch (Exception e) {
                log.warn("Stream sink emit failed: {}", event.getClass().getSimpleName(), e);
            }
        }
    }

    /** CR-093 BIZ-109: 부모 chain 최대 깊이. 초과 시 즉시 FAILED. */
    static final int MAX_SUBAGENT_DEPTH = 3;

    private final OrchestratorEngine orchestratorEngine;
    private final SubagentRunRepository subagentRunRepository;
    private final WorktreeManager worktreeManager;
    private final HookDispatcher hookDispatcher;
    private final SubagentLifecycleManager lifecycleManager;
    private final AgentTypeRegistry agentTypeRegistry;
    private final PlanService planService;
    private final ConnectionAdapterFactory connectionAdapterFactory;
    /** CR-116: 강제 취소가 worker 를 역추적하도록 workflowRunId→childSessionId 매핑 등록. */
    private final ActiveCliWorkerRegistry activeCliWorkerRegistry;
    /** CR-161: AGENT_CALL config.connection_group_id 의 멤버 조회. */
    private final com.platform.llm.ConnectionGroupSelector connectionGroupSelector;

    public SubagentRunner(OrchestratorEngine orchestratorEngine,
                          SubagentRunRepository subagentRunRepository,
                          WorktreeManager worktreeManager,
                          HookDispatcher hookDispatcher,
                          SubagentLifecycleManager lifecycleManager,
                          AgentTypeRegistry agentTypeRegistry,
                          PlanService planService,
                          ConnectionAdapterFactory connectionAdapterFactory,
                          ActiveCliWorkerRegistry activeCliWorkerRegistry,
                          com.platform.llm.ConnectionGroupSelector connectionGroupSelector) {
        this.orchestratorEngine = orchestratorEngine;
        this.subagentRunRepository = subagentRunRepository;
        this.worktreeManager = worktreeManager;
        this.hookDispatcher = hookDispatcher;
        this.lifecycleManager = lifecycleManager;
        this.agentTypeRegistry = agentTypeRegistry;
        this.planService = planService;
        this.connectionAdapterFactory = connectionAdapterFactory;
        this.activeCliWorkerRegistry = activeCliWorkerRegistry;
        this.connectionGroupSelector = connectionGroupSelector;
    }

    /**
     * 서브에이전트 실행 (포그라운드/백그라운드 자동 분기).
     */
    public SubagentResult run(SubagentRequest request) {
        // CR-093 BIZ-109: 부모 chain 깊이 카운팅 + 차단.
        // 부모 세션 ID 로 부모 run 조회 → depth + 1. root 호출은 부모 run 없음(depth=0).
        // MAX_SUBAGENT_DEPTH 초과 시 즉시 FAILED 반환 — DB row 생성/훅 발행 모두 생략하여 자원 낭비 방지.
        int depth = resolveDepth(request.parentSessionId());
        if (depth > MAX_SUBAGENT_DEPTH) {
            log.warn("Subagent depth limit exceeded: parentSession={}, depth={} > max={}",
                    request.parentSessionId(), depth, MAX_SUBAGENT_DEPTH);
            String rejectedRunId = UUID.randomUUID().toString();
            return SubagentResult.failed(
                    rejectedRunId, "subagent-rejected-" + rejectedRunId,
                    "Subagent depth limit exceeded (BIZ-109): " + depth + " > " + MAX_SUBAGENT_DEPTH,
                    0L, OffsetDateTime.now());
        }

        String runId = UUID.randomUUID().toString();
        // CR-106: resumeSessionId 가 지정되면(워크플로우 AGENT_CALL timeout retry 멱등화) 그 값을
        // childSessionId 로 사용 → CLI run_id 동일 → Pool 이 살아있는 Worker 재사용 + --resume 이어하기.
        // 미지정(=메인 대화 서브에이전트 등)이면 기존대로 매 호출 새 세션(격리 보존).
        String childSessionId = (request.resumeSessionId() != null && !request.resumeSessionId().isBlank())
                ? request.resumeSessionId()
                : "subagent-" + UUID.randomUUID();

        // CR-116: 이 AGENT_CALL 의 worker 를 워크플로우 run 에 연결 — 강제 취소가 역추적해 kill 할 수 있도록.
        // (workflowRunId/connectionId 가 없는 비워크플로우 경로면 register 가 무동작)
        // CR-161: 그룹이면 자식 채팅이 멤버를 고르므로 멤버 전부로 등록한다. 없는 세션 정리는 실행기가 무시한다.
        List<String> workerConnIds = workerConnectionIds(request);
        if (workerConnIds.isEmpty()) {
            activeCliWorkerRegistry.register(request.workflowRunId(), childSessionId, null);
        }
        for (String connId : workerConnIds) {
            activeCliWorkerRegistry.register(request.workflowRunId(), childSessionId, connId);
        }

        // 1. Worktree 격리 설정
        WorktreeContext worktreeCtx = null;
        if (request.isolation() == SubagentRequest.IsolationMode.WORKTREE) {
            worktreeCtx = worktreeManager.create(runId);
        }

        // 2. 컨텍스트 생성
        SubagentContext context = new SubagentContext(
                runId, request.parentSessionId(), childSessionId,
                request, worktreeCtx);

        // 3. DB 기록 생성
        SubagentRunEntity entity = createRunEntity(request, runId, childSessionId, worktreeCtx);
        entity.setDepth(depth);
        subagentRunRepository.save(entity);

        // 4. 수명 주기 등록
        lifecycleManager.register(context);

        // 5. SUBAGENT_START 훅 발행
        dispatchHook(HookEvent.SUBAGENT_START, runId, childSessionId,
                request.parentSessionId(),
                Map.of("description", request.description(),
                        "isolation", request.isolation().name(),
                        "runInBackground", request.runInBackground()));

        // CR-053 Phase 3: 사용자 가시 텍스트 한 줄을 먼저 주입 — 챗 UI에서 "어떤 에이전트가 뭘 시작했는지" 바로 보임.
        String humanPreamble = buildPreamble(request);
        emit(new StreamEvent.TextDelta(humanPreamble));

        // CR-053 Phase 2: SSE SubagentStart 이벤트 발행 (스트리밍 컨텍스트에서만)
        emit(new StreamEvent.SubagentStart(runId, request.agentType().name(), request.description()));

        // 6. 실행 분기
        if (request.runInBackground()) {
            return runBackground(context, entity);
        } else {
            return runForeground(context, entity);
        }
    }

    /**
     * 특정 서브에이전트 실행 상태 조회.
     */
    public SubagentResult getStatus(String runId) {
        return subagentRunRepository.findById(UUID.fromString(runId))
                .map(this::toResult)
                .orElseThrow(() -> new IllegalArgumentException("Subagent run not found: " + runId));
    }

    /**
     * 부모 세션의 모든 서브에이전트 실행 목록.
     */
    public List<SubagentResult> listByParentSession(String parentSessionId) {
        return subagentRunRepository
                .findByParentSessionIdOrderByStartedAtDesc(parentSessionId)
                .stream()
                .map(this::toResult)
                .toList();
    }

    // ── 포그라운드 실행 (동기 대기) ──

    private SubagentResult runForeground(SubagentContext context, SubagentRunEntity entity) {
        // VT 는 부모 ThreadLocal 을 상속하지 않으므로 TenantContext / 스트림 싱크를 캡처해 자식 VT 안에서 재주입.
        // 누락 시 OrchestratorEngine → SessionStore → 잘못된 DataSource(=master) → conversation_sessions 없음 오류.
        String tenantId = com.platform.tenant.TenantContext.getTenantId();
        Consumer<StreamEvent> capturedSink = STREAM_SINK.get();
        CompletableFuture<SubagentResult> future = CompletableFuture.supplyAsync(() -> {
            if (tenantId != null) com.platform.tenant.TenantContext.setTenantId(tenantId);
            if (capturedSink != null) STREAM_SINK.set(capturedSink);
            try {
                return executeAgent(context);
            } finally {
                STREAM_SINK.remove();
                com.platform.tenant.TenantContext.clear();
            }
        }, java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor());

        try {
            SubagentResult result = future.get(context.getRequest().timeoutMs(), TimeUnit.MILLISECONDS);
            updateEntity(entity, result);
            dispatchStopHook(context, result);
            return result;
        } catch (java.util.concurrent.TimeoutException e) {
            future.cancel(true);
            SubagentResult result = SubagentResult.timeout(
                    context.getSubagentRunId(), context.getChildSessionId(),
                    context.getRequest().timeoutMs(), entity.getStartedAt());
            updateEntity(entity, result);
            cleanupWorktree(context);
            dispatchStopHook(context, result);
            return result;
        } catch (Exception e) {
            SubagentResult result = SubagentResult.failed(
                    context.getSubagentRunId(), context.getChildSessionId(),
                    e.getMessage(), System.currentTimeMillis() - entity.getStartedAt().toInstant().toEpochMilli(),
                    entity.getStartedAt());
            updateEntity(entity, result);
            cleanupWorktree(context);
            dispatchStopHook(context, result);
            return result;
        } finally {
            // CR-116: 모든 종료 경로(정상/timeout/실패)에서 worker 레지스트리 해제 — 누수 방지.
            activeCliWorkerRegistry.unregister(
                    context.getRequest().workflowRunId(), context.getChildSessionId());
        }
    }

    // ── 백그라운드 실행 (비동기) ──

    private SubagentResult runBackground(SubagentContext context, SubagentRunEntity entity) {
        // CR-053 Phase 2: 자식 VT는 부모의 ThreadLocal을 상속하지 않으므로 싱크/TenantContext 를 캡처해서 전달.
        Consumer<StreamEvent> capturedSink = STREAM_SINK.get();
        String tenantId = com.platform.tenant.TenantContext.getTenantId();
        Thread.ofVirtual().name("subagent-" + context.getSubagentRunId()).start(() -> {
            if (capturedSink != null) STREAM_SINK.set(capturedSink);
            if (tenantId != null) com.platform.tenant.TenantContext.setTenantId(tenantId);
            try {
                SubagentResult result = executeAgent(context);
                updateEntity(entity, result);
                dispatchStopHook(context, result);
            } catch (Exception e) {
                log.error("Background subagent failed: runId={}", context.getSubagentRunId(), e);
                SubagentResult result = SubagentResult.failed(
                        context.getSubagentRunId(), context.getChildSessionId(),
                        e.getMessage(),
                        System.currentTimeMillis() - entity.getStartedAt().toInstant().toEpochMilli(),
                        entity.getStartedAt());
                updateEntity(entity, result);
                cleanupWorktree(context);
                dispatchStopHook(context, result);
            } finally {
                STREAM_SINK.remove();
                com.platform.tenant.TenantContext.clear();
                // CR-116: 백그라운드 종료 시에도 worker 레지스트리 해제.
                activeCliWorkerRegistry.unregister(
                        context.getRequest().workflowRunId(), context.getChildSessionId());
            }
        });

        // 백그라운드이므로 RUNNING 상태로 즉시 반환
        return SubagentResult.running(context.getSubagentRunId(), context.getChildSessionId());
    }

    // ── 에이전트 실질 실행 ──

    private SubagentResult executeAgent(SubagentContext context) {
        SubagentRequest req = context.getRequest();
        OffsetDateTime startedAt = OffsetDateTime.now();
        long startMs = System.currentTimeMillis();

        // CR-034: 에이전트 타입별 시스템 프롬프트 주입
        AgentTypeRegistry.AgentTypeConfig typeConfig = agentTypeRegistry.getConfig(req.agentType());
        List<UnifiedMessage> messages = new java.util.ArrayList<>();
        if (typeConfig.systemPrompt() != null && !typeConfig.systemPrompt().isBlank()) {
            messages.add(UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, typeConfig.systemPrompt()));
        }

        // CR-093 Phase 4: agentType=PLAN 진입 시 PlanService.createPlan() 자동 호출 → PLANNING 상태.
        // 부모 세션 기준으로 active plan 이 없을 때만 신규 생성. 모델은 exit_plan_mode 도구로 EXECUTING 전이.
        // 부모 세션 ID 가 없거나 PlanService 실패 시 무영향(시스템 프롬프트만으로 동작 — B안 폴백).
        if (req.agentType() == AgentType.PLAN && req.parentSessionId() != null
                && !req.parentSessionId().isBlank()) {
            try {
                if (!planService.hasActivePlan(req.parentSessionId())) {
                    PlanEntity plan = planService.createPlan(
                            req.parentSessionId(),
                            req.description() != null ? req.description() : "Subagent plan",
                            java.util.List.of(req.prompt()),
                            java.util.List.of()
                    );
                    messages.add(UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM,
                            "Plan FSM activated. plan_id=" + plan.getId()
                            + ". Use exit_plan_mode tool with concrete steps when ready to transition PLANNING→EXECUTING."));
                }
            } catch (Exception e) {
                log.warn("PLAN auto-entry failed (plan FSM not activated): parentSession={}, err={}",
                        req.parentSessionId(), e.getMessage());
            }
        }

        // CR-147: 단계 지정 스킬 목록과 files 내용(T3-17 3.5). CLI 는 시스템 메시지를 첫 사용자 메시지 앞에 붙여 보낸다.
        if (req.skills() != null && req.skills().systemMessage() != null && !req.skills().systemMessage().isBlank()) {
            messages.add(UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, req.skills().systemMessage()));
        }

        messages.add(UnifiedMessage.ofText(UnifiedMessage.Role.USER, req.prompt()));

        // CR-088: config.response_schema → ChatRequest.ResponseFormat 변환.
        // OrchestratorEngine 이 resolveResponseFormat → resolvedSchema 로 풀어 도구 루프에 전달한다
        // (ToolCallHandler.executeLoop CR-088 오버로드). null 이면 기존 동작 그대로.
        ChatRequest.ResponseFormat responseFormat = null;
        Object schemaObj = req.config() != null ? req.config().get("response_schema") : null;
        if (schemaObj instanceof java.util.Map<?, ?> schemaMap) {
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> schema = (java.util.Map<String, Object>) schemaMap;
            responseFormat = new ChatRequest.ResponseFormat("json_schema", null, schema);
        }

        // CR-093 Phase 2: AgentTypeRegistry 의 allowedTools 를 ToolFilterContext 로 실제 주입.
        // readOnly 타입(PLAN/EXPLORE/GUIDE/VERIFICATION)은 readOnlyMode 도 함께 켠다 — 도구 메타의 readOnly 플래그로 이중 방어.
        // null 이면 GENERAL 의 무제한 동작 유지.
        // CR-118: AGENT_CALL config 의 tools/exclude_tools/read_only 도 ToolFilterContext 로 변환해 AgentType 필터와 병합.
        //   → 워크플로우별 도구 노출 제어(getToolDefs(filter) → CLI --allowedTools, CR-104 불변식). builtin_* 노이즈를
        //   전역 변경 없이 해당 워크플로우 한정으로 제거한다.
        ToolFilterContext toolFilter = buildToolFilter(typeConfig, req.config());

        // CR-107 디버그: 서브에이전트가 받은 workspacePath 추적.
        log.info("[CR107-DEBUG] SubagentRunner chatRequest: childSessionId={}, req.workspacePath={}",
                context.getChildSessionId(), req.workspacePath());
        // OrchestratorEngine에 ChatRequest 위임
        // CR-102: workflowRunId/stepId/subagentRunId 전파 — 도구 루프 이벤트를 run 타임라인에 연결
        ChatRequest chatRequest = new ChatRequest(
                req.model(),
                context.getChildSessionId(),
                messages,
                false, true,
                null, null,
                req.connectionId(),
                toolFilter, null,
                responseFormat,
                connectionGroupIdOf(req),   // CR-161: 자식 세션을 고정 키로 멤버를 고른다(CR-106 이어하기도 같은 계정)
                req.workspacePath(),        // CR-107 후속: workingDirectory — 부모 run workspace 전파(없으면 null=기존 폴백)
                req.workflowRunId(),
                req.workflowStepId(),
                context.getSubagentRunId()
        ).withSkillSet(req.skills() != null ? req.skills().skillSet() : null)   // CR-147: 도구 호출이 고정한 판만 쓰게 한다
                .withTurnTimeout(req.turnTimeoutMs() != null ? java.time.Duration.ofMillis(req.turnTimeoutMs()) : null);   // CR-192

        ChatResponse response = orchestratorEngine.chat(chatRequest);
        long durationMs = System.currentTimeMillis() - startMs;

        // 텍스트 출력 추출
        String output = response.content().stream()
                .filter(b -> b instanceof ContentBlock.Text)
                .map(b -> ((ContentBlock.Text) b).text())
                .reduce("", (a, b) -> a + b);

        // 구조화된 결과 추출
        Map<String, Object> structured = response.content().stream()
                .filter(b -> b instanceof ContentBlock.Structured)
                .findFirst()
                .map(b -> ((ContentBlock.Structured) b).data())
                .orElse(null);

        // Worktree 변경 여부 확인
        String worktreePath = null;
        String branchName = null;
        if (context.isIsolated()) {
            WorktreeContext wCtx = context.getWorktreeContext();
            boolean hasChanges = worktreeManager.hasChanges(wCtx);
            if (hasChanges) {
                worktreePath = wCtx.worktreePath();
                branchName = wCtx.branchName();
            } else {
                worktreeManager.remove(wCtx);
            }
        }

        // 응답이 텍스트도 구조화도 비어있으면 — 모델이 'structured_output' 같은 종료 도구로
        // 마무리하지 않고 빈 응답으로 끝낸 케이스. 워크플로우 retry 정책에 태우기 위해 실패로 표시한다.
        // (모델 동작 변동성에 대한 안전망. 정상 흐름은 무영향.)
        // CR-117: requireTextOutput(기본 true)일 때만 빈응답=FAILED. false 면 도구만 쓰고 끝내는
        // 에이전트(빈 텍스트가 정상)를 허용 → 빈응답도 COMPLETED 로 통과.
        if (req.requireTextOutput() && (output == null || output.isBlank()) && structured == null) {
            log.warn("Subagent run {} produced empty output and no structured data — treating as FAILED (require_text_output=true)",
                    context.getSubagentRunId());
            return SubagentResult.failed(
                    context.getSubagentRunId(), context.getChildSessionId(),
                    "Empty model response (no text, no structured output)",
                    durationMs, startedAt);
        }

        // CR-114: AGENT_CALL 정상 완료 — CLI worker 가 Runner pool 에 좀비로 남지 않도록 결정적 정리.
        // resume(timeout retry 이어하기) 대상 세션은 다음 retry 가 살아있는 워커를 재사용할 수 있으므로 건드리지 않는다.
        // CLI 외 어댑터는 cleanupSession 기본 no-op 이라 worker 가 없는데 cancel 을 부르는 오류가 없다. best-effort.
        cleanupCliWorker(req, context.getChildSessionId());

        return SubagentResult.completed(
                context.getSubagentRunId(), context.getChildSessionId(),
                output, structured, response.usage(), durationMs,
                startedAt, worktreePath, branchName);
    }

    /**
     * CR-114: 정상 완료된 서브에이전트 turn 의 CLI 워커를 닫는다. resume 신규 실행에만 적용(retry 이어하기 보호).
     * 어댑터는 connectionId 라우팅으로 재현해 얻고, CLI 어댑터만 실제 정리(나머지는 no-op)한다.
     */
    private void cleanupCliWorker(SubagentRequest req, String childSessionId) {
        if (req.resumeSessionId() != null && !req.resumeSessionId().isBlank()) {
            return; // resume 이어하기 대상 — 워커를 닫지 않는다.
        }
        // connectionId 와 그룹이 모두 없으면 modelRouter 라우팅(CLI 아님) — worker pool 자체가 없다.
        for (String connId : workerConnectionIds(req)) {
            try {
                connectionAdapterFactory.getAdapter(connId).cleanupSession(childSessionId);
            } catch (Exception e) {
                log.warn("CR-114: 정상 완료 후 worker cleanup 실패 (childSession={}, conn={}): {}",
                        childSessionId, connId, e.getMessage());
            }
        }
    }

    private static String connectionGroupIdOf(SubagentRequest req) {
        Object g = req.config() != null ? req.config().get("connection_group_id") : null;
        return g instanceof String s && !s.isBlank() ? s : null;
    }

    /** CR-161: 그룹이 connection_id 보다 앞선다(BIZ-127). */
    private List<String> workerConnectionIds(SubagentRequest req) {
        String groupId = connectionGroupIdOf(req);
        if (groupId != null) return connectionGroupSelector.memberConnectionIds(groupId);
        if (req.connectionId() == null || req.connectionId().isBlank()) return List.of();
        return List.of(req.connectionId());
    }

    // ── 훅 디스패치 ──

    private void dispatchHook(HookEvent event, String runId, String sessionId,
                              String parentSessionId, Map<String, Object> extra) {
        try {
            hookDispatcher.dispatch(event,
                    HookInput.of(event, sessionId, extra,
                            Map.of("subagentRunId", runId,
                                    "parentSessionId", parentSessionId != null ? parentSessionId : "")));
        } catch (Exception e) {
            log.warn("Hook dispatch failed: event={}, runId={}", event, runId, e);
        }
    }

    private void dispatchStopHook(SubagentContext context, SubagentResult result) {
        lifecycleManager.unregister(context.getSubagentRunId());
        dispatchHook(HookEvent.SUBAGENT_STOP,
                context.getSubagentRunId(), context.getChildSessionId(),
                context.getParentSessionId(),
                Map.of("status", result.status().name(),
                        "exitCode", result.exitCode(),
                        "durationMs", result.durationMs()));

        // CR-053 Phase 2: SSE SubagentDone 이벤트 발행 (스트리밍 컨텍스트에서만)
        String summary = buildDoneSummary(result);
        emit(new StreamEvent.SubagentDone(
                context.getSubagentRunId(),
                result.status().name(),
                summary,
                result.durationMs()));

        // CR-034: TASK_COMPLETED 훅 (태스크로 실행된 경우)
        if (context.getRequest().runInBackground()) {
            dispatchHook(HookEvent.TASK_COMPLETED,
                    context.getSubagentRunId(), context.getChildSessionId(),
                    context.getParentSessionId(),
                    Map.of("taskId", context.getSubagentRunId(),
                            "status", result.status().name()));
        }
    }

    // ── DB 엔티티 관리 ──

    private SubagentRunEntity createRunEntity(SubagentRequest request,
                                              String runId, String childSessionId,
                                              WorktreeContext wCtx) {
        SubagentRunEntity entity = new SubagentRunEntity();
        entity.setId(UUID.fromString(runId));
        entity.setParentSessionId(request.parentSessionId());
        entity.setChildSessionId(childSessionId);
        entity.setDescription(request.description());
        entity.setPrompt(request.prompt());
        entity.setStatus("RUNNING");
        entity.setIsolationMode(request.isolation().name());
        entity.setRunInBackground(request.runInBackground());
        entity.setTimeoutMs(request.timeoutMs());
        entity.setConfig(request.config());
        entity.setAgentType(request.agentType().name());
        if (wCtx != null) {
            entity.setWorktreePath(wCtx.worktreePath());
            entity.setBranchName(wCtx.branchName());
            entity.setBaseCommit(wCtx.baseCommit());
        }
        return entity;
    }

    private void updateEntity(SubagentRunEntity entity, SubagentResult result) {
        entity.setStatus(result.status().name());
        entity.setExitCode(result.exitCode());
        entity.setOutput(result.output());
        entity.setStructuredData(result.structuredData());
        entity.setError(result.error());
        entity.setDurationMs(result.durationMs());
        entity.setCompletedAt(result.completedAt());
        if (result.usage() != null) {
            entity.setInputTokens(result.usage().inputTokens());
            entity.setOutputTokens(result.usage().outputTokens());
        }
        entity.setWorktreePath(result.worktreePath());
        entity.setBranchName(result.branchName());
        subagentRunRepository.save(entity);
    }

    private SubagentResult toResult(SubagentRunEntity e) {
        return new SubagentResult(
                e.getId().toString(), e.getChildSessionId(),
                SubagentResult.Status.valueOf(e.getStatus()),
                e.getOutput(), e.getStructuredData(), e.getExitCode(),
                e.getInputTokens() > 0 || e.getOutputTokens() > 0
                        ? new TokenUsage((int) e.getInputTokens(), (int) e.getOutputTokens())
                        : null,
                e.getWorktreePath(), e.getBranchName(),
                e.getDurationMs(), e.getStartedAt(), e.getCompletedAt(),
                e.getError());
    }

    /**
     * CR-053 Phase 3: 서브에이전트 실행 직전에 채팅에 주입할 한 줄 안내.
     * 예: "\n> Explore 서브에이전트로 'T2 파일 분석' 시작합니다.\n\n"
     */
    private String buildPreamble(SubagentRequest request) {
        String typeLabel = switch (request.agentType()) {
            case PLAN -> "Plan";
            case EXPLORE -> "Explore";
            case GUIDE -> "Guide";
            case VERIFICATION -> "Verification";
            case GENERAL -> "General";
        };
        String desc = request.description() != null && !request.description().isBlank()
                ? request.description().strip()
                : "작업";
        return "\n> " + typeLabel + " 서브에이전트로 '" + desc + "' 시작합니다.\n\n";
    }

    /**
     * CR-053 Phase 2: SubagentDone 이벤트의 summary 필드 구성.
     * COMPLETED → output 앞 200자, 실패/타임아웃 → error 메시지.
     */
    private String buildDoneSummary(SubagentResult result) {
        if (result.status() == SubagentResult.Status.COMPLETED && result.output() != null) {
            String out = result.output().strip();
            return out.length() <= 200 ? out : out.substring(0, 200) + "...";
        }
        return result.error() != null ? result.error() : result.status().name();
    }

    /**
     * CR-093 BIZ-109: 부모 chain 깊이 계산.
     * parentSessionId 가 자식 세션이면 그 row 의 depth + 1, 아니면 0(root 호출).
     * NONE/null/조회 실패 → 0 (안전 폴백 — 차단을 우회하지 않음).
     */
    int resolveDepth(String parentSessionId) {
        if (parentSessionId == null || parentSessionId.isBlank()) return 0;
        try {
            return subagentRunRepository.findFirstByChildSessionId(parentSessionId)
                    .map(parent -> parent.getDepth() + 1)
                    .orElse(0);
        } catch (Exception e) {
            log.warn("Depth lookup failed for parentSession={}, treating as root", parentSessionId, e);
            return 0;
        }
    }

    /**
     * CR-093 Phase 2 + CR-118: AgentType 필터 와 워크플로우 config 필터를 병합한 ToolFilterContext.
     *
     * <p>두 출처:
     * <ul>
     *   <li><b>AgentType</b> (AgentTypeRegistry): allowedTools(null=GENERAL 무제한) + readOnly.</li>
     *   <li><b>config</b> (AGENT_CALL step): {@code tools}(허용 화이트리스트) / {@code exclude_tools}(제외) /
     *       {@code read_only}(읽기전용 강제). 워크플로우별 도구 노출 제어용(CR-118).</li>
     * </ul>
     *
     * <p>병합 규칙:
     * <ul>
     *   <li>allow: 양쪽 모두 지정되면 <b>교집합</b>(둘 다 좁히는 화이트리스트), 한쪽만 지정되면 그것, 둘 다 없으면 null.</li>
     *   <li>exclude: config.exclude_tools (AgentType 엔 exclude 개념 없음).</li>
     *   <li>readOnly: AgentType.readOnly <b>OR</b> config.read_only — 둘 중 하나라도 true 면 true.</li>
     * </ul>
     *
     * <p>세 조건이 모두 비어(GENERAL + config 필터 없음) 있으면 null 반환 → 전역 노출 정책만 적용(기존 동작).
     */
    ToolFilterContext buildToolFilter(AgentTypeRegistry.AgentTypeConfig typeConfig, Map<String, Object> config) {
        java.util.Set<String> typeAllow = (typeConfig != null) ? typeConfig.allowedTools() : null;
        boolean typeReadOnly = (typeConfig != null) && typeConfig.readOnly();

        List<String> configAllow = toStringList(config != null ? config.get("tools") : null);
        List<String> configExclude = toStringList(config != null ? config.get("exclude_tools") : null);
        boolean configReadOnly = truthy(config != null ? config.get("read_only") : null);

        // allow 병합: 둘 다 있으면 교집합, 한쪽만 있으면 그것.
        List<String> mergedAllow;
        if (typeAllow != null && configAllow != null) {
            mergedAllow = configAllow.stream().filter(typeAllow::contains).toList();
        } else if (typeAllow != null) {
            mergedAllow = List.copyOf(typeAllow);
        } else {
            mergedAllow = configAllow; // null 가능
        }

        boolean readOnly = typeReadOnly || configReadOnly;

        // 셋 다 비어 있으면 필터 없음(null) → 전역 노출 정책만(기존 GENERAL 동작 보존).
        boolean noAllow = (mergedAllow == null || mergedAllow.isEmpty());
        boolean noExclude = (configExclude == null || configExclude.isEmpty());
        if (noAllow && noExclude && !readOnly) {
            return null;
        }

        return new ToolFilterContext(
                noAllow ? null : mergedAllow,
                noExclude ? null : configExclude,
                null,
                null, null,
                readOnly ? Boolean.TRUE : null
        );
    }

    /** CR-118: config 의 List/단일 문자열 값을 {@code List<String>} 로 정규화. 비거나 타입 불일치면 null. */
    private static List<String> toStringList(Object v) {
        if (v instanceof List<?> list) {
            List<String> out = list.stream()
                    .filter(java.util.Objects::nonNull)
                    .map(Object::toString)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
            return out.isEmpty() ? null : out;
        }
        if (v instanceof String s && !s.isBlank()) {
            return List.of(s.trim());
        }
        return null;
    }

    /** CR-118: JSON boolean true 또는 문자열 "true"(템플릿 치환 결과) 를 true 로 인식. */
    private static boolean truthy(Object v) {
        if (v instanceof Boolean b) return b;
        if (v instanceof String s) return "true".equalsIgnoreCase(s.trim());
        return false;
    }

    private void cleanupWorktree(SubagentContext context) {
        if (context.isIsolated()) {
            try {
                worktreeManager.remove(context.getWorktreeContext());
            } catch (Exception e) {
                log.warn("Worktree cleanup failed: {}", context.getWorktreeContext().worktreePath(), e);
            }
        }
    }
}
