package com.platform.workflow.step;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.attachment.AttachmentService;
import com.platform.config.WorkspaceProperties;
import com.platform.domain.ChatAttachmentEntity;
import com.platform.domain.LargeInputJobEntity;
import com.platform.largeinput.*;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.*;
import com.platform.llm.router.ModelRouter;
import com.platform.rag.MCPRagClient;
import com.platform.repository.LargeInputJobRepository;
import com.platform.tenant.TenantContext;
import com.platform.workflow.StepContext;
import com.platform.workflow.analysis.*;
import com.platform.workflow.model.WorkflowStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;

/**
 * CR-120: LARGE_INPUT 스텝 실행기 — 대용량 입력 전수 분석 엔진.
 *
 * <p>흐름: Policy 결정 → 소스 로딩 → 결정론적 분해 → 청크별 map(병렬, 멀티모달) → 계층 Reduce → 누락검증.
 *
 * <p>"동적 FOREACH 위임" 대신 <b>자체 map 루프</b>를 쓰는 이유: 이미지형 청크는 base64 페이지 이미지를
 * 멀티모달 USER 블록({@link ContentBlock.Image})으로 LLM 에 직접 주입해야 하는데, LLM_CALL body 는
 * 텍스트 프롬프트만 받는다. 그래서 엔진이 어댑터를 직접 호출한다. 병렬·상한·재시도는
 * ForeachStepExecutor.runParallel 의 Semaphore+VirtualThread+TenantContext 재주입 패턴을 그대로 차용.
 */
@Component
public class LargeInputStepExecutor implements StepExecutor {

