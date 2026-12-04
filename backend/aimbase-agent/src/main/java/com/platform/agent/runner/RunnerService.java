package com.platform.agent.runner;

import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.UnifiedMessage;
import com.platform.runner.claudecli.ClaudeCliCommandBuilder;
import com.platform.runner.claudecli.ClaudeCliException;
import com.platform.runner.claudecli.ClaudeCliWorker;
import com.platform.runner.claudecli.ClaudeCliWorkerPool;
import com.platform.runner.claudecli.TurnTimeout;
import com.platform.runner.codexcli.CodexCliWorker;
import com.platform.runner.codexcli.CodexCliWorkerPool;
import com.platform.runner.codexcli.CodexCliCommand;
import com.platform.runner.codexcli.CodexMcpServers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * CR-071 Phase 2: ClaudeCliRunner 서비스 — Worker Pool 위 thin 래퍼.
 *
 * <p>RunnerController 가 호출. 메시지 시퀀스를 Worker 의 turnFirst / turn 으로 매핑.
 *
 * <p>같은 {@code runId} 의 연속 호출은 같은 Worker 재사용 — Worker 가 CLI 세션을 유지한다.
 */
public class RunnerService {

    private static final Logger log = LoggerFactory.getLogger(RunnerService.class);

    /** CR-192: RunnerProperties.maxTurnTimeoutSeconds 기본값과 같다. */
    static final long DEFAULT_MAX_TURN_TIMEOUT_SECONDS = 3600L;

    private final ClaudeCliWorkerPool workerPool;
    /** CR-210: Codex 일꾼 묶음. null 이면 이 실행기는 Codex 요청을 받지 않는다. */
    private final CodexCliWorkerPool codexPool;
    private final String defaultModel;
    /** CR-192: 요청 턴 시한의 상한. null 이면 상한 없음(BIZ-310). */
    private final Duration maxTurnTimeout;


    public RunnerService(ClaudeCliWorkerPool workerPool, String defaultModel) {
        this(workerPool, null, defaultModel, DEFAULT_MAX_TURN_TIMEOUT_SECONDS);
    }

    public RunnerService(ClaudeCliWorkerPool workerPool, String defaultModel, long maxTurnTimeoutSeconds) {
        this(workerPool, null, defaultModel, maxTurnTimeoutSeconds);
    }

    public RunnerService(ClaudeCliWorkerPool workerPool, CodexCliWorkerPool codexPool, String defaultModel) {
        this(workerPool, codexPool, defaultModel, DEFAULT_MAX_TURN_TIMEOUT_SECONDS);
    }

    public RunnerService(ClaudeCliWorkerPool workerPool, CodexCliWorkerPool codexPool, String defaultModel,
                         long maxTurnTimeoutSeconds) {
        this.workerPool = workerPool;
        this.codexPool = codexPool;
        this.defaultModel = defaultModel;
        this.maxTurnTimeout = maxTurnTimeoutSeconds > 0 ? Duration.ofSeconds(maxTurnTimeoutSeconds) : null;
    }

    /**
     * CR-192: 요청 하나의 턴 시한을 정한다(BIZ-310). 요청을 받은 때 부른다. 요청이 시한을 싣지 않았으면 null 이고
     * 일꾼은 설정값을 턴 시작부터 센다. 실은 시한은 지금부터 세고, 상한보다 길면 상한으로 줄인다.
     */
    public TurnTimeout turnTimeoutFor(LLMRequest request) {
        return turnTimeoutFor(request, System.currentTimeMillis());
    }

    TurnTimeout turnTimeoutFor(LLMRequest request, long receivedAtMs) {
        Duration asked = request.turnTimeout();
        if (asked == null || asked.isZero() || asked.isNegative()) return null;
        Duration limit = asked;
        if (maxTurnTimeout != null && asked.compareTo(maxTurnTimeout) > 0) {
            log.warn("run={} 요청 턴 시한 {}초가 상한 {}초보다 길어 상한으로 줄입니다",
                    request.sessionId(), asked.toSeconds(), maxTurnTimeout.toSeconds());
            limit = maxTurnTimeout;
        }
        log.info("run={} 요청 턴 시한 {}초, 받은 때부터 셉니다", request.sessionId(), limit.toSeconds());
        return new TurnTimeout(limit, receivedAtMs);
    }

