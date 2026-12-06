package com.platform.orchestrator;

import com.platform.llm.model.UnifiedMessage;
import com.platform.tool.SkillRef;
import com.platform.tool.ToolFilterContext;

import java.util.List;
import java.util.Map;

/**
 * @param toolFilter          도구 필터링 컨텍스트 (null이면 전체 도구 노출)
 * @param toolChoice          도구 선택 전략 (null/"auto": 자율, "none": 미사용, "required": 필수, "{tool_name}": 강제)
 * @param responseFormat      구조화된 출력 요청 (CR-007). null이면 일반 텍스트 응답.
 * @param connectionGroupId   커넥션 그룹 ID (CR-015). 그룹 내 전략에 따라 커넥션 선택 + 자동 폴백.
 * @param workingDirectory    작업 디렉토리 (CR-045). 세션 최초 요청 시에만 의미. 세션 메타에 저장되어 재개 시 복원.
 * @param workflowRunId       CR-102: 워크플로우 run ID — AGENT_CALL 서브에이전트 도구 루프 이벤트를 run 타임라인에 연결. null이면 비워크플로우(채팅) 경로.
 * @param workflowStepId      CR-102: 워크플로우 스텝 ID (workflowRunId 와 함께 전파)
 * @param subagentRunId       CR-102: 서브에이전트 run ID — 멀티에이전트 병렬 시 이벤트 구분
 * @param toolModeOverride    CR-128(갭B): 요청 단위 tool_mode 오버라이드(NATIVE/AIMBASE/HYBRID). CLI 어댑터 전용.
 *                            null 이면 커넥션 config 값 사용(기존 동작).
 * @param systemPromptOverride CR-128(갭B): 요청 단위 system_prompt_override. CLI 어댑터 전용.
 *                            null 이면 커넥션 config 값 사용(기존 동작).
 * @param skillSet           CR-147: 워크플로우 단계에 지정한 스킬과 판(BIZ-121). 도구 호출의 ToolContext 로 넘긴다.
 *                            null 이면 지정 없음(기존 동작).
 * @param thinkingOverride   CR-175: 요청 단위 깊게 생각하기. true 켬, false 끔, null 이면 연결 설정 그대로(BIZ-150).
 * @param dataTools          CR-183: 대화 API 요청이면 true. 데이터 파일 계산 도구를 붙일 수 있다(BIZ-222).
 * @param renderFeatures     CR-183: 위젯이 그릴 수 있는 형식. 값마다 widget.render.<값> 틀을 시스템 안내에 덧붙인다(BIZ-223).
 * @param fileCreate         CR-182: 파일 만들기 도구를 준다. 런타임 설정이 꺼져 있으면 무시한다(BIZ-210).
 * @param turnInstruction    CR-181: 이번 요청에만 마지막 질문 앞에 붙여 모델에 보내는 지시. 대화 기록에는 저장하지 않는다.
 * @param turnTimeout        CR-192: CLI 실행기 턴 시한(BIZ-310). AGENT_CALL 단계에 timeout_ms 가 있을 때만 채운다. null 이면 실행기 설정값.
 *                            null 이면 없음.
 */