    private static final Logger log = LoggerFactory.getLogger(LargeInputStepExecutor.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final AttachmentService attachmentService;
    private final List<SourceLoader> sourceLoaders;
    private final LargeInputDecomposerService decomposer;
    private final HierarchicalReduceService reduceService;
    private final CoverageVerifier coverageVerifier;
    private final AnalysisActionRegistry analysisRegistry;
    private final LargeInputJobRepository jobRepository;
    private final ConnectionAdapterFactory connectionAdapterFactory;
    private final ModelRouter modelRouter;
    private final MCPRagClient ragClient;
    private final com.platform.largeinput.PopplerPdfRenderer popplerRenderer;
    private final WorkspaceProperties workspaceProperties;
    private final com.platform.workflow.event.WorkflowRunEventRecorder eventRecorder;
    // CR-121: 청크 worker 를 워크플로우 run 에 연결(강제 취소가 역추적해 kill) + 취소 표식 조회.
    private final com.platform.agent.ActiveCliWorkerRegistry activeCliWorkerRegistry;
    private final com.platform.workflow.WorkflowCancellationRegistry cancelRegistry;
    /** CR-161: config.connection_group_id 의 청크, Reduce 호출. */
    private final com.platform.llm.ConnectionGroupSelector groupSelector;

    @Value("${largeinput.policy:auto}")
    private String systemPolicy;

    @Value("${largeinput.map-max-tokens:8192}")
    private int mapMaxTokens;

    // CR-120: reduce 는 여러 청크 fragment 를 "통합"하므로 출력이 입력 못지않게 커야 수렴한다.
    // 8192(약 30K자)면 큰 청크(38K) 합본을 통합한 출력이 잘려, 합쳐도 크기가 안 줄어 무한 reduce
    // (레벨마다 그룹 그대로 → max_levels 까지 헛돎, 실측 r20+). 16384 로 상향해 통합 출력 여유 확보.
    @Value("${largeinput.reduce-max-tokens:16384}")
    private int reduceMaxTokens;

    @Value("${largeinput.image-dpi:100}")
    private int imageDpi;

    public LargeInputStepExecutor(AttachmentService attachmentService,
                                  List<SourceLoader> sourceLoaders,
                                  LargeInputDecomposerService decomposer,
                                  HierarchicalReduceService reduceService,
                                  CoverageVerifier coverageVerifier,
                                  AnalysisActionRegistry analysisRegistry,
                                  LargeInputJobRepository jobRepository,
                                  ConnectionAdapterFactory connectionAdapterFactory,
                                  ModelRouter modelRouter,
                                  MCPRagClient ragClient,
                                  com.platform.largeinput.PopplerPdfRenderer popplerRenderer,
                                  WorkspaceProperties workspaceProperties,
                                  com.platform.workflow.event.WorkflowRunEventRecorder eventRecorder,
                                  com.platform.agent.ActiveCliWorkerRegistry activeCliWorkerRegistry,
                                  com.platform.workflow.WorkflowCancellationRegistry cancelRegistry,
                                  com.platform.llm.ConnectionGroupSelector groupSelector) {
        this.attachmentService = attachmentService;
        this.sourceLoaders = sourceLoaders;
        this.decomposer = decomposer;
        this.reduceService = reduceService;
        this.coverageVerifier = coverageVerifier;
        this.analysisRegistry = analysisRegistry;
        this.jobRepository = jobRepository;
        this.connectionAdapterFactory = connectionAdapterFactory;
        this.modelRouter = modelRouter;
        this.ragClient = ragClient;
        this.popplerRenderer = popplerRenderer;
        this.workspaceProperties = workspaceProperties;
        this.eventRecorder = eventRecorder;
        this.activeCliWorkerRegistry = activeCliWorkerRegistry;
        this.cancelRegistry = cancelRegistry;
        this.groupSelector = groupSelector;
    }

    @Override
    public WorkflowStep.StepType supports() {
        return WorkflowStep.StepType.LARGE_INPUT;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(WorkflowStep step, StepContext context) {
        Map<String, Object> raw = step.config() != null ? step.config() : Map.of();
        Map<String, Object> config = context.resolveMap(raw);

        // ── 1) config 해석 + 동작 + Policy ──────────────────────────────────
        String actionId = str(config.get("analysis_action"), null);
        if (actionId == null) {
            throw new IllegalArgumentException("LARGE_INPUT step '" + step.id() + "': analysis_action is required");
        }
        DocumentAnalysis action = analysisRegistry.get(actionId);

        AnalysisParams params = new AnalysisParams(
                asStringList(raw.get("focus_areas"), context),
                (Map<String, Object>) raw.get("output_schema"),
                str(config.get("analysis_goal"), ""),
                str(config.get("reference_input"), null),
                str(config.get("custom_instruction"), null),
                (Map<String, Object>) raw.get("extra"));

        if (action.needsReference() && (params.referenceInput() == null || params.referenceInput().isBlank())) {
            throw new IllegalArgumentException("LARGE_INPUT step '" + step.id() + "': action '" + actionId
                    + "' requires reference_input (needsReference=true)");
        }

        int maxParallel = asInt(config.get("max_parallel"), 5);
        int itemRetryMax = asInt(config.get("item_retry_max"), 1);
        boolean requireFullCoverage = asBool(config.get("require_full_coverage"), true);
        String model = str(config.get("model"), "auto");
        Map<String, Object> responseSchema = (Map<String, Object>) raw.get("output_schema");

        // 청크 처리 어댑터를 먼저 해석한다(connection_id 가 처리 백엔드를 결정 — CLI vs API).
        // 별도 execution_backend 플래그는 없앴다(connection_id 로 단일화).
        // CR-161: connection_group_id 가 있으면 청크, Reduce 호출마다 그룹을 거친다.
        StepLlm llm = stepLlm(str(config.get("connection_id"), null), str(config.get("connection_group_id"), null),
                model, context.workflowRunId());
        LLMAdapter adapter = llm.adapter;
        String resolvedModel = llm.resolvedModel;

        LargeInputPolicy policy = LargeInputPolicy.resolve(
                str(config.get("large_input_mode"), null), null, systemPolicy);
        // CLI(자율주행) 어댑터는 컨텍스트 크기를 우리가 사전측정 못 함 → auto 를 force 로 정규화
        // (LLM API 어댑터는 우리가 청크를 직접 주입해 크기 통제 → auto 그대로).
        if (policy == LargeInputPolicy.AUTO && adapter instanceof com.platform.llm.adapter.ClaudeCliAdapter) {
            policy = LargeInputPolicy.FORCE;
            log.info("CR-120 step '{}': CLI adapter → AUTO normalized to FORCE", step.id());
        }

        // ── 2) 소스 로딩 ───────────────────────────────────────────────────
        LargeInputSource source = loadSource(step, config, context);

        // ── 3) job 저장 (DECOMPOSING) ─────────────────────────────────────
        LargeInputJobEntity job = newJob(context, step, actionId, source);
        job.setStatus(LargeInputJobEntity.Status.DECOMPOSING);
        job = jobRepository.save(job);

        if (policy == LargeInputPolicy.FORBID && isLikelyLarge(source)) {
            job.setStatus(LargeInputJobEntity.Status.FAILED);
            jobRepository.save(job);
            throw new IllegalStateException("LARGE_INPUT step '" + step.id()
                    + "': large_input_mode=forbid but input is large — refusing (would risk 32MB limit)");
        }

        // ── 4) 분해 ────────────────────────────────────────────────────────
        List<LargeInputChunk> chunks = decomposer.decompose(source, policy);
        job.setChunks(chunks.stream().map(LargeInputChunk::toMeta).toList());
        job.setTotalChunks(chunks.size());
        job.setStatus(LargeInputJobEntity.Status.PROCESSING);
        job = jobRepository.save(job);
        log.info("CR-120 step '{}': {} chunks (action={}, policy={}, adapter={})",
                step.id(), chunks.size(), actionId, policy, adapter.getClass().getSimpleName());

        // ── 5) map (병렬, 멀티모달) ────────────────────────────────────────
        AnalysisInstruction mapInstr = action.buildMapInstruction(params);
        byte[] pdfBytes = source.bytes();
        // CR-120: 작업장 공유 경로가 있으면 청크 렌더 시 전체 PDF base64 전송을 생략한다(전송량 0).
        String sourceFilePath = source.filePath();
        // CLI 어댑터 좀비 워커 정리(CR-109/114)를 위한 결정적 sessionId base.
        // 청크별로 "-c{index}" 를 붙여 각 청크 호출이 자기 워커를 cleanupSession 으로 닫게 한다.
        String sessionBase = context.workflowRunId() + "-li-" + step.id();
        // CR-120: run 격리 작업장 절대경로 — CLI 어댑터 cwd 로 전파해 CLI 의 자율 파일쓰기(Write)가
        // 쓰기 가능한 작업장에서 동작하게 한다(누락 시 cwd=/app → EACCES → 도구 실패/timeout).
        String workspacePath = context.workspacePath();

        // CR-120 진행 가시화: 청크 map LLM 호출을 LLM_REQUEST/LLM_RESPONSE 이벤트로 발행해
        // 실행 세션 화면(FOREACH 반복 카드)에 "청크 N/M 처리 중/완료"가 보이게 한다.
        // step.id() 는 FOREACH 위임 시 `extract_facts.body[N]` → FE 가 그 반복 카드에 정확히 귀속.
        UUID progressRunId = parseUuid(context.workflowRunId());
        String progressStepId = step.id();

        List<ChunkRun> runs = mapChunks(chunks, action, mapInstr, llm,
                responseSchema, pdfBytes, sourceFilePath, maxParallel, itemRetryMax, sessionBase, workspacePath,
                progressRunId, progressStepId);

        // chunk_results + 카운터 적재
        List<Map<String, Object>> chunkResults = new ArrayList<>(runs.size());
        int completed = 0;
        for (ChunkRun r : runs) {
            Map<String, Object> cr = new LinkedHashMap<>();
            cr.put("chunk_index", r.chunk.chunkIndex());
            cr.put("page_range", r.chunk.pageRange());
            cr.put("ok", r.ok);
            if (r.ok) {
                completed++;
                cr.put("output_preview", preview(r.text));
                if (r.structured != null) cr.put("structured_data", r.structured);
            } else {
                cr.put("reason", r.failureReason);
            }
            chunkResults.add(cr);
        }
        job.setChunkResults(chunkResults);
        job.setCompleted(completed);
        job.setFailed(runs.size() - completed);
        job = jobRepository.save(job);

        // ── 6) 계층 Reduce (성공 청크만) ───────────────────────────────────
        job.setStatus(LargeInputJobEntity.Status.REDUCING);
        job = jobRepository.save(job);
        // 진행 가시화: Reduce 진입 신호(청크 iteration 과 겹치지 않게 9000 대역).
        long reduceStart = System.currentTimeMillis();
        if (progressRunId != null) {
            try {
                eventRecorder.llmRequest(progressRunId, progressStepId, 9000, resolvedModel,
                        "🧩 계층 Reduce — " + completed + "개 청크 결과를 통합하는 중…", llm.lastConnectionId);
            } catch (RuntimeException ignore) { /* fire-and-forget */ }
        }
        AnalysisInstruction reduceInstr = action.buildReduceInstruction(params);
        Map<String, Object> reduceTree = new LinkedHashMap<>();
        String reduced;
        Map<String, Object> reducedStructured = null;

        if (action.collectionReduce()) {
            // ── 수집형(extract 등): 코드로 배열 병합(LLM 0회) + 마지막 1회만 정리 ──
            // 기존 계층 LLM reduce 는 body 하나에 reduce 호출 십수 번(973초). 수집형은 청크 structured 를
            // 코드로 concat 한 뒤, 정리(중복제거/정돈)가 필요하면 LLM 1회만 호출한다.
            List<Map<String, Object>> chunkStructured = runs.stream()
                    .filter(r -> r.ok && r.structured != null && !r.structured.isEmpty())
                    .map(r -> r.structured).toList();
            Map<String, Object> mergedMap = action.mergeStructured(chunkStructured);
            // structured 가 하나도 없으면(텍스트 출력만) 텍스트 fragment 단순 결합으로 폴백.
            if (mergedMap == null || mergedMap.isEmpty()) {
                reduced = runs.stream().filter(r -> r.ok).map(this::fragmentOf)
                        .collect(java.util.stream.Collectors.joining("\n\n"));
            } else {
                reducedStructured = mergedMap;        // 코드 병합 = 최종 structured (LLM 0회)
                reduced = safeJson(mergedMap);
            }
            reduceTree.put("levels", List.of(Map.of("mode", "code-merge",
                    "chunks", chunkStructured.size(), "llm_calls", 0)));
            log.info("CR-120 step '{}': collection reduce — code-merged {} chunk results (LLM 0 calls)",
                    step.id(), chunkStructured.size());
        } else {
            // ── 요약/검증형: 기존 계층 LLM reduce (합치며 줄이거나 종합해야 하므로 LLM 본질) ──
            List<String> successFragments = runs.stream().filter(r -> r.ok).map(this::fragmentOf).toList();
            final java.util.concurrent.atomic.AtomicInteger reduceSeq = new java.util.concurrent.atomic.AtomicInteger();
            reduced = reduceService.reduce(successFragments, reduceInstr,
                    (sys, prompt) -> callLlmText(llm, sys, prompt, null, reduceMaxTokens,
                            sessionBase + "-r" + reduceSeq.getAndIncrement(), workspacePath),
                    reduceTree);
            // output_schema 가 있으면 최종 머지 텍스트를 한 번 더 구조화 호출해 진짜 Map 을 만든다.
            if (responseSchema != null && reduced != null && !reduced.isBlank()) {
                reducedStructured = reduceToStructured(llm, reduceInstr.system(),
                        reduced, responseSchema, sessionBase + "-rs", workspacePath);
            }
        }
        job.setReduceTree(reduceTree);
        job = jobRepository.save(job);
        // 진행 가시화: Reduce 완료 + 최종 통합 결과 본문.
        if (progressRunId != null) {
            String finalBody = "🧩 통합 완료\n\n"
                    + (reducedStructured != null ? safeJson(reducedStructured)
                       : (reduced != null ? reduced : ""));
            try {
                eventRecorder.llmResponse(progressRunId, progressStepId, 9001, resolvedModel, 0, 0,
                        "STOP", System.currentTimeMillis() - reduceStart,
                        null, null, null, finalBody, llm.lastConnectionId);
            } catch (RuntimeException ignore) { /* fire-and-forget */ }
        }

        // ── 7) 검증 ────────────────────────────────────────────────────────
        job.setStatus(LargeInputJobEntity.Status.VERIFYING);
        job = jobRepository.save(job);
        List<CoverageVerifier.ChunkOutcome> outcomes = runs.stream()
                .map(r -> new CoverageVerifier.ChunkOutcome(r.chunk, r.ok, r.failureReason)).toList();
        Map<String, Object> coverageReport = coverageVerifier.verify(outcomes);
        job.setCoverageReport(coverageReport);

        if (requireFullCoverage && !coverageVerifier.isFullCoverage(coverageReport)) {
            job.setStatus(LargeInputJobEntity.Status.FAILED);
            jobRepository.save(job);
            throw new IllegalStateException("LARGE_INPUT step '" + step.id()
                    + "': full coverage not met (require_full_coverage=true). report=" + coverageReport);
        }

        // ── 8) 완료 ────────────────────────────────────────────────────────
        job.setStatus(LargeInputJobEntity.Status.COMPLETED);
        jobRepository.save(job);

        Map<String, Object> result = new LinkedHashMap<>();
        // ★결과 이중 적재 제거(CR-120): reduced 는 reducedStructured 의 JSON 문자열이라, output 에 또 담으면
        //   같은 fact 가 output(문자열)+structured_data(Map) 양쪽에 들어가 결과가 2배가 된다(실측 78만 자의
        //   절반이 중복). 후속 스텝(verify)이 {{...output}} 으로 전체를 받으면 context 폭발. → structured 가
        //   있으면 output 은 프리뷰만 두고, fact 본체는 structured_data 로만 전달한다. 소비앱은 후속 스텝에서
        //   {{step.structured_data}} 를 참조한다(문자열 전체가 필요하면 그쪽을 직렬화). structured 없을 때
        //   (텍스트 폴백)는 기존대로 reduced 를 output 에(하위호환).
        result.put("output", reducedStructured != null ? preview(reduced) : (reduced != null ? reduced : ""));
        // output_schema 가 있고 구조화에 성공했으면 진짜 Map, 아니면 텍스트(하위호환).
        result.put("structured_data", reducedStructured != null ? reducedStructured : reduced);
        result.put("coverage_report", coverageReport);
        result.put("total_chunks", chunks.size());
        result.put("completed", completed);
        result.put("failed", runs.size() - completed);
        result.put("job_id", job.getJobId().toString());
        return result;
    }

    // ─── map: 청크 병렬 처리 ──────────────────────────────────────────────────

    /**
     * CR-161: 청크와 Reduce 호출을 보낼 곳. 그룹이면 호출마다 그룹을 거쳐, 한도에 걸린 계정이면 그 호출부터
     * 다음 멤버로 간다(BIZ-128). 같은 run 은 같은 멤버로 보낸다(BIZ-127).
     */
    private static final class StepLlm {
        final String connectionId;
        final String groupId;
        final String pinKey;
        final String model;
        /** 단일이면 그 어댑터, 그룹이면 첫 멤버. 정책 판정과 기록용이며 그룹 멤버는 어댑터 종류가 같다. */
        final LLMAdapter adapter;
        final String resolvedModel;
        /** 강제 취소가 실행기 정리 신호를 보낼 커넥션. */
        final List<String> workerConnectionIds;
        volatile String lastConnectionId;

        StepLlm(String connectionId, String groupId, String pinKey, String model, LLMAdapter adapter,
                String resolvedModel, List<String> workerConnectionIds, String lastConnectionId) {
            this.connectionId = connectionId;
            this.groupId = groupId;
            this.pinKey = pinKey;
            this.model = model;
            this.adapter = adapter;
            this.resolvedModel = resolvedModel;
            this.workerConnectionIds = workerConnectionIds;
            this.lastConnectionId = lastConnectionId;
        }
    }

    private record Called(LLMResponse response, String connectionId, String model) {}

    private StepLlm stepLlm(String connectionId, String groupId, String model, String runId) {
        if (groupId != null && !groupId.isBlank()) {
            if (groupSelector == null) {
                throw new IllegalStateException("LARGE_INPUT: connection_group_id 를 실행할 수 없다(그룹 선택기 없음)");
            }
            List<String> members = groupSelector.memberConnectionIds(groupId);
            if (members.isEmpty()) {
                throw new IllegalStateException("LARGE_INPUT: connection group '" + groupId + "' has no members");
            }
            String first = members.get(0);
            return new StepLlm(null, groupId, runId, model, connectionAdapterFactory.getAdapter(first),
                    connectionAdapterFactory.resolveModel(first, model), members, first);
        }
        boolean hasConn = connectionId != null && !connectionId.isBlank();
        return new StepLlm(connectionId, null, null, model, resolveAdapter(connectionId, model),
                resolveModel(connectionId, model), hasConn ? List.of(connectionId) : List.of(), connectionId);
    }

    /** 청크 처리 1건 결과. */
    private static final class ChunkRun {
        final LargeInputChunk chunk;
        boolean ok;
        String text;
        Map<String, Object> structured;
        String failureReason;
        ChunkRun(LargeInputChunk chunk) { this.chunk = chunk; }
    }

    private List<ChunkRun> mapChunks(List<LargeInputChunk> chunks, DocumentAnalysis action,
                                     AnalysisInstruction mapInstr, StepLlm llm,
                                     Map<String, Object> responseSchema, byte[] pdfBytes, String sourceFilePath,
                                     int maxParallel, int itemRetryMax, String sessionBase, String workspacePath,
                                     UUID progressRunId, String progressStepId) {
        Semaphore gate = new Semaphore(Math.max(1, maxParallel));
        final String tenantId = TenantContext.getTenantId();
        final int totalChunks = chunks.size();
        // CR-121: 이 run 의 부모 runId(문자열) — registry 등록/취소 조회 키.
        final String runIdStr = progressRunId != null ? progressRunId.toString() : null;
        final boolean cliConn = !llm.workerConnectionIds.isEmpty();
        List<CompletableFuture<ChunkRun>> futures = new ArrayList<>(chunks.size());
        for (LargeInputChunk chunk : chunks) {
            final String chunkSessionId = sessionBase + "-c" + chunk.chunkIndex();
            futures.add(CompletableFuture.supplyAsync(() -> {
                if (tenantId != null) TenantContext.setTenantId(tenantId);
                gate.acquireUninterruptibly();
                try {
                    // CR-121: 청크 시작 전 취소 감지 — 취소된 run 이면 남은 청크는 즉시 FAILED 로 건너뛴다
                    // (진행 중 worker 는 force kill 이 별도로 처리).
                    if (runIdStr != null && cancelRegistry.isCancelRequested(runIdStr)) {
                        ChunkRun skipped = new ChunkRun(chunk);
                        skipped.ok = false;
                        skipped.failureReason = "run cancelled — chunk skipped";
                        return skipped;
                    }
                    // CR-121: 청크 worker 를 run 에 등록(강제 취소가 역추적해 kill). 비-CLI 면 connectionId 없음 → no-op.
                    // CR-161: 그룹이면 어느 멤버가 돌지 미리 모르므로 멤버 전부로 등록한다.
                    for (String cid : llm.workerConnectionIds) {
                        activeCliWorkerRegistry.register(runIdStr, chunkSessionId, cid);
                    }
                    try {
                        return runChunk(chunk, action, mapInstr, llm,
                                responseSchema, pdfBytes, sourceFilePath, itemRetryMax,
                                chunkSessionId, workspacePath,
                                progressRunId, progressStepId, totalChunks);
                    } finally {
                        if (cliConn) activeCliWorkerRegistry.unregister(runIdStr, chunkSessionId);
                    }
                } finally {
                    gate.release();
                    TenantContext.clear();
                }
            }, Executors.newVirtualThreadPerTaskExecutor()));
        }
        List<ChunkRun> runs = new ArrayList<>(chunks.size());
        for (CompletableFuture<ChunkRun> f : futures) runs.add(f.join());
        return runs;
    }

    /** 단일 청크: 텍스트/이미지에 맞게 메시지 조립 → LLM 호출 → 검증 → (실패 시) 재시도. */
    private ChunkRun runChunk(LargeInputChunk chunk, DocumentAnalysis action, AnalysisInstruction mapInstr,
                              StepLlm llm, Map<String, Object> responseSchema,
                              byte[] pdfBytes, String sourceFilePath, int itemRetryMax, String chunkSessionId,
                              String workspacePath,
                              UUID progressRunId, String progressStepId, int totalChunks) {
        ChunkRun run = new ChunkRun(chunk);
        int maxAttempts = 1 + Math.max(0, itemRetryMax);
        // 진행 이벤트의 iteration = 청크 인덱스 → 화면에서 청크별 카드로 누적.
        Integer iter = chunk.chunkIndex();
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            long chunkStart = System.currentTimeMillis();
            final int attemptNo = attempt;
            // 실패 이벤트에 남길 커넥션과 모델. 그룹이면 마지막으로 시도한 멤버.
            final String[] tried = {llm.lastConnectionId, llm.resolvedModel};
            try {
                List<ContentBlock> userBlocks = buildChunkBlocks(chunk, mapInstr.prompt(), pdfBytes, sourceFilePath);
                // 호출 직전: "청크 N/M (p.범위) 처리 중" + 프롬프트 본문을 LLM_REQUEST 로 발행.
                // CR-161: 그룹이면 멤버를 고른 뒤, 넘길 때마다 그 멤버로 발행한다.
                Called called = callLlm(llm, mapInstr.system(), userBlocks,
                        responseSchema, mapMaxTokens, chunkSessionId, workspacePath,
                        (connId, model) -> {
                            tried[0] = connId;
                            tried[1] = model;
                            emitChunkRequest(progressRunId, progressStepId, iter, model, connId,
                                    chunk, totalChunks, attemptNo, maxAttempts, userBlocks);
                        });
                LLMResponse resp = called.response();
                Map<String, Object> chunkResult = new LinkedHashMap<>();
                chunkResult.put("output", resp.textContent());
                Map<String, Object> structured = extractStructured(resp);
                if (structured != null) chunkResult.put("structured_data", structured);

                ValidationResult v = action.validateChunkResult(chunkResult);
                if (!v.valid()) {
                    throw new IllegalStateException("chunk validation failed: " + v.message());
                }
                run.ok = true;
                run.text = resp.textContent();
                run.structured = structured;
                // 응답 후: 청크 결과 본문을 LLM_RESPONSE 로 발행(화면 본문 채움).
                emitChunkResponse(progressRunId, progressStepId, iter, called.model(), called.connectionId(),
                        chunk, totalChunks, resp, structured, System.currentTimeMillis() - chunkStart);
                return run;
            } catch (Exception e) {
                run.failureReason = e.getMessage();
                // 실패도 화면에 보이게(빈칸 대신 사유). 마지막 시도면 청크 FAILED 로 표시.
                emitChunkFailure(progressRunId, progressStepId, iter, tried[1], tried[0],
                        chunk, totalChunks, attempt, maxAttempts, e.getMessage(),
                        System.currentTimeMillis() - chunkStart);
                if (attempt < maxAttempts) {
                    log.warn("CR-120 chunk[{}] {} attempt {}/{} failed: {} — retrying",
                            chunk.chunkIndex(), chunk.pageRange(), attempt, maxAttempts, e.getMessage());
                } else {
                    log.warn("CR-120 chunk[{}] {} FAILED after {} attempt(s): {}",
                            chunk.chunkIndex(), chunk.pageRange(), maxAttempts, e.getMessage());
                }
            }
        }
        run.ok = false;
        return run;
    }

    // ─── 진행 이벤트 발행 (CR-120 가시화) ─────────────────────────────────────
    // recorder 는 fire-and-forget(Virtual Thread INSERT, 예외 삼킴) → hot path 영향 0.
    // step_id 는 FOREACH 위임 시 `extract_facts.body[N]`, iteration=청크 인덱스 →
    // FE 가 해당 반복 카드에 청크별로 누적 표시한다.

    /** 청크 LLM 호출 직전 — "청크 N/M (p.범위) 처리 중" + 프롬프트 본문을 LLM_REQUEST 로. */
    private void emitChunkRequest(UUID runId, String stepId, Integer iter, String model, String connId,
                                  LargeInputChunk chunk, int total, int attempt, int maxAttempts,
                                  List<ContentBlock> userBlocks) {
        if (runId == null) return;
        StringBuilder b = new StringBuilder();
        b.append("⏳ 청크 ").append(chunk.chunkIndex() + 1).append("/").append(total)
                .append(" (페이지 ").append(chunk.pageRange()).append(", ").append(chunk.type()).append(")");
        if (attempt > 1) b.append(" — 재시도 ").append(attempt).append("/").append(maxAttempts);
        b.append("\n\n").append(promptPreview(userBlocks));
        try {
            eventRecorder.llmRequest(runId, stepId, iter, model, b.toString(), connId);
        } catch (RuntimeException ignore) { /* fire-and-forget */ }
    }

    /** 청크 LLM 응답 후 — 결과 본문을 LLM_RESPONSE 로(화면 본문 채움). */
    private void emitChunkResponse(UUID runId, String stepId, Integer iter, String model, String connId,
                                   LargeInputChunk chunk, int total, LLMResponse resp,
                                   Map<String, Object> structured, long durationMs) {
        if (runId == null) return;
        int inTok = resp.usage() != null ? resp.usage().inputTokens() : 0;
        int outTok = resp.usage() != null ? resp.usage().outputTokens() : 0;
        String finish = resp.finishReason() != null ? resp.finishReason().name() : null;
        String body = "✅ 청크 " + (chunk.chunkIndex() + 1) + "/" + total
                + " (페이지 " + chunk.pageRange() + ") 완료\n\n"
                + (structured != null ? safeJson(structured) : resp.textContent());
        try {
            eventRecorder.llmResponse(runId, stepId, iter, model, inTok, outTok, finish, durationMs,
                    null, null, null, body, connId);
        } catch (RuntimeException ignore) { /* fire-and-forget */ }
    }

    /** 청크 실패 — 사유를 LLM_RESPONSE 로(빈칸 대신 표시). 마지막 시도면 FAILED 명시. */
    private void emitChunkFailure(UUID runId, String stepId, Integer iter, String model, String connId,
                                  LargeInputChunk chunk, int total, int attempt, int maxAttempts,
                                  String reason, long durationMs) {
        if (runId == null) return;
        boolean last = attempt >= maxAttempts;
        String body = (last ? "❌ 청크 " : "⚠️ 청크 ") + (chunk.chunkIndex() + 1) + "/" + total
                + " (페이지 " + chunk.pageRange() + ") "
                + (last ? "실패" : "재시도 예정 (" + attempt + "/" + maxAttempts + ")")
                + "\n사유: " + (reason != null ? reason : "(미상)");
        try {
            eventRecorder.llmResponse(runId, stepId, iter, model, 0, 0,
                    last ? "FAILED" : "RETRY", durationMs, null, null, null, body, connId);
        } catch (RuntimeException ignore) { /* fire-and-forget */ }
    }

    /** 청크 프롬프트 본문 상한(자). 이미지 청크는 안내문뿐이라 전문, 텍스트 청크는 첫 N자까지 노출.
     *  1000 이면 화면에서 펼쳐도 잘려 의미 파악 불가였음(CR-120 후속) → 16KB 로 완화. */
    private static final int PROMPT_PREVIEW_MAX = 16384;

    /** userBlocks 에서 텍스트 프롬프트만 추려 미리보기(이미지 블록은 [image] 로 요약). */
    private static String promptPreview(List<ContentBlock> blocks) {
        StringBuilder sb = new StringBuilder();
        int images = 0;
        for (ContentBlock b : blocks) {
            if (b instanceof ContentBlock.Text t) sb.append(t.text()).append("\n");
            else images++;
        }
        if (images > 0) sb.append("[이미지 ").append(images).append("장 첨부]");
        String s = sb.toString();
        if (s.length() <= PROMPT_PREVIEW_MAX) return s;
        // 초과분은 "…(이하 생략, 총 N자)" 로 명시 — 잘렸다는 사실과 원본 길이를 사람이 알 수 있게.
        return s.substring(0, PROMPT_PREVIEW_MAX) + "\n…(이하 생략, 총 " + s.length() + "자)";
    }

    private static String safeJson(Map<String, Object> m) {
        try { return MAPPER.writerWithDefaultPrettyPrinter().writeValueAsString(m); }
        catch (Exception e) { return String.valueOf(m); }
    }

    /**
     * 청크 → USER 메시지 블록. 텍스트형은 프롬프트 {{chunk}} 에 텍스트 삽입,
     * 이미지형은 프롬프트 텍스트 블록 + 페이지 이미지 블록들을 멀티모달로 조립.
     */
    private List<ContentBlock> buildChunkBlocks(LargeInputChunk chunk, String promptTemplate,
                                                byte[] pdfBytes, String sourceFilePath) {
        if (chunk.type() == LargeInputChunk.Type.TEXT) {
            String prompt = promptTemplate.replace("{{chunk}}", chunk.text() != null ? chunk.text() : "");
            return List.of(new ContentBlock.Text(prompt));
        }
        // IMAGE: 프롬프트(자리표시자는 안내문으로 치환) + 페이지 이미지들
        String prompt = promptTemplate.replace("{{chunk}}",
                "[document pages " + chunk.pageRange() + " are attached below as images]");
        List<ContentBlock> blocks = new ArrayList<>();
        blocks.add(new ContentBlock.Text(prompt));
        for (PdfVisionPage page : renderPages(pdfBytes, sourceFilePath, chunk)) {
            blocks.add(ContentBlock.Image.ofBase64(page.mediaType(), page.base64()));
        }
        if (blocks.size() == 1) {
            throw new IllegalStateException("chunk[" + chunk.chunkIndex() + "] "
                    + chunk.pageRange() + ": no page images rendered");
        }
        return blocks;
    }

    private record PdfVisionPage(String mediaType, String base64) {}

    private List<PdfVisionPage> renderPages(byte[] pdfBytes, String sourceFilePath, LargeInputChunk chunk) {
        int maxPages = chunk.pageEnd() - chunk.pageStart() + 1;
        // CR-120: 작업장 공유 경로가 있으면 BE 가 poppler(pdftoppm)를 직접 호출해 렌더한다.
        //   사이드카 MCP/SSE 왕복·base64 응답(청크당 ~27MB)·단일세션 동시호출 race(180초 timeout 진범)가
        //   전부 사라진다(렌더는 어차피 poppler 가 하는 일, 바이너리는 BE 컨테이너에 이미 있음).
        //   경로가 없으면(attachment 바이트 등 디스크 파일 부재) 기존 사이드카 base64 폴백.
        Map<String, Object> r = (sourceFilePath != null && !sourceFilePath.isBlank())
                ? popplerRenderer.pdfToImages(sourceFilePath, chunk.pageRange(), imageDpi, maxPages)
                : ragClient.pdfToImages(Base64.getEncoder().encodeToString(pdfBytes),
                        chunk.pageRange(), imageDpi, maxPages);
        if (!Boolean.TRUE.equals(r.get("success")) || !(r.get("images") instanceof List<?> images)) {
            return List.of();
        }
        List<PdfVisionPage> out = new ArrayList<>();
        for (Object o : images) {
            if (o instanceof Map<?, ?> img && img.get("data") instanceof String data) {
                String mt = img.get("media_type") instanceof String s ? s : "image/jpeg";
                out.add(new PdfVisionPage(mt, data));
            }
        }
        return out;
    }

    // ─── LLM 호출 (멀티모달 USER 블록 지원) ──────────────────────────────────

    /**
     * 청크/Reduce LLM 호출. {@code sessionId} 는 CLI 어댑터의 좀비 워커 정리(CR-109/114) 키 —
     * 결정적 청크별 id 를 넣어 호출 후 {@link LLMAdapter#cleanupSession}(CLI 만 동작)으로 워커를 닫는다.
     * LLM API 어댑터는 cleanupSession 이 no-op 이라 무해.
     */
    private Called callLlm(StepLlm llm, String system, List<ContentBlock> userBlocks,
                           Map<String, Object> responseSchema, int maxTokens, String sessionId, String workspacePath,
                           java.util.function.BiConsumer<String, String> beforeCall) {
        if (llm.groupId == null) {
            if (beforeCall != null) beforeCall.accept(llm.connectionId, llm.resolvedModel);
            return new Called(callLlmOn(llm.adapter, llm.resolvedModel, system, userBlocks, responseSchema,
                    maxTokens, sessionId, workspacePath), llm.connectionId, llm.resolvedModel);
        }
        return groupSelector.execute(llm.groupId, llm.pinKey, connId -> {
            String memberModel = connectionAdapterFactory.resolveModel(connId, llm.model);
            if (beforeCall != null) beforeCall.accept(connId, memberModel);
            LLMResponse resp = callLlmOn(connectionAdapterFactory.getAdapter(connId), memberModel, system, userBlocks,
                    responseSchema, maxTokens, sessionId, workspacePath);
            llm.lastConnectionId = connId;
            return new Called(resp, connId, memberModel);
        });
    }

    private LLMResponse callLlmOn(LLMAdapter adapter, String resolvedModel, String system,
                                  List<ContentBlock> userBlocks, Map<String, Object> responseSchema,
                                  int maxTokens, String sessionId, String workspacePath) {
        List<UnifiedMessage> messages = new ArrayList<>();
        if (system != null && !system.isBlank()) {
            messages.add(UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, system));
        }
        messages.add(UnifiedMessage.ofUserContent(userBlocks));
        ModelConfig cfg = new ModelConfig(null, maxTokens, null, null, null, null);
        // workingDirectory 전파: CLI 어댑터면 worker cwd 가 run 작업장(쓰기 가능)이 된다.
        // 누락 시 cwd=default(/app, 쓰기 불가) → CLI 가 자율적으로 결과를 Write 하려다 EACCES 로 깨지고
        // 그 재시도/실패가 "Client failed to initialize calling tool"/turn timeout 으로 번졌다(실측).
        // NATIVE 자율성은 그대로 두고 쓰기 가능한 cwd 만 준다. API 어댑터는 이 필드를 무시한다.
        LLMRequest request = new LLMRequest(resolvedModel, messages, null, cfg, false, sessionId, null,
                responseSchema, workspacePath);
        try {
            return adapter.chat(request).get();
        } catch (Exception e) {
            throw new RuntimeException("LLM call failed: " + e.getMessage(), e);
        } finally {
            // CLI 어댑터면 이 청크 전용 워커를 결정적으로 닫는다(좀비 누수 차단). API 어댑터는 no-op.
            if (sessionId != null && !sessionId.isBlank()) {
                try {
                    adapter.cleanupSession(sessionId);
                } catch (RuntimeException ce) {
                    log.warn("CR-120: cleanupSession 실패(sessionId={}): {}", sessionId, ce.getMessage());
                }
            }
        }
    }

