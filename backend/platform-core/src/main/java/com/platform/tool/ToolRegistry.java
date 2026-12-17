package com.platform.tool;

import com.platform.orchestrator.approval.ToolApprovalGate;
import com.platform.llm.model.ToolCall;
import com.platform.tool.model.UnifiedToolDef;
import com.platform.monitoring.PlatformMetrics;
import com.platform.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 모든 도구(built-in + MCP)를 관리하는 중앙 레지스트리.
 *
 * - built-in 도구: @PostConstruct에서 지연 등록 (순환 참조 방지)
 * - MCP 도구: MCPServerManager가 discover() 시 동적으로 register()
 */
@Component
public class ToolRegistry {

    private static final Logger log = LoggerFactory.getLogger(ToolRegistry.class);

    private final Map<String, ToolExecutor> executors = new ConcurrentHashMap<>();
    private final PlatformMetrics platformMetrics;
    private final List<ToolExecutor> builtins;
    private final com.platform.mcp.server.McpExposurePolicy mcpExposurePolicy;

    /** CR-110: builtin(서버 내장) 도구 이름 집합. 노출 정책은 builtin 에만 적용, 외부 MCP 도구는 항상 통과. */
    private final java.util.Set<String> builtinNames = ConcurrentHashMap.newKeySet();

    /**
     * CR-121: {@link #registerBuiltins()} 완료 여부.
     *
     * <p>builtinNames 가 비어 있는 동안에는 {@link #isCliExposed} 가 모든 도구를 "외부 도구" 로 오판해
     * 화이트리스트 통제를 받아야 할 builtin 까지 통과시킨다. {@link #registerBuiltins()} 가 기동 리스너 가운데
     * 먼저 돌아도(CR-255) {@code @Scheduled} 작업은 그 전에 시작될 수 있으므로, 소비자는 이 플래그로 초기화
     * 완료를 확인한 뒤 노출 판정을 수행해야 한다.</p>
     */
    private volatile boolean builtinsRegistered = false;

    /**
     * CR-185 BIZ-241: 도구를 실행하는 모든 길(대화, 워크플로우 단계, 예약, 관리 화면, 다른 도구의 대신 호출)이
     * 여기를 지나므로 실행 전 승인 문을 이곳 한 군데에 둔다. 관문이 도구 설명을 읽으려 이 객체를 쓰므로 @Lazy.
     */
    private final ToolApprovalGate approvalGate;

    public ToolRegistry(@Lazy List<ToolExecutor> builtins, PlatformMetrics platformMetrics,
                        com.platform.mcp.server.McpExposurePolicy mcpExposurePolicy,
                        @Lazy ToolApprovalGate approvalGate) {
        this.platformMetrics = platformMetrics;
        this.builtins = builtins;
        this.mcpExposurePolicy = mcpExposurePolicy;
        this.approvalGate = approvalGate;
    }

    /**
     * CR-255: 다른 기동 리스너보다 먼저 돈다. 외부 MCP 서버에 붙는 리스너({@code MCPServerManager})가 응답 없는 서버를
     * 하나에 30초씩 기다리는데, 그 뒤로 밀리면 그동안 내장 도구가 없고 원격 도구 동기화가 같은 이름을 먼저 차지한다.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Order(Ordered.HIGHEST_PRECEDENCE)
    void registerBuiltins() {
        builtins.forEach(t -> {
            builtinNames.add(t.getDefinition().name());
            register(t);
        });
        builtinsRegistered = true;
        log.info("ToolRegistry initialized with {} built-in tool(s): {}",
                builtins.size(),
                builtins.stream().map(t -> t.getDefinition().name()).toList());
    }

    /**
     * CR-121: builtin 등록이 끝나 노출 판정이 신뢰 가능한 상태인지.
     * false 인 동안 {@link #isCliExposed}/{@link #getCliExposedTools} 는 builtin 을 외부 도구로
     * 오판하므로, MCP 노출 동기화는 true 가 될 때까지 기다려야 한다.
     */
    public boolean isBuiltinsRegistered() {
        return builtinsRegistered;
    }

