package com.platform.mcp.server;

import com.platform.attachment.PdfVisionResolver;
import com.platform.hook.HookDecision;
import com.platform.hook.HookDispatcher;
import com.platform.hook.HookEvent;
import com.platform.hook.HookInput;
import com.platform.hook.HookOutput;
import com.platform.llm.adapter.RequestContext;
import com.platform.orchestrator.approval.ToolApprovalGate;
import com.platform.policy.TokenBucketRateLimiter;
import com.platform.tool.EnhancedToolExecutor;
import com.platform.tenant.TenantContext;
import com.platform.tool.ApprovalState;
import com.platform.tool.PermissionLevel;
import com.platform.tool.ToolContext;
import com.platform.tool.DataChannelTools;
import com.platform.tool.ToolExecutor;
import com.platform.tool.ToolMessageBlock;
import com.platform.tool.ToolRegistry;
import com.platform.tool.ToolResult;
import com.platform.tool.ToolResultRenderer;
import com.platform.tool.ValidationResult;
import io.modelcontextprotocol.spec.McpSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CR-072: 서버 MCP endpoint 의 도구 호출 디스패처.
 *
 * <p>{@link com.platform.tool.ToolCallHandler} 가 OrchestratorEngine 경로에서 적용하는 거버넌스
 * (Hook PRE/POST_TOOL_USE) 와 동일 패턴을 MCP 진입 경로에도 적용한다. CR-050 트레이드오프 계승:
 * max_iterations / Plan Mode / SESSION_END 등 풀세트 Hook 은 적용 불가.</p>
 *
 * <p>요청 컨텍스트:
 * <ul>
 *   <li>{@link TenantContext#getTenantId()} — ApiKeyAuthenticationFilter 가 채워둠</li>
 *   <li>{@link RequestContext#getAgentIdOrNull()} — AgentIdRequestFilter 가 채워둠 (선택)</li>
 *   <li>sessionId 는 헤더로 전달 안 됨 → "mcp:" prefix + agent-id 로 합성하거나 null 처리</li>
 * </ul>
 * </p>
 */
@Component
public class ServerMcpToolDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ServerMcpToolDispatcher.class);

    private final HookDispatcher hookDispatcher;
    private final TokenBucketRateLimiter rateLimiter;
    private final PdfVisionResolver pdfVisionResolver;
    private final ToolRegistry toolRegistry;
    private final ToolApprovalGate approvalGate;
    private final int rateLimitPerMinute;

    // CR-121: ToolRegistry 가 McpExposurePolicy 를 주입받으므로 @Lazy 로 순환 참조를 끊는다.
    public ServerMcpToolDispatcher(HookDispatcher hookDispatcher,
                                    TokenBucketRateLimiter rateLimiter,
                                    PdfVisionResolver pdfVisionResolver,
                                    @org.springframework.context.annotation.Lazy ToolRegistry toolRegistry,
                                    ToolApprovalGate approvalGate,
                                    @Value("${mcp.rate-limit.requests-per-minute:60}")
                                    int rateLimitPerMinute) {
        this.hookDispatcher = hookDispatcher;
        this.rateLimiter = rateLimiter;
        this.pdfVisionResolver = pdfVisionResolver;
        this.toolRegistry = toolRegistry;
        this.approvalGate = approvalGate;
        this.rateLimitPerMinute = rateLimitPerMinute;
    }

    /**
     * MCP tools/call 진입점.
     *
     * <p>흐름:
     * <ol>
     *   <li>도구 노출 레벨 재검증 (이중 방어)</li>
     *   <li>PRE_TOOL_USE Hook — BLOCK 시 isError</li>
     *   <li>도구 실행 ({@link McpToolConversion} 의 dispatch 와 동일하지만 Hook 인지)</li>
     *   <li>POST_TOOL_USE / POST_TOOL_USE_FAILURE Hook</li>
     *   <li>결과는 자르지 않는다. 크기 상한은 도구 목록에 적어 CLI 가 정한다(CR-153, BIZ-125)</li>
     * </ol>
     * </p>
     */
    public McpSchema.CallToolResult dispatch(String name, Map<String, Object> args) {
        // CR-146: 재연결은 같은 이름의 실행기를 새 연결로 바꿔 끼운다. 호출 때 지금 등록된 것을 쓴다.
        ToolExecutor tool = toolRegistry.getExecutor(name);
        if (tool == null) {
            log.warn("Server MCP: tool '{}' is no longer registered", name);
            return errorResult("Tool not available: " + name);
        }
        return dispatch(tool, name, args);
    }

    public McpSchema.CallToolResult dispatch(ToolExecutor tool, String name, Map<String, Object> args) {
        // CR-121: 노출 판정을 ToolRegistry.isCliExposed 단일 소스로 위임 — builtin 은 화이트리스트,
        // 외부 MCP·원격 에이전트 도구는 항상 통과(소비앱이 등록한 도구는 aimbase 화이트리스트로 통제하지 않음).
        // 이전엔 McpExposurePolicy 만 봐서 원격 도구가 노출돼도 실행 단계에서 차단됐다.
        if (!toolRegistry.isCliExposed(tool)) {
            log.warn("Server MCP: blocked non-CLI-exposed tool '{}'", name);
            return errorResult("Tool not exposed via MCP CLI channel");
        }
        return execute(tool, name, args, RequestContext.getChatSessionId());
    }

    /**
     * CR-183: aimbase-data 통로(/mcp-data). data_query 는 노출 목록에 없어 위 판정을 타지 않고 이 통로에서만
     * 부른다. 대화 세션은 워커가 실은 X-Aimbase-Session-Id 로 채워 첨부 소유를 확인하게 한다(BIZ-222).
     * CR-182: create_file 도 이 통로에 함께 싣는다. 통로에는 두 도구가 늘 등록돼 있으므로, 이번 CLI 에 연 도구는
     * 워커가 실은 X-Aimbase-Channel-Tools 로 가린다(BIZ-210).
     */
    public McpSchema.CallToolResult dispatchData(String name, Map<String, Object> args) {
        if (!DataChannelTools.decode(RequestContext.getChannelTools()).contains(name)) {
            log.warn("Server MCP data channel: blocked tool '{}'", name);
            return errorResult("Tool not available on data channel: " + name);
        }
        ToolExecutor tool = toolRegistry.getExecutor(name);
        if (tool == null) {
            return errorResult("Tool not available: " + name);
        }
        return execute(tool, name, args, RequestContext.getChatSessionId());
    }

    private McpSchema.CallToolResult execute(ToolExecutor tool, String name, Map<String, Object> args,
                                             String chatSessionId) {

        // Rate Limit (테넌트 단위, MCP 채널 한정 키 스코프). 익명 호출은 'anon' 으로 묶임.
        String tenantKey = "mcp:" + nonNullOrAnon(TenantContext.getTenantId());
        TokenBucketRateLimiter.RateLimitResult rl = rateLimiter.tryAcquire(tenantKey, rateLimitPerMinute);
        if (!rl.allowed()) {
            log.warn("Server MCP: rate limit exceeded for tool '{}' tenant={} ({}/{}, retry={}s)",
                    name, tenantKey, rl.current(), rl.limit(), rl.retryAfterSeconds());
            return errorResult("Rate limit exceeded; retry after " + rl.retryAfterSeconds() + "s");
        }

        String sessionId = resolveSessionId();
        Map<String, Object> safeArgs = args == null ? Map.of() : args;

        HookOutput preHook = hookDispatcher.dispatch(
                HookEvent.PRE_TOOL_USE,
                HookInput.of(HookEvent.PRE_TOOL_USE, sessionId, name, safeArgs),
                name);
        if (preHook != null && preHook.decision() == HookDecision.BLOCK) {
            log.info("Server MCP: tool '{}' BLOCKED by PRE_TOOL_USE hook (session={})", name, sessionId);
            return errorResult("Tool execution blocked by policy hook");
        }

        // CR-185 BIZ-241: MCP 로 온 호출은 ToolRegistry 를 거치지 않고 도구를 바로 실행하므로 여기서 따로 묻는다.
        // 대화 세션은 실행기가 실은 X-Aimbase-Session-Id 다. 없으면(워크플로우 단계, 옛 실행기) 묻지 않고 막는다.
        ToolApprovalGate.Verdict verdict = approvalGate.check(name, safeArgs, null, RequestContext.getChatSessionId());
        if (!verdict.proceed()) {
            log.info("Server MCP: tool '{}' not run by approval gate (session={})", name, sessionId);
            return errorResult(verdict.refusal());
        }

        String result;
        List<McpSchema.Content> mediaBlocks = List.of();
        try {
            if (tool instanceof EnhancedToolExecutor enhanced) {
                // CR-101: String execute() bridge 는 ToolResult.newMessages(PDF document/이미지 블록)를
                // 버린다 — parse_document PDF 비전 결과가 CLI 에 도달하지 못하는 원인.
                // ToolResult 를 직접 받아 텍스트는 bridge 와 동일하게 렌더하고(ToolResultRenderer),
                // newMessages 는 MCP 멀티모달 content 블록으로 변환해 같은 tool result 에 실어 보낸다.
                // CR-117: ToolContext.workspacePath 를 CLI 워커가 보낸 run 격리 cwd 로 채운다
                // (X-Aimbase-Workspace-Path 헤더 → RequestContext). 누락 시 null → minimal 동일(폴백 보존).
                ToolContext ctx = buildToolContext(chatSessionId);
                // CR-255: API 대화와 워크플로우가 거치는 입력 검사를 이 통로도 거친다.
                ValidationResult validation = enhanced.validateInput(safeArgs, ctx);
                if (!validation.valid()) {
                    throw new IllegalArgumentException(validation.message());
                }
                ToolResult toolResult = enhanced.execute(safeArgs, ctx);
                result = ToolResultRenderer.render(toolResult);
                mediaBlocks = toMediaContent(toolResult.newMessages());
            } else {
                result = tool.execute(safeArgs);
            }
        } catch (Exception e) {
            String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            hookDispatcher.dispatch(
                    HookEvent.POST_TOOL_USE_FAILURE,
                    HookInput.of(HookEvent.POST_TOOL_USE_FAILURE, sessionId, name,
                            failureContext(msg)),
                    name);
            log.warn("Server MCP: tool '{}' execution failed: {}", name, msg);
            return errorResult(msg);
        }

        hookDispatcher.dispatch(
                HookEvent.POST_TOOL_USE,
                HookInput.of(HookEvent.POST_TOOL_USE, sessionId, name,
                        successContext(result)),
                name);

        if (mediaBlocks.isEmpty()) {
            // CR-124 (SDK 2.0.0): (String, boolean) 축약 생성자 제거 → builder 사용.
            return McpSchema.CallToolResult.builder()
                    .addTextContent(result)
                    .isError(false)
                    .build();
        }
        // CR-101: 텍스트 + 멀티모달 블록 동시 운반.
        McpSchema.CallToolResult.Builder builder = McpSchema.CallToolResult.builder()
                .addTextContent(result);
        mediaBlocks.forEach(builder::addContent);
        return builder.isError(false).build();
    }

    /**
     * CR-101: {@link ToolMessageBlock}(도구가 LLM 에 직접 보여줄 멀티모달 블록) → MCP content 변환.
     *
     * <ul>
     *   <li>image → {@link McpSchema.ImageContent} — claude CLI 가 인라인으로 모델 비전에 전달
     *       (2.1.109/2.1.143 실측 PASS)</li>
     *   <li>document(PDF) → <b>페이지 이미지화</b> 후 ImageContent 배열. claude CLI 2.1.143 은
     *       binary EmbeddedResource 를 모델에 인라인하지 않고 파일 저장 + 텍스트 포인터로 치환하는데,
     *       Runner 가 {@code --tools ""}(native Read 잠금) 로 CLI 를 띄우므로 저장 파일을 읽을 수 없다
     *       (운영 e2e 실측). 이미지 블록만이 MCP 채널에서 모델 비전에 닿는 유일한 인라인 형식.
     *       렌더 실패(TEXT_FALLBACK) 시 EmbeddedResource blob 으로 폴백 — NATIVE/HYBRID tool-mode
     *       CLI 는 저장 파일을 native Read(비전)로 읽을 수 있다.</li>
     *   <li>document(비-PDF) → {@link McpSchema.EmbeddedResource} + blob</li>
     *   <li>text → {@link McpSchema.TextContent}</li>
     * </ul>
     */
    private List<McpSchema.Content> toMediaContent(List<ToolMessageBlock> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return List.of();
        }
        List<McpSchema.Content> out = new ArrayList<>();
        for (ToolMessageBlock b : blocks) {
            if (b == null || b.data() == null) {
                continue;
            }
            String type = b.type() == null ? "" : b.type();
            switch (type) {
                case ToolMessageBlock.TYPE_IMAGE ->
                        out.add(new McpSchema.ImageContent(null, b.data(), b.mediaType()));
                case ToolMessageBlock.TYPE_DOCUMENT -> out.addAll(documentToContent(b));
                case ToolMessageBlock.TYPE_TEXT ->
                        out.add(new McpSchema.TextContent(b.data()));
                default -> log.warn("Server MCP: unsupported ToolMessageBlock type '{}' dropped", type);
            }
        }
        return out;
    }

    /** PDF document 블록 → 페이지 이미지(ImageContent) 우선, 실패 시 EmbeddedResource 폴백. */
    private List<McpSchema.Content> documentToContent(ToolMessageBlock b) {
        if ("application/pdf".equalsIgnoreCase(b.mediaType())) {
            try {
                byte[] pdfBytes = java.util.Base64.getDecoder().decode(b.data());
                // supportsPdf=false → PAGE_IMAGES 강제 (사이드카 pdf_to_images)
                PdfVisionResolver.PdfVisionResult vision = pdfVisionResolver.resolve(pdfBytes, false, true);
                if (vision.mode() == PdfVisionResolver.Mode.PAGE_IMAGES && !vision.images().isEmpty()) {
                    List<McpSchema.Content> pages = new ArrayList<>(vision.images().size() + 1);
                    pages.add(new McpSchema.TextContent(
                            "PDF '" + (b.filename() == null ? "document" : b.filename()) + "' rendered to "
                                    + vision.images().size() + " page image(s) below."
                                    + (vision.note() != null ? " (" + vision.note() + ")" : "")));
                    for (PdfVisionResolver.PageImage img : vision.images()) {
                        pages.add(new McpSchema.ImageContent(null, img.base64(), img.mediaType()));
                    }
                    return pages;
                }
                log.warn("Server MCP: PDF page rendering unavailable ({}) — falling back to embedded resource",
                        vision.note());
            } catch (Exception e) {
                log.warn("Server MCP: PDF page rendering failed — falling back to embedded resource: {}",
                        e.getMessage());
            }
        }
        return List.of(new McpSchema.EmbeddedResource(null, new McpSchema.BlobResourceContents(
                documentUri(b.filename()), b.mediaType(), b.data())));
    }

    /** EmbeddedResource 는 uri 필수 — 디스크 경로로 오인되지 않도록 가상 스킴을 쓴다. */
    private static String documentUri(String filename) {
        String safe = (filename == null || filename.isBlank()) ? "document" : filename;
        return "aimbase://tool-result/" + URLEncoder.encode(safe, StandardCharsets.UTF_8);
    }

    /**
     * 서버 MCP 도구 실행 맥락. API 연결 대화(OrchestratorEngine)와 같이 테넌트와 대화 세션을 싣는다(CR-189).
     * 비워 두면 테넌트로 찾는 도구(cron_list, schedule_cron, remote_trigger)와 세션으로 찾는 도구(task_*, todo_write,
     * read_tool_result 등)가 CLI 연결에서만 실패한다.
     * <ul>
     *   <li>테넌트: 키 인증이 요청 스레드에 채운 값. 도구는 요청 스레드에서 돈다(ServerMcpConfig immediateExecution)</li>
     *   <li>세션: 실행기가 실은 X-Aimbase-Session-Id. 워크플로우 단계는 싣지 않아 비운다</li>
     *   <li>작업장: X-Aimbase-Workspace-Path(CR-117). 없으면 WorkspaceResolver 가 테넌트 폴더로 정한다</li>
     *   <li>스킬 지정: X-Aimbase-Skill-Set(CR-147, BIZ-123). 없으면 스킬 도구가 이름으로 최신 판을 찾는다</li>
     * </ul>
     */
    private ToolContext buildToolContext(String chatSessionId) {
        String sessionId = (chatSessionId == null || chatSessionId.isBlank()) ? null : chatSessionId;
        String workspacePath = RequestContext.getWorkspacePath();
        return new ToolContext(
                TenantContext.getTenantId(), null, null, sessionId, null, null, null, null, null,
                PermissionLevel.READ_ONLY, ApprovalState.NOT_REQUIRED,
                (workspacePath == null || workspacePath.isBlank()) ? null : workspacePath, false, 0
        ).withSkillSet(RequestContext.getSkillSet());
    }

    private String resolveSessionId() {
        String agentId = RequestContext.getAgentId();
        if (agentId != null && !agentId.isBlank()) {
            return "mcp:" + agentId;
        }
        String tenantId = TenantContext.getTenantId();
        return tenantId != null ? "mcp:" + tenantId : "mcp:anon";
    }

    private static String nonNullOrAnon(String s) {
        return (s == null || s.isBlank()) ? "anon" : s;
    }

    private static McpSchema.CallToolResult errorResult(String message) {
        String safe = message == null ? "" : message.replace("\"", "\\\"");
        // CR-124 (SDK 2.0.0): (String, boolean) 축약 생성자 제거 → builder 사용.
        return McpSchema.CallToolResult.builder()
                .addTextContent("{\"error\":\"" + safe + "\"}")
                .isError(true)
                .build();
    }

    private static Map<String, Object> failureContext(String error) {
        Map<String, Object> ctx = new HashMap<>();
        ctx.put("error", error == null ? "unknown" : error);
        return ctx;
    }

    private static Map<String, Object> successContext(String result) {
        Map<String, Object> ctx = new HashMap<>();
        ctx.put("result", result == null ? "" : truncatePreview(result, 500));
        return ctx;
    }

    private static String truncatePreview(String s, int max) {
        if (s.length() <= max) {
            return s;
        }
        return s.substring(0, max) + "…";
    }
}