    /**
     * 청크 결과 → reduce 입력 fragment. structured_data 가 있으면 텍스트와 함께 JSON 으로 직렬화해
     * reduce 가 구조를 잃지 않게 한다. structured 없으면 텍스트 그대로.
     */
    private String fragmentOf(ChunkRun run) {
        if (run.structured != null && !run.structured.isEmpty()) {
            try {
                String json = MAPPER.writeValueAsString(run.structured);
                String text = run.text != null && !run.text.isBlank() ? run.text + "\n" : "";
                return text + json;
            } catch (Exception e) {
                log.warn("CR-120: chunk structured 직렬화 실패(idx={}) — 텍스트로 폴백: {}",
                        run.chunk.chunkIndex(), e.getMessage());
            }
        }
        return run.text != null ? run.text : "";
    }

    /**
     * 최종 머지 텍스트를 output_schema 로 한 번 더 구조화 호출 → 진짜 Map.
     * 청크는 structured 인데 reduce 산출물이 텍스트가 되던 갭(A1)을 메운다. 실패하면 null(텍스트 폴백).
     */
    private Map<String, Object> reduceToStructured(StepLlm llm, String system,
                                                   String mergedText, Map<String, Object> responseSchema,
                                                   String sessionId, String workspacePath) {
        String prompt = "Convert the following consolidated analysis into the required structured output. "
                + "Preserve every item faithfully — do not drop or invent.\n\n" + mergedText;
        try {
            LLMResponse resp = callLlm(llm, system,
                    List.of(new ContentBlock.Text(prompt)), responseSchema, reduceMaxTokens, sessionId, workspacePath,
                    null).response();
            return extractStructured(resp);
        } catch (RuntimeException e) {
            log.warn("CR-120: reduce 구조화 호출 실패 — 텍스트 결과로 폴백: {}", e.getMessage());
            return null;
        }
    }