public record ChatRequest(
        String model,
        String sessionId,
        List<UnifiedMessage> messages,
        boolean stream,
        boolean actionsEnabled,
        String userId,
        String ragSourceId,
        String connectionId,
        ToolFilterContext toolFilter,
        String toolChoice,
        ResponseFormat responseFormat,
        String connectionGroupId,
        String workingDirectory,
        String workflowRunId,
        String workflowStepId,
        String subagentRunId,
        String toolModeOverride,
        String systemPromptOverride,
        List<SkillRef> skillSet,
        Boolean thinkingOverride,
        WidgetTurn widgetTurn,
        boolean dataTools,
        List<String> renderFeatures,
        boolean fileCreate,
        String turnInstruction,
        java.time.Duration turnTimeout
) {
    /**
     * CR-178: 위젯 대화 요청이 같이 싣는 값. 요청을 받은 스레드에서 정해 둔다(응답을 흘리는 스레드에는 로그인 정보가 없다).
     *
     * @param ownerRef        세션 주인(BIZ-170). 위젯 토큰 user_ref, 로그인 사용자 id
     * @param chatProjectId   세션을 처음 만들 때 넣을 위젯 프로젝트. 이미 있는 세션이면 null
     * @param questionDisplay 이어보기 화면에 보일 질문 글과 첨부({@code text}, {@code attachments})
     * @param widget          CR-179: 위젯 토큰 요청인지. 내 선호와 자동 기억은 위젯 사용자에게만 쓴다(BIZ-180)
     * @param screenKey       CR-194: 대화를 처음 저장할 때 남길 화면 키(BIZ-277). 없으면 null
     * @param screenActions   CR-230: 붙이는 앱이 화면 조작을 켠 요청인지(BIZ-330)
     */
    public record WidgetTurn(String ownerRef, java.util.UUID chatProjectId,
                             java.util.Map<String, Object> questionDisplay, boolean widget, String screenKey,
                             boolean screenActions) {

        public WidgetTurn(String ownerRef, java.util.UUID chatProjectId,
                          java.util.Map<String, Object> questionDisplay, boolean widget, String screenKey) {
            this(ownerRef, chatProjectId, questionDisplay, widget, screenKey, false);
        }

        public WidgetTurn(String ownerRef, java.util.UUID chatProjectId,
                          java.util.Map<String, Object> questionDisplay, boolean widget) {
            this(ownerRef, chatProjectId, questionDisplay, widget, null);
        }

        /** CR-179: 기억과 선호의 주인. 위젯 토큰이고 user_ref 가 있을 때만 값이 있다(BIZ-180). */
        public String memoryOwner() {
            return widget ? ownerRef : null;
        }

        /** CR-179: 사용자가 쓴 이번 질문 글. 첨부에서 꺼낸 글은 들지 않는다(BIZ-182). 세션 없는 요청이면 null. */
        public String questionText() {
            return questionDisplay != null && questionDisplay.get("text") instanceof String text ? text : null;
        }
    }

    /** CR-182 이전 23-arg 호환 (파일 만들기, 이번 요청 지시 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String workflowRunId, String workflowStepId, String subagentRunId,
                       String toolModeOverride, String systemPromptOverride,
                       List<SkillRef> skillSet, Boolean thinkingOverride, WidgetTurn widgetTurn,
                       boolean dataTools, List<String> renderFeatures) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride,
                skillSet, thinkingOverride, widgetTurn, dataTools, renderFeatures, false, null);
    }

    /** CR-181 이전 24-arg 호환 (이번 요청 지시 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String workflowRunId, String workflowStepId, String subagentRunId,
                       String toolModeOverride, String systemPromptOverride,
                       List<SkillRef> skillSet, Boolean thinkingOverride, WidgetTurn widgetTurn,
                       boolean dataTools, List<String> renderFeatures, boolean fileCreate) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride,
                skillSet, thinkingOverride, widgetTurn, dataTools, renderFeatures, fileCreate, null);
    }

    /** CR-183 이전 21-arg 호환 (계산 도구, 그리기 형식 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String workflowRunId, String workflowStepId, String subagentRunId,
                       String toolModeOverride, String systemPromptOverride,
                       List<SkillRef> skillSet, Boolean thinkingOverride, WidgetTurn widgetTurn) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride,
                skillSet, thinkingOverride, widgetTurn, false, null, false, null);
    }

    /** CR-178 이전 20-arg 호환 (위젯 값 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String workflowRunId, String workflowStepId, String subagentRunId,
                       String toolModeOverride, String systemPromptOverride,
                       List<SkillRef> skillSet, Boolean thinkingOverride) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride,
                skillSet, thinkingOverride, null, false, null, false, null);
    }

    /** CR-175 이전 19-arg 호환 (깊게 생각하기 지정 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String workflowRunId, String workflowStepId, String subagentRunId,
                       String toolModeOverride, String systemPromptOverride,
                       List<SkillRef> skillSet) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride,
                skillSet, null, null);
    }

    public ChatRequest(String model, List<UnifiedMessage> messages) {
        this(model, null, messages, false, false, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    /** 기존 13-arg 호환 (CR-102 워크플로우 연결 키 없음, CR-128 override 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                null, null, null, null, null, null);
    }

    /** CR-128(갭B): 13-arg + tool_mode/system_prompt override (ChatController 채팅 경로용) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String toolModeOverride, String systemPromptOverride) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                null, null, null, toolModeOverride, systemPromptOverride, null);
    }

    /** 기존 16-arg 호환 (CR-102 워크플로우 연결 키 포함, CR-128 override 없음 — SubagentRunner 등) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String workflowRunId, String workflowStepId, String subagentRunId) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, null, null, null);
    }

    /** 기존 호환용 생성자 (toolFilter/toolChoice/responseFormat/connectionGroupId 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                null, null, null, null, null);
    }

    /** 기존 호환용 생성자 (responseFormat/connectionGroupId 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, null, null, null);
    }

    /** 기존 호환용 생성자 (connectionGroupId/workingDirectory 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, null, null);
    }

    /** 기존 호환용 생성자 (workingDirectory 없음, CR-045 이전) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, null);
    }

    /** CR-192 이전 25-arg 호환 (턴 시한 없음) */
    public ChatRequest(String model, String sessionId, List<UnifiedMessage> messages,
                       boolean stream, boolean actionsEnabled, String userId,
                       String ragSourceId, String connectionId,
                       ToolFilterContext toolFilter, String toolChoice,
                       ResponseFormat responseFormat, String connectionGroupId,
                       String workingDirectory,
                       String workflowRunId, String workflowStepId, String subagentRunId,
                       String toolModeOverride, String systemPromptOverride,
                       List<SkillRef> skillSet, Boolean thinkingOverride, WidgetTurn widgetTurn,
                       boolean dataTools, List<String> renderFeatures, boolean fileCreate,
                       String turnInstruction) {
        this(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride,
                skillSet, thinkingOverride, widgetTurn, dataTools, renderFeatures, fileCreate, turnInstruction, null);
    }

    /** CR-147: 단계에 지정한 스킬과 판을 실은 사본. */
    public ChatRequest withSkillSet(List<SkillRef> skillSet) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet,
                thinkingOverride, widgetTurn, dataTools, renderFeatures, fileCreate, turnInstruction, turnTimeout);
    }

    /** CR-175: 깊게 생각하기를 지정한 사본. */
    public ChatRequest withThinkingOverride(Boolean on) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet, on,
                widgetTurn, dataTools, renderFeatures, fileCreate, turnInstruction, turnTimeout);
    }

    /** CR-178: 위젯 값을 실은 사본. */
    public ChatRequest withWidgetTurn(WidgetTurn turn) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet,
                thinkingOverride, turn, dataTools, renderFeatures, fileCreate, turnInstruction, turnTimeout);
    }

    /** CR-182: 파일 만들기 도구를 달라는 사본. */
    public ChatRequest withFileCreate(boolean on) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet,
                thinkingOverride, widgetTurn, dataTools, renderFeatures, on, turnInstruction, turnTimeout);
    }

    /** CR-181: 이번 요청에만 붙일 지시를 실은 사본. */
    public ChatRequest withTurnInstruction(String instruction) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet,
                thinkingOverride, widgetTurn, dataTools, renderFeatures, fileCreate, instruction, turnTimeout);
    }

    /** CR-161: 그룹이 고른 멤버로 단일 커넥션 요청을 만든다. 그룹은 지워 안에서 다시 고르지 않게 한다. */
    public ChatRequest withConnection(String memberConnectionId) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, memberConnectionId,
                toolFilter, toolChoice, responseFormat, null, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet,
                thinkingOverride, widgetTurn, dataTools, renderFeatures, fileCreate, turnInstruction, turnTimeout);
    }

    /**
     * CR-183: 대화 API 요청만 쓰는 두 칸(BIZ-222, BIZ-223). dataTools 는 계산 도구를 붙일 수 있는 요청이라는 표시로
     * 대화 API 만 켠다(워크플로우 단계는 끈 채). renderFeatures 는 위젯이 그릴 수 있는 형식(chart, math).
     */
    public ChatRequest withChatFeatures(boolean dataTools, List<String> renderFeatures) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet,
                thinkingOverride, widgetTurn, dataTools, renderFeatures, fileCreate, turnInstruction, turnTimeout);
    }

    /** CR-192: CLI 실행기 턴 시한을 실은 사본(BIZ-310). */
    public ChatRequest withTurnTimeout(java.time.Duration timeout) {
        return new ChatRequest(model, sessionId, messages, stream, actionsEnabled, userId, ragSourceId, connectionId,
                toolFilter, toolChoice, responseFormat, connectionGroupId, workingDirectory,
                workflowRunId, workflowStepId, subagentRunId, toolModeOverride, systemPromptOverride, skillSet,
                thinkingOverride, widgetTurn, dataTools, renderFeatures, fileCreate, turnInstruction, timeout);
    }

    public boolean hasConnectionGroup() {
        return connectionGroupId != null && !connectionGroupId.isBlank();
    }

    /**
     * 구조화된 출력 포맷 (CR-007).
     * @param type       "json_schema"
     * @param schemaRef  등록된 스키마 ID (e.g., "product-extract/1"). schema와 상호 배타적.
     * @param schema     인라인 JSON Schema. schemaRef와 상호 배타적.
     */
    public record ResponseFormat(
            String type,
            String schemaRef,
            Map<String, Object> schema
    ) {}
}