    /**
     * CR-210: Codex 일꾼 한 턴. 모델이 비면 Codex 계정의 기본 모델로 돌고 Claude 기본 모델로 바꾸지 않는다.
     * 도구 방식은 AIMBASE 만이다(비면 AIMBASE). 실패하면 프로세스는 이미 끝났고 대화는 남겨 재시도(CR-106)가 잇는다.
     *
     * @param deltaConsumer null 이 아니면 턴이 끝날 때 답을 한 조각으로 넘긴다
     */
    public LLMResponse chatCodex(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                 String configDir, String systemPromptOverride, List<String> allowedTools,
                                 Consumer<String> deltaConsumer,
                                 Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer) {
        return chatCodex(request, toolMode, configDir, systemPromptOverride, allowedTools,
                deltaConsumer, observeConsumer, turnTimeoutFor(request));
    }

    /**
     * CR-192: 요청을 받은 때 {@link #turnTimeoutFor} 로 정한 턴 시한을 Claude 일꾼과 같이 받는다(BIZ-310).
     * null 이면 일꾼 설정값을 턴 시작부터 센다.
     */
    public LLMResponse chatCodex(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                 String configDir, String systemPromptOverride, List<String> allowedTools,
                                 Consumer<String> deltaConsumer,
                                 Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                 TurnTimeout turnTimeout) {
        return chatCodex(request, toolMode, configDir, systemPromptOverride, allowedTools, deltaConsumer,
                observeConsumer, turnTimeout, null);
    }