    /** Reduce 콜백용 텍스트 전용 호출. */
    private String callLlmText(StepLlm llm, String system, String prompt,
                               Map<String, Object> responseSchema, int maxTokens, String sessionId,
                               String workspacePath) {
        return callLlm(llm, system, List.of(new ContentBlock.Text(prompt)), responseSchema, maxTokens,
                sessionId, workspacePath, null).response().textContent();
    }

    // ─── 소스 로딩 ────────────────────────────────────────────────────────────

    private LargeInputSource loadSource(WorkflowStep step, Map<String, Object> config, StepContext context) {
        String sourceFile = str(config.get("source_file"), null);
        String inlineInput = str(config.get("input"), null);

        if (sourceFile != null && !sourceFile.isBlank()) {
            String trimmed = sourceFile.trim();
            // source_file 은 두 형태를 받는다:
            //  ① attachment_id(UUID) → AttachmentService 로 세션 소유 attachment 바이트 로드
            //  ② 작업장 경로 → whitelist 검증 후 BE 가 직접 읽기 (ParseDocumentTool file_path 패턴)
            // 운영 워크플로우(opportunity-analysis)가 download 한 작업장 파일 경로를 그대로 쓰게 하기 위함.
            return isUuid(trimmed)
                    ? loadAttachment(UUID.fromString(trimmed), context)
                    : loadWorkspaceFile(step, trimmed, context);
        }
        if (inlineInput != null) {
            return new LargeInputSource("inline", "text/plain", null, inlineInput, null);
        }
        throw new IllegalArgumentException("LARGE_INPUT step '" + step.id()
                + "': either source_file (attachment_id or workspace path) or input (inline text) is required");
    }