    /**
     * CR-110: 해당 도구 이름이 builtin(서버 내장) 인지. 외부 MCP 도구는 false → 노출 정책 미적용.
     * CR-240: 플랫폼 사이드카 도구({@link #registerPlatformTool})도 여기 들어 내장 도구와 같이 정책을 받는다.
     */
    public boolean isBuiltinName(String name) {
        return builtinNames.contains(name);
    }

    /**
     * CR-240: aimbase 가 띄우는 사이드카(rag-pipeline) 도구 등록. 소비앱이 자기 도구를 올리는 외부 MCP·원격
     * 도구와 달리 플랫폼 자신의 도구이므로 내장 도구와 같은 {@code mcp.cli-exposed-tools} 허용 목록을 따른다.
     * 허용 목록에 없으면 AI 실행(CLI, API 경로)에 실리지 않고, 워크플로우 TOOL_CALL 처럼 이름으로 바로 부르는
     * 경로({@link #execute})에서는 그대로 쓸 수 있다. 사이드카를 켠 것만으로 검색 도구가 에이전트에 붙어
     * 소비앱이 고르지 않은 지식 소스를 뒤지는 일을 막는다.
     */
    public void registerPlatformTool(ToolExecutor executor) {
        builtinNames.add(executor.getDefinition().name());
        register(executor);
    }

    /**
     * CR-121: 해당 도구가 CLI 채널(/mcp/sse)에 노출되는지 — CLI/API 경로 공용 단일 판정.
     *
     * <p>builtin 도구는 {@code mcp.cli-exposed-tools} 화이트리스트 정책을 따르고, 외부 MCP·원격
     * 에이전트 도구({@code RemoteToolDiscovery} 가 동적 register)는 항상 통과한다. 후자는 소비앱이
     * 자기 도구를 등록하는 것이므로 aimbase 화이트리스트로 통제하지 않는다 — {@link #getToolDefs(ToolFilterContext)}
     * (API 경로) 가 쓰던 규칙과 동일하며, CLI 경로가 이 메서드를 참조함으로써 CR-104/110 의
     * "CLI 집합 = API 집합" 불변식이 원격 도구까지 실제로 성립한다.</p>
     *
     * <p>CR-121 이전엔 CLI 경로({@code ServerMcpConfig}/{@code ServerMcpToolDispatcher})가
     * {@code isBuiltinName} 가드 없이 화이트리스트만 봐서, 원격 도구가 CLI 에 영영 노출되지 않았다.</p>
     */
    public boolean isCliExposed(ToolExecutor executor) {
        if (executor == null) {
            return false;
        }
        if (!isBuiltinName(executor.getDefinition().name())) {
            return true;
        }
        return mcpExposurePolicy.resolve(executor) == com.platform.tool.McpExposureLevel.CLI;
    }

    /** CR-121: CLI 채널에 노출되는 도구 목록 (등록된 전체 중 {@link #isCliExposed} 통과분). */
    public List<ToolExecutor> getCliExposedTools() {
        return executors.values().stream()
                .filter(this::isCliExposed)
                .toList();
    }

    /** MCP 도구 등록 (MCPServerManager에서 호출) */
    public void register(ToolExecutor executor) {
        String name = executor.getDefinition().name();
        executors.put(name, executor);
        log.debug("Registered tool: {}", name);
    }

    /** MCP 도구 제거 (서버 disconnect 시) */
    public void unregister(String toolName) {
        executors.remove(toolName);
        log.debug("Unregistered tool: {}", toolName);
    }

    /** CR-034: 등록된 도구 이름 집합 반환 */
    public java.util.Set<String> getRegisteredToolNames() {
        return java.util.Collections.unmodifiableSet(executors.keySet());
    }

    /** CR-121: 이름으로 등록된 도구 조회 (없으면 null). MCP 실행 게이트가 노출 재검증에 사용. */
    public ToolExecutor getExecutor(String toolName) {
        return executors.get(toolName);
    }

    /** LLMRequest.tools에 전달할 모든 도구 정의 (무필터 — 디버그/요약용. 노출 정책 미적용) */
    public List<UnifiedToolDef> getToolDefs() {
        return executors.values().stream()
                .map(ToolExecutor::getDefinition)
                .toList();
    }