    /** CR-217: 회사 요청의 도구 토큰(BIZ-324)을 넘기는 오버로드. Codex 는 턴마다 MCP 항목을 실어 일꾼을 갈지 않는다. */
    public LLMResponse chatCodex(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                 String configDir, String systemPromptOverride, List<String> allowedTools,
                                 Consumer<String> deltaConsumer,
                                 Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                 TurnTimeout turnTimeout, String mcpTenantToken) {
        if (codexPool == null) {
            throw new ClaudeCliException("codex engine is not configured on this runner");
        }
        String runId = request.sessionId();
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("run_id (sessionId) required");
        }
        if (toolMode != null && toolMode != ClaudeCliCommandBuilder.ToolMode.AIMBASE) {
            throw new ClaudeCliException(CodexCliWorker.rejectToolMode(toolMode.name()));
        }
        CodexCliWorker.TurnSettings settings;
        try {
            // CR-212: 워크플로우 LLM_CALL 은 도구 없이 한 번 답한다. 서버 MCP 항목을 붙이지 않는다(BIZ-308).
            // CR-215: 회사 시스템 조회 범위를 연 단계만 통로 항목 하나를 붙인다.
            List<CodexCliCommand.McpServer> servers = LLMRequest.TOOL_CHOICE_NONE.equals(request.toolChoice())
                    ? CodexMcpServers.dataOnly(codexPool.config().mcpConfigJson(), runId,
                            request.dataSessionId(), request.channelTools())
                    : CodexMcpServers.from(codexPool.config().mcpConfigJson(), request.workingDirectory(),
                            request.skillSet(), runId, request.dataSessionId(), request.channelTools(), allowedTools,
                            mcpTenantToken);
            settings = new CodexCliWorker.TurnSettings(servers, request.workingDirectory(), systemPromptOverride);
        } catch (IllegalStateException e) {
            // BIZ-123: 스킬 지정에 서버 항목이 없으면 시작하지 않는다. 사유가 api 에 닿게 CLI 실패로 올린다.
            throw new ClaudeCliException(e.getMessage(), e);
        }
        CodexCliWorker worker = codexPool.acquire(runId, request.model(), configDir);
        try {
            return worker.turn(request.messages(), settings, deltaConsumer, observeConsumer, turnTimeout);
        } finally {
            worker.unlease();
        }
    }

    public LLMResponse chat(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                            String configDir, String systemPromptOverride) {
        return chat(request, toolMode, configDir, systemPromptOverride, null);
    }

    /** CR-104: allowedTools(원본 도구명) 전달 오버로드. */
    public LLMResponse chat(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                            String configDir, String systemPromptOverride, List<String> allowedTools) {
        return chat(request, toolMode, configDir, systemPromptOverride, allowedTools, false);
    }

    /** CR-117: disallowSubagent(CLI 본체 Agent 서브에이전트 차단) 전달 오버로드. */
    public LLMResponse chat(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                            String configDir, String systemPromptOverride, List<String> allowedTools,
                            boolean disallowSubagent) {
        return chat(request, toolMode, configDir, systemPromptOverride, allowedTools, disallowSubagent, null);
    }

    /** CR-175: 깊게 생각하기(null 이면 손대지 않음) 전달 오버로드. */
    public LLMResponse chat(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                            String configDir, String systemPromptOverride, List<String> allowedTools,
                            boolean disallowSubagent, Boolean thinking) {
        return chat(request, toolMode, configDir, systemPromptOverride, allowedTools, disallowSubagent, thinking,
                turnTimeoutFor(request));
    }

    /** CR-192: 요청을 받은 때 {@link #turnTimeoutFor} 로 정한 턴 시한을 넘기는 오버로드. null 이면 일꾼 설정값. */
    public LLMResponse chat(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                            String configDir, String systemPromptOverride, List<String> allowedTools,
                            boolean disallowSubagent, Boolean thinking, TurnTimeout turnTimeout) {
        return chat(request, toolMode, configDir, systemPromptOverride, allowedTools, disallowSubagent, thinking,
                turnTimeout, null);
    }

    /** CR-217: 회사 요청의 도구 토큰(BIZ-324)을 넘기는 오버로드. null 이면 실행기 설정의 인증 그대로다. */
    public LLMResponse chat(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                            String configDir, String systemPromptOverride, List<String> allowedTools,
                            boolean disallowSubagent, Boolean thinking, TurnTimeout turnTimeout,
                            String mcpTenantToken) {
        return runTurn(request, toolMode, configDir, systemPromptOverride, null, allowedTools, null,
                disallowSubagent, thinking, null, turnTimeout, mcpTenantToken);
    }

    public LLMResponse chatStream(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                  String configDir, String systemPromptOverride,
                                  Consumer<String> deltaConsumer) {
        return chatStream(request, toolMode, configDir, systemPromptOverride, deltaConsumer, null);
    }

    /** CR-104: allowedTools(원본 도구명) 전달 오버로드. */
    public LLMResponse chatStream(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                  String configDir, String systemPromptOverride,
                                  Consumer<String> deltaConsumer, List<String> allowedTools) {
        return runTurn(request, toolMode, configDir, systemPromptOverride, deltaConsumer, allowedTools, null, false,
                null, null, turnTimeoutFor(request), null);
    }

    /** CR-108: 도구 관찰 실시간 콜백(observeConsumer) 전달 오버로드. */
    public LLMResponse chatStream(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                  String configDir, String systemPromptOverride,
                                  Consumer<String> deltaConsumer, List<String> allowedTools,
                                  Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer) {
        return chatStream(request, toolMode, configDir, systemPromptOverride,
                deltaConsumer, allowedTools, observeConsumer, false);
    }

    /** CR-117: disallowSubagent(CLI 본체 Agent 서브에이전트 차단) 전달 오버로드. */
    public LLMResponse chatStream(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                  String configDir, String systemPromptOverride,
                                  Consumer<String> deltaConsumer, List<String> allowedTools,
                                  Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                  boolean disallowSubagent) {
        return chatStream(request, toolMode, configDir, systemPromptOverride,
                deltaConsumer, allowedTools, observeConsumer, disallowSubagent, null, null);
    }

    /** CR-175: 깊게 생각하기(null 이면 손대지 않음)와 생각 내용 콜백 전달 오버로드. */
    public LLMResponse chatStream(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                  String configDir, String systemPromptOverride,
                                  Consumer<String> deltaConsumer, List<String> allowedTools,
                                  Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                  boolean disallowSubagent, Boolean thinking, Consumer<String> thinkingConsumer) {
        return chatStream(request, toolMode, configDir, systemPromptOverride, deltaConsumer, allowedTools,
                observeConsumer, disallowSubagent, thinking, thinkingConsumer, turnTimeoutFor(request));
    }

    /** CR-192: 요청을 받은 때 {@link #turnTimeoutFor} 로 정한 턴 시한을 넘기는 오버로드. null 이면 일꾼 설정값. */
    public LLMResponse chatStream(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                  String configDir, String systemPromptOverride,
                                  Consumer<String> deltaConsumer, List<String> allowedTools,
                                  Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                  boolean disallowSubagent, Boolean thinking, Consumer<String> thinkingConsumer,
                                  TurnTimeout turnTimeout) {
        return chatStream(request, toolMode, configDir, systemPromptOverride, deltaConsumer, allowedTools,
                observeConsumer, disallowSubagent, thinking, thinkingConsumer, turnTimeout, null);
    }

    /** CR-217: 회사 요청의 도구 토큰(BIZ-324)을 넘기는 오버로드. */
    public LLMResponse chatStream(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                  String configDir, String systemPromptOverride,
                                  Consumer<String> deltaConsumer, List<String> allowedTools,
                                  Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                  boolean disallowSubagent, Boolean thinking, Consumer<String> thinkingConsumer,
                                  TurnTimeout turnTimeout, String mcpTenantToken) {
        return runTurn(request, toolMode, configDir, systemPromptOverride,
                deltaConsumer, allowedTools, observeConsumer, disallowSubagent, thinking, thinkingConsumer, turnTimeout,
                mcpTenantToken);
    }

    /**
     * 진행 중인 run 의 워커를 강제 종료. Worker close + Pool 에서 invalidate.
     */
    public boolean cancel(String runId) {
        if (runId == null || runId.isBlank()) return false;
        try {
            workerPool.shutdownForRun(runId);
            if (codexPool != null) codexPool.shutdownForRun(runId);
            return true;
        } catch (Exception e) {
            log.warn("cancel({}) 실패: {}", runId, e.getMessage());
            return false;
        }
    }

    /**
     * CR-175: 사용자의 응답 중지. 답하고 있는 워커의 CLI 만 멈추고 워커는 남겨 대화를 잇는다.
     *
     * @return 멈춤을 보냈으면 true, 답하는 워커가 없으면 false
     */
    public boolean interrupt(String runId) {
        if (runId == null || runId.isBlank()) return false;
        int sent = workerPool.interruptRun(runId);
        if (codexPool != null) sent += codexPool.interruptRun(runId);
        return sent > 0;
    }

    /**
     * CR-121: 접두사로 시작하는 모든 run 의 워커를 일괄 종료한다. LARGE_INPUT 은 청크/재시도마다
     * runId(={parentRunId}-li-...)가 달라 pool 에 제각각 등록되므로, 부모 runId 접두사 하나로 모두 회수한다.
     *
     * @return 종료한 run(워커 그룹) 수
     */
    public int cancelByPrefix(String runIdPrefix) {
        if (runIdPrefix == null || runIdPrefix.isBlank()) return 0;
        try {
            int closed = workerPool.shutdownForRunPrefix(runIdPrefix);
            if (codexPool != null) closed += codexPool.shutdownForRunPrefix(runIdPrefix);
            if (closed > 0) log.info("cancelByPrefix({}): {} run 워커 그룹 종료", runIdPrefix, closed);
            return closed;
        } catch (Exception e) {
            log.warn("cancelByPrefix({}) 실패: {}", runIdPrefix, e.getMessage());
            return 0;
        }
    }

    public int activeRunCount() {
        return workerPool.activeRunCount() + (codexPool != null ? codexPool.activeRunCount() : 0);
    }

    // ─── 내부 ─────────────────────────────────────────────────────────────

    private LLMResponse runTurn(LLMRequest request, ClaudeCliCommandBuilder.ToolMode toolMode,
                                String configDir, String systemPromptOverride,
                                Consumer<String> deltaConsumer, List<String> allowedTools,
                                Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                boolean disallowSubagent, Boolean thinking, Consumer<String> thinkingConsumer,
                                TurnTimeout turnTimeout, String mcpTenantToken) {
        String runId = request.sessionId();
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("run_id (sessionId) required");
        }
        String model = (request.model() != null && !request.model().isBlank())
                ? request.model() : defaultModel;
        // Pool 의 오버로드: spawn 시점에 systemPrompt/toolMode/allowedTools 모두 적용된다.
        // 같은 runId 재호출 시 Worker 가 이미 살아있으면 세 인자는 무시 (Pool 정책 — run 단위 도구 집합 고정).
        // CR-104: allowedTools = 호출의 도구 목록(원본명) → Worker 가 mcp__aimbase-server__ 변환 후 --allowedTools.
        // CR-147: 단계가 고정한 스킬과 판은 Worker 가 MCP 머리글로 서버에 돌려준다(BIZ-123).
        ClaudeCliWorker worker = workerPool.getOrCreateMain(
                runId, model, configDir, systemPromptOverride, toolMode, allowedTools,
                request.workingDirectory(), disallowSubagent, request.skillSet(), request.dataSessionId(),
                request.channelTools(), mcpTenantToken);

        // CR-173: 첫 턴 여부는 워커에 묶는다. 유휴 회수나 실행기 전체 상한의 자리 내기로 워커가 새로 뜨면
        // 그 워커는 앞 대화를 모르므로 api 가 보낸 대화 전체를 다시 넣어야 한다.
        boolean isFirst = worker.claimFirstTurn();
        List<UnifiedMessage> messages = request.messages();

        try {
            // CR-108: deltaConsumer 또는 observeConsumer 중 하나라도 있으면 스트림 경로
            // (observeConsumer 만 있어도 turn 도중 도구 관찰을 실시간 흘려야 하므로).
            if (deltaConsumer != null || observeConsumer != null || thinkingConsumer != null) {
                return worker.turnStream(messages, isFirst, deltaConsumer, observeConsumer, thinkingConsumer, thinking,
                        turnTimeout);
            }
            if (isFirst) {
                return worker.turnFirst(messages, thinking, turnTimeout);
            }
            // CR-178: 마지막 질문만 넘기면 이번 질문 몫 시스템 지시가 빠진다. 대화째 넘기고 워커가 스트리밍과 같은 규칙으로 자른다.
            if (messages == null || messages.isEmpty()) {
                throw new IllegalArgumentException("messages empty");
            }
            return worker.turn(messages, thinking, turnTimeout);
        } catch (RuntimeException e) {
            // CR-109: 예외(특히 turn timeout = ClaudeCliTimeoutException) 시 worker 를 닫는다.
            // 닫지 않으면 살아있는 claude CLI 프로세스가 누수된다(운영 좀비 누적). shutdownForRun 이
            // runs 맵에서 RunWorkers 를 제거 + 모든 worker.close() 까지 수행하므로, 다음 호출은
            // getOrCreateMain 에서 새 worker 로 재초기화된다(재시도 가능).
            try {
                workerPool.shutdownForRun(runId);
            } catch (Exception ce) {
                log.warn("runTurn 예외 정리 중 shutdownForRun({}) 실패: {}", runId, ce.getMessage());
            }
            throw e;
        } finally {
            worker.unlease();
        }
    }

    /**
     * 헬퍼: dto 페이로드(role/content Map 리스트) 를 UnifiedMessage 리스트로 변환.
     * Controller 에서 사용. content 는 텍스트 한 줄로 단순화 (멀티모달은 Phase 4 어댑터에서 처리).
     */
    public static List<UnifiedMessage> mapMessages(List<Map<String, Object>> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        return raw.stream().map(RunnerService::toUnified).toList();
    }

    private static UnifiedMessage toUnified(Map<String, Object> m) {
        String role = m.get("role") != null ? m.get("role").toString().toLowerCase() : "user";
        Object content = m.get("content");
        UnifiedMessage.Role r = switch (role) {
            case "system" -> UnifiedMessage.Role.SYSTEM;
            case "assistant" -> UnifiedMessage.Role.ASSISTANT;
            case "tool", "tool_result" -> UnifiedMessage.Role.TOOL_RESULT;
            default -> UnifiedMessage.Role.USER;
        };

        // CR-098: content 가 블록 배열(멀티모달)이면 ContentBlock 으로 복원, 문자열이면 텍스트(하위호환).
        if (content instanceof List<?> blocks && r == UnifiedMessage.Role.USER) {
            List<ContentBlock> restored = new ArrayList<>();
            for (Object o : blocks) {
                if (o instanceof Map<?, ?> blk) {
                    ContentBlock cb = toContentBlock(blk);
                    if (cb != null) restored.add(cb);
                }
            }
            if (!restored.isEmpty()) {
                return UnifiedMessage.ofUserContent(restored);
            }
        }

        String text = (content instanceof String s) ? s
                : (content == null ? "" : content.toString());
        UnifiedMessage message = UnifiedMessage.ofText(r, text);
        // CR-178: 서버가 이번 질문 몫이라고 표시한 시스템 지시. 이 칸을 모르는 옛 서버는 보내지 않는다.
        return Boolean.TRUE.equals(m.get("turn_scoped")) ? message.asTurnScoped() : message;
    }

    /**
     * CR-098: Anthropic content block(Map) → ContentBlock. base64 source 만. text/image/document 지원.
     */
    @SuppressWarnings("unchecked")
    private static ContentBlock toContentBlock(Map<?, ?> blk) {
        Object type = blk.get("type");
        if (type == null) return null;
        switch (type.toString()) {
            case "text" -> {
                Object t = blk.get("text");
                return new ContentBlock.Text(t != null ? t.toString() : "");
            }
            case "image" -> {
                Map<String, Object> src = (Map<String, Object>) blk.get("source");
                if (src == null) return null;
                return ContentBlock.Image.ofBase64(str(src.get("media_type")), str(src.get("data")));
            }
            case "document" -> {
                Map<String, Object> src = (Map<String, Object>) blk.get("source");
                if (src == null) return null;
                return ContentBlock.Document.ofBase64(str(src.get("media_type")), str(src.get("data")), null);
            }
            default -> {
                return null;
            }
        }
    }

    private static String str(Object o) {
        return o != null ? o.toString() : null;
    }
}