    /** ① attachment_id 경로 — 세션 소유 attachment 바이트 로드. */
    private LargeInputSource loadAttachment(UUID attachmentId, StepContext context) {
        ChatAttachmentEntity att = attachmentService.loadOwned(attachmentId, context.sessionId());
        byte[] bytes = attachmentService.readBytes(att);
        String mime = att.getMediaType();
        return pickLoader(mime).load(attachmentId.toString(), mime, bytes);
    }

    /**
     * ② 작업장 경로 경로 — whitelist 검증 후 BE 가 직접 읽는다(ParseDocumentTool file_path 패턴).
     * mime 메타가 없으므로 확장자로 추론. 운영 download_attachments 가 떨군 작업장 파일을 그대로 분석.
     */
    private LargeInputSource loadWorkspaceFile(WorkflowStep step, String rawPath, StepContext context) {
        // run 격리 작업장({base}/{tenant}/runs/{runId}, StepContext.workspacePath)을 base 로 우선 사용.
        // TOOL_CALL(download_attachments)/AGENT_CALL 이 파일을 떨구는 run 디렉토리와 동일하게 맞춰,
        // 글로벌 base(/data/workspace)에서 못 찾던 버그(CR-120)를 해소. null=하위호환 폴백.
        String wsPath = context == null ? null : context.workspacePath();
        Path base = (wsPath != null && !wsPath.isBlank())
                ? Path.of(wsPath)
                : Path.of(workspaceProperties.getBase());
        Path p = Path.of(rawPath);
        // 상대경로면 작업장 base 기준으로 해석(예: "attachments/x.pdf" → <base>/attachments/x.pdf)
        Path abs = (p.isAbsolute() ? p : base.resolve(p)).toAbsolutePath().normalize();
        String sessionId = context == null ? null : context.sessionId();
        if (!workspaceProperties.isInsideTenantFolder(abs, TenantContext.getTenantId(), sessionId)) {
            throw new IllegalArgumentException("LARGE_INPUT step '" + step.id()
                    + "': source_file path is outside workspace whitelist: " + abs);
        }
        if (!Files.isReadable(abs)) {
            throw new IllegalArgumentException("LARGE_INPUT step '" + step.id()
                    + "': source_file not found or unreadable in workspace: " + abs);
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(abs);
        } catch (IOException e) {
            throw new IllegalStateException("LARGE_INPUT step '" + step.id()
                    + "': failed to read workspace file " + abs + ": " + e.getMessage(), e);
        }
        String mime = guessMimeFromName(abs.getFileName().toString());
        // CR-120: 작업장 파일은 사이드카가 공유 볼륨에서 직접 읽을 수 있으므로 절대경로를 입힌다.
        // → PDF 분해/렌더가 base64 통째 전송 대신 file_path 호출을 쓴다(전송량 0).
        return pickLoader(mime).load(abs.toString(), mime, bytes).withFilePath(abs.toString());
    }