    /**
     * 필터 컨텍스트에 따라 도구 정의를 필터링하여 반환.
     * filter가 null이면 전체 도구 반환 (하위호환).
     *
     * @param filter 도구 필터 컨텍스트
     * @return 필터링된 도구 정의 목록
     */
    public List<UnifiedToolDef> getToolDefs(ToolFilterContext filter) {
        return executors.entrySet().stream()
                .filter(entry -> {
                    String name = entry.getKey();
                    ToolExecutor executor = entry.getValue();

                    // CR-110: 노출 정책 단일 소스 — builtin 서버 도구 중 정책상 노출 안 되는(NONE) 것은
                    // API 어댑터가 모델에 싣지 않는다. 이로써 API 경로(getToolDefs)와 CLI 노출 경로
                    // (ServerMcpConfig/Dispatcher)가 동일 집합이 됨(CR-104 불변식 코드 강제).
                    // 단 외부 MCP 도구(MCPServerManager/RemoteToolDiscovery 가 동적 register)는 노출 정책 대상이 아니므로
                    // 항상 통과 — 정책은 aimbase builtin 의 CLI 노출 여부만 통제한다.
                    // CR-068 회귀 가드: "정책상 노출 안 되는 builtin" 만 제외하며 세션/권한 기반 추가 축소는 하지 않는다.
                    // CR-121: 판정을 isCliExposed 단일 메서드로 모아 CLI 경로와 문자 그대로 같은 규칙을 쓰게 한다.
                    if (!isCliExposed(executor)) {
                        return false;
                    }

                    // filter 가 null 이면 정책 필터만 적용하고 통과 (하위호환).
                    if (filter == null) return true;

                    // 기존: 이름 기반 allow/exclude
                    if (!filter.isToolAllowed(name)) return false;

                    // CR-029: capability/permission/readOnly 필터링
                    if (executor instanceof EnhancedToolExecutor enhanced) {
                        ToolContractMeta meta = enhanced.getContractMeta();

                        // readOnlyMode: readOnly 도구만 허용
                        if (Boolean.TRUE.equals(filter.readOnlyMode()) && !meta.readOnly()) {
                            return false;
                        }

                        // maxPermission: 도구의 permissionLevel이 최대 허용 수준 이내
                        if (filter.maxPermission() != null) {
                            if (meta.permissionLevel().ordinal() > filter.maxPermission().ordinal()) {
                                return false;
                            }
                        }

                        // requiredCapabilities: 도구가 요구 capability를 모두 지원
                        if (filter.requiredCapabilities() != null && !filter.requiredCapabilities().isEmpty()) {
                            if (meta.capabilities() == null || !meta.capabilities().containsAll(filter.requiredCapabilities())) {
                                return false;
                            }
                        }
                    }
                    return true;
                })
                .map(entry -> entry.getValue().getDefinition())
                .toList();
    }

    /**
     * ToolCall 실행.
     * @throws IllegalArgumentException 등록되지 않은 도구 이름인 경우
     */
    public String execute(ToolCall call) {
        return executeInSession(call, null);
    }

    /**
     * 대화 세션을 아는 문맥 없는 실행. 세션은 실행 전 승인을 물을 대화 턴을 찾는 데만 쓴다.
     */
    public String executeInSession(ToolCall call, String sessionId) {
        ToolExecutor executor = executors.get(call.name());
        if (executor == null) {
            log.error("No executor found for tool: {}", call.name());
            return "오류: " + unknownTool(call.name());
        }
        String refusal = approvalRefusal(call, sessionId);
        if (refusal != null) {
            platformMetrics.recordToolExecution(call.name(), false);
            return refusal;
        }
        try {
            String result = executor instanceof EnhancedToolExecutor enhanced
                    ? executeWithRequestTenant(enhanced, call, sessionId)
                    : executor.execute(call.input());
            log.debug("Tool '{}' executed successfully", call.name());
            platformMetrics.recordToolExecution(call.name(), true);
            return result;
        } catch (Exception e) {
            log.error("Tool '{}' execution failed: {}", call.name(), e.getMessage());
            platformMetrics.recordToolExecution(call.name(), false);
            return "도구 실행 오류: " + e.getMessage();
        }
    }