    private SourceLoader pickLoader(String mime) {
        return sourceLoaders.stream()
                .filter(l -> l.supports(mime)).findFirst()
                .orElseThrow(() -> new IllegalStateException("LARGE_INPUT: no SourceLoader for mime " + mime));
    }

    private static boolean isUuid(String s) {
        try {
            UUID.fromString(s);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 확장자 → MIME (MVP: PDF만 분해 지원, 그 외는 일반 타입으로 두고 SourceLoader 가 거름). */
    private static String guessMimeFromName(String name) {
        String lower = name.toLowerCase();
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".txt")) return "text/plain";
        if (lower.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        return "application/octet-stream";
    }

    private boolean isLikelyLarge(LargeInputSource source) {
        if (source.bytes() != null) return source.bytes().length > 20 * 1024 * 1024; // >20MB raw
        if (source.inlineText() != null) return source.inlineText().length() > 100_000;
        return false;
    }

    private LargeInputJobEntity newJob(StepContext context, WorkflowStep step, String actionId,
                                       LargeInputSource source) {
        LargeInputJobEntity job = new LargeInputJobEntity();
        job.setJobId(UUID.randomUUID());
        job.setRunId(parseUuid(context.workflowRunId()));
        job.setStepId(step.id());
        job.setAnalysisAction(actionId);
        job.setSourceRef(source.sourceId());
        return job;
    }

    // ─── 어댑터/모델 해석 (LlmCallStepExecutor 패턴) ──────────────────────────

    private LLMAdapter resolveAdapter(String connectionId, String model) {
        if (connectionId != null && !connectionId.isBlank()) {
            return connectionAdapterFactory.getAdapter(connectionId);
        }
        String resolvedModel = modelRouter.resolveModelId(model);
        return modelRouter.route(new LLMRequest(resolvedModel, List.of()));
    }

    private String resolveModel(String connectionId, String model) {
        if (connectionId != null && !connectionId.isBlank()) {
            return connectionAdapterFactory.resolveModel(connectionId, model);
        }
        return modelRouter.resolveModelId(model);
    }

    private Map<String, Object> extractStructured(LLMResponse resp) {
        return resp.content().stream()
                .filter(b -> b instanceof ContentBlock.Structured)
                .map(b -> ((ContentBlock.Structured) b).data())
                .findFirst().orElse(null);
    }

    // ─── 헬퍼 ────────────────────────────────────────────────────────────────

    private static UUID parseUuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            // workflowRunId 가 UUID 형식이 아니면 결정적 UUID 로 매핑(추적용)
            return UUID.nameUUIDFromBytes((s != null ? s : "").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private List<String> asStringList(Object v, StepContext context) {
        Object resolved = context.resolveObject(v);
        Object use = resolved != null ? resolved : v;
        if (use instanceof List<?> list) {
            List<String> out = new ArrayList<>(list.size());
            for (Object o : list) if (o != null) out.add(o.toString());
            return out;
        }
        return List.of();
    }

    private static String preview(String s) {
        if (s == null) return "";
        return s.length() <= 200 ? s : s.substring(0, 200) + "…";
    }

    private static String str(Object v, String def) {
        return v == null || v.toString().isBlank() ? def : v.toString();
    }

    private static int asInt(Object v, int def) {
        if (v instanceof Number n) return n.intValue();
        if (v == null) return def;
        try { return Integer.parseInt(v.toString().trim()); } catch (NumberFormatException e) { return def; }
    }

    private static boolean asBool(Object v, boolean def) {
        if (v instanceof Boolean b) return b;
        if (v == null) return def;
        return Boolean.parseBoolean(v.toString().trim());
    }
}