    /** CR-255 (BIZ-376): 문맥 없이 불러도 지금 요청의 테넌트 폴더에서, 같은 입력 검사를 거쳐 실행한다. */
    private static String executeWithRequestTenant(EnhancedToolExecutor tool, ToolCall call, String sessionId) {
        ToolContext ctx = ToolContext.minimal(TenantContext.getTenantId(), sessionId);
        ValidationResult validation = tool.validateInput(call.input(), ctx);
        if (!validation.valid()) {
            return "오류: 입력 검증 실패: " + validation.message();
        }
        return ToolResultRenderer.render(tool.execute(call.input(), ctx));
    }

    /** CR-255 (BIZ-377): 셸은 서버에 싣지 않으므로, 이름으로 부른 워크플로우가 무엇을 바꿔야 하는지 알려 준다. */
    private static String unknownTool(String name) {
        if ("bash".equals(name)) {
            return "서버는 셸을 실행하지 않습니다. 실행기의 셸을 쓰는 연결(도구 방식 NATIVE, HYBRID)로 실행하세요: " + name;
        }
        return "알 수 없는 도구: " + name;
    }

    /**
     * CR-029: 컨텍스트 기반 도구 실행.
     * EnhancedToolExecutor이면 validateInput → execute(Map, ToolContext),
     * 기존 ToolExecutor이면 execute(Map) → ToolResult로 래핑.
     */
    public ToolResult execute(ToolCall call, ToolContext ctx) {
        ToolExecutor executor = executors.get(call.name());
        if (executor == null) {
            log.error("No executor found for tool: {}", call.name());
            return ToolResult.error(unknownTool(call.name()));
        }

        long start = System.currentTimeMillis();
        try {
            if (executor instanceof EnhancedToolExecutor enhanced) {
                // C1: Permission 체크 — ctx.permissionLevel이 도구 요구 수준 미충족 시 거부
                // PRD-196: AUTO는 ToolCallHandler에서 미리 해소되어야 함.
                //          만약 AUTO가 여기까지 오면 fail-secure로 READ_ONLY 취급.
                ToolContractMeta meta = enhanced.getContractMeta();
                PermissionLevel effectiveLevel = (ctx != null && ctx.permissionLevel() != null)
                        ? ctx.permissionLevel() : PermissionLevel.READ_ONLY;
                if (effectiveLevel == PermissionLevel.AUTO) {
                    log.warn("AUTO permission reached C1 check unresolved — fail-secure to READ_ONLY");
                    effectiveLevel = PermissionLevel.READ_ONLY;
                }
                if (meta != null && meta.permissionLevel().ordinal() > effectiveLevel.ordinal()) {
                    String reason = String.format("tool '%s' requires %s but context allows %s",
                            call.name(), meta.permissionLevel(), effectiveLevel);
                    log.warn("C1 permission denied: {}", reason);
                    platformMetrics.recordToolExecution(call.name(), false);
                    return ToolResult.denied(reason);
                }

                // 입력 검증
                ValidationResult validation = enhanced.validateInput(call.input(), ctx);
                if (!validation.valid()) {
                    platformMetrics.recordToolExecution(call.name(), false);
                    return ToolResult.error("입력 검증 실패: " + validation.message());
                }
                // 권한과 입력이 맞는 호출만 사람에게 묻는다.
                String refusal = approvalRefusal(call, ctx != null ? ctx.sessionId() : null);
                if (refusal != null) {
                    platformMetrics.recordToolExecution(call.name(), false);
                    return ToolResult.error(refusal);
                }
                // 확장 실행
                ToolResult result = enhanced.execute(call.input(), ctx);
                platformMetrics.recordToolExecution(call.name(), result.success());
                return result.withDuration(System.currentTimeMillis() - start);
            } else {
                // 기존 ToolExecutor bridge
                String refusal = approvalRefusal(call, ctx != null ? ctx.sessionId() : null);
                if (refusal != null) {
                    platformMetrics.recordToolExecution(call.name(), false);
                    return ToolResult.error(refusal);
                }
                String rawResult = executor.execute(call.input());
                platformMetrics.recordToolExecution(call.name(), true);
                return ToolResult.ok(rawResult, rawResult)
                        .withDuration(System.currentTimeMillis() - start);
            }
        } catch (Exception e) {
            log.error("Tool '{}' execution failed: {}", call.name(), e.getMessage());
            platformMetrics.recordToolExecution(call.name(), false);
            return ToolResult.error("도구 실행 오류: " + e.getMessage())
                    .withDuration(System.currentTimeMillis() - start);
        }
    }

    /** 실행하면 안 되면 도구 결과로 돌려줄 사유, 실행해도 되면 null. 승인을 기다리는 동안 여기서 멈춘다. */
    private String approvalRefusal(ToolCall call, String sessionId) {
        ToolApprovalGate.Verdict verdict = approvalGate.check(call.name(), call.input(), call.id(), sessionId);
        return verdict.proceed() ? null : verdict.refusal();
    }

    /**
     * CR-029: EnhancedToolExecutor의 계약 메타 포함한 도구 정의 조회.
     */
    public ToolContractMeta getContractMeta(String toolName) {
        ToolExecutor executor = executors.get(toolName);
        if (executor instanceof EnhancedToolExecutor enhanced) {
            return enhanced.getContractMeta();
        }
        return null;
    }

    /**
     * CR-035 PRD-236: 키워드/태그/스코프 기반 도구 검색.
     * name + description 키워드 매칭 + tags 교집합 필터링.
     */
    public List<Map<String, Object>> searchTools(String query, List<String> tags,
                                                  String scope, int maxResults) {
        String lowerQuery = query != null ? query.toLowerCase() : "";

        return executors.entrySet().stream()
                .filter(entry -> {
                    ToolExecutor executor = entry.getValue();
                    UnifiedToolDef def = executor.getDefinition();

                    // 키워드 매칭 (name + description)
                    if (!lowerQuery.isEmpty()) {
                        boolean nameMatch = def.name().toLowerCase().contains(lowerQuery);
                        boolean descMatch = def.description() != null
                                && def.description().toLowerCase().contains(lowerQuery);
                        if (!nameMatch && !descMatch) return false;
                    }

                    if (executor instanceof EnhancedToolExecutor enhanced) {
                        ToolContractMeta meta = enhanced.getContractMeta();

                        // 태그 필터 (교집합)
                        if (tags != null && !tags.isEmpty() && meta.tags() != null) {
                            boolean anyTagMatch = tags.stream()
                                    .anyMatch(t -> meta.tags().contains(t));
                            if (!anyTagMatch) return false;
                        }

                        // 스코프 필터
                        if (scope != null && !scope.isEmpty()) {
                            try {
                                ToolScope scopeFilter = ToolScope.valueOf(scope.toUpperCase());
                                if (meta.scope() != scopeFilter) return false;
                            } catch (IllegalArgumentException ignored) {}
                        }
                    }
                    return true;
                })
                .limit(maxResults > 0 ? maxResults : 20)
                .map(entry -> {
                    ToolExecutor executor = entry.getValue();
                    UnifiedToolDef def = executor.getDefinition();
                    Map<String, Object> result = new java.util.HashMap<>();
                    result.put("name", def.name());
                    result.put("description", def.description());

                    if (executor instanceof EnhancedToolExecutor enhanced) {
                        ToolContractMeta meta = enhanced.getContractMeta();
                        result.put("scope", meta.scope().name());
                        result.put("permission_level", meta.permissionLevel().name());
                        result.put("tags", meta.tags());
                        result.put("read_only", meta.readOnly());
                    } else {
                        result.put("scope", "BUILTIN");
                        result.put("permission_level", "FULL");
                        result.put("tags", List.of());
                        result.put("read_only", false);
                    }
                    return result;
                })
                .toList();
    }

    public boolean hasTools() {
        return !executors.isEmpty();
    }
}
