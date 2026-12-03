package com.platform.llm.model;

import com.platform.tool.SkillRef;
import com.platform.tool.model.UnifiedToolDef;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * LLM 호출 요청 모델.
 *
 * @param toolChoice     도구 선택 전략 (null 또는 "auto": LLM 자율 선택,
 *                       "none": 도구 미사용, "required": 반드시 도구 사용,
 *                       그 외: 특정 도구명 강제)
 * @param responseSchema 구조화된 출력용 JSON Schema (CR-007). null이면 일반 텍스트 응답.
 *                       어댑터별로 다르게 처리됨: OpenAI(response_format), Claude(prompt+tool trick), Ollama(format+prompt).
 * @param workingDirectory CLI 경로(ClaudeCliAdapter→Runner→Worker) 전용. 워크플로우 run 격리 workspace 절대경로.
 *                       Worker 가 CLI 프로세스 cwd(pb.directory)로 설정 → HYBRID 모드의 CLI 내장 Read/Bash 가
 *                       상대경로(attachments/...)로도 작업장을 정확히 읽는다. null 이면 기존 동작(cwd 미설정).
 * @param toolModeOverride CR-128(갭B): 요청 단위 tool_mode 오버라이드(NATIVE/AIMBASE/HYBRID). CLI 어댑터 전용.
 *                       null 이면 어댑터가 커넥션 config 의 tool_mode 를 그대로 사용(기존 동작). 캐시된 어댑터를
 *                       깨지 않고 요청별로 모드를 바꾸기 위해 여기 싣는다.
 * @param systemPromptOverrideReq CR-128(갭B): 요청 단위 system_prompt_override. CLI 어댑터 전용.
 *                       null 이면 어댑터가 커넥션 config 의 system_prompt_override 를 사용(기존 동작).
 * @param skillSet       CR-147: 워크플로우 단계가 고정한 스킬과 판(BIZ-121). CLI 경로는 러너가 MCP 머리글로
 *                       서버에 돌려준다(BIZ-123). null 이면 지정 없음(기존 동작).
 * @param dataSessionId  CR-183: 대화 요청일 때만 채우는 대화 세션 번호(BIZ-222). CLI 경로는 러너가 계산 도구
 *                       통로(aimbase-data)를 붙이고 이 값을 MCP 머리글로 서버에 돌려준다. null 이면 붙이지 않는다.
 * @param channelTools   CR-182: dataSessionId 와 함께 쓰는 통로 aimbase-data 에 열 도구(DataChannelTools.NAMES 중).
 *                       null 이면 러너가 data_query 하나로 본다(CR-183 동작).
 * @param turnTimeout    CR-192: CLI 실행기 턴 시한(BIZ-310). AGENT_CALL 단계에 timeout_ms 가 있을 때만 채운다.
 *                       null 이면 실행기 설정값을 쓴다. CLI 경로가 아닌 어댑터는 무시한다.
 */
public record LLMRequest(
        String model,
        List<UnifiedMessage> messages,
        List<UnifiedToolDef> tools,
        ModelConfig config,
        boolean stream,
        String sessionId,
        String toolChoice,
        Map<String, Object> responseSchema,
        String workingDirectory,
        String toolModeOverride,
        String systemPromptOverrideReq,
        List<SkillRef> skillSet,
        String dataSessionId,
        List<String> channelTools,
        Duration turnTimeout
) {
    public static final String TOOL_CHOICE_NONE = "none";

    public LLMRequest(String model, List<UnifiedMessage> messages) {
        this(model, messages, null, ModelConfig.defaults(), false, null, null, null, null, null, null, null, null, null);
    }

    /** toolChoice 없는 기존 호환용 생성자 */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId) {
        this(model, messages, tools, config, stream, sessionId, null, null, null, null, null, null, null, null);
    }

    /** responseSchema 없는 기존 호환용 생성자 */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId, String toolChoice) {
        this(model, messages, tools, config, stream, sessionId, toolChoice, null, null, null, null, null, null, null);
    }

    /** workingDirectory 없는 기존 호환용 생성자 (responseSchema 까지) */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId, String toolChoice,
                      Map<String, Object> responseSchema) {
        this(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, null, null, null, null, null, null);
    }

    /** workingDirectory 까지 있는 기존 호환용 생성자 (override 2필드 없음) */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId, String toolChoice,
                      Map<String, Object> responseSchema, String workingDirectory) {
        this(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, null, null, null, null, null);
    }

    /** override 2필드까지 있는 기존 호환용 생성자 (CR-147 skillSet 없음) */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId, String toolChoice,
                      Map<String, Object> responseSchema, String workingDirectory,
                      String toolModeOverride, String systemPromptOverrideReq) {
        this(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory,
                toolModeOverride, systemPromptOverrideReq, null, null, null);
    }

    /** CR-147 skillSet 까지 있는 기존 호환용 생성자 (CR-183 dataSessionId 없음) */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId, String toolChoice,
                      Map<String, Object> responseSchema, String workingDirectory,
                      String toolModeOverride, String systemPromptOverrideReq, List<SkillRef> skillSet) {
        this(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory,
                toolModeOverride, systemPromptOverrideReq, skillSet, null, null);
    }

    /** CR-183 dataSessionId 까지 있는 기존 호환용 생성자 (CR-182 통로 도구 없음) */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId, String toolChoice,
                      Map<String, Object> responseSchema, String workingDirectory,
                      String toolModeOverride, String systemPromptOverrideReq, List<SkillRef> skillSet,
                      String dataSessionId) {
        this(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory,
                toolModeOverride, systemPromptOverrideReq, skillSet, dataSessionId, null);
    }

    /** CR-182 통로 도구까지 있는 기존 호환용 생성자 (CR-192 턴 시한 없음) */
    public LLMRequest(String model, List<UnifiedMessage> messages, List<UnifiedToolDef> tools,
                      ModelConfig config, boolean stream, String sessionId, String toolChoice,
                      Map<String, Object> responseSchema, String workingDirectory,
                      String toolModeOverride, String systemPromptOverrideReq, List<SkillRef> skillSet,
                      String dataSessionId, List<String> channelTools) {
        this(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory,
                toolModeOverride, systemPromptOverrideReq, skillSet, dataSessionId, channelTools, null);
    }

    /** 모델만 교체한 복사본 반환 (Fallback Chain용) */
    public LLMRequest withModel(String newModel) {
        return new LLMRequest(newModel, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, toolModeOverride, systemPromptOverrideReq, skillSet, dataSessionId, channelTools, turnTimeout);
    }

    /** workingDirectory 만 교체한 복사본 (CLI cwd 전파용) */
    public LLMRequest withWorkingDirectory(String dir) {
        return new LLMRequest(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, dir, toolModeOverride, systemPromptOverrideReq, skillSet, dataSessionId, channelTools, turnTimeout);
    }

    /** CR-117: messages 만 교체한 복사본 (CLI 어댑터의 시스템 프롬프트 정리용) */
    public LLMRequest withMessages(List<UnifiedMessage> newMessages) {
        return new LLMRequest(model, newMessages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, toolModeOverride, systemPromptOverrideReq, skillSet, dataSessionId, channelTools, turnTimeout);
    }

    /** CR-128(갭B): 요청 단위 tool_mode / system_prompt override 를 실은 복사본 */
    public LLMRequest withCliOverrides(String toolModeOverride, String systemPromptOverrideReq) {
        return new LLMRequest(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, toolModeOverride, systemPromptOverrideReq, skillSet, dataSessionId, channelTools, turnTimeout);
    }

    /** CR-147: 단계가 고정한 스킬과 판을 실은 복사본 */
    public LLMRequest withSkillSet(List<SkillRef> skills) {
        return new LLMRequest(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, toolModeOverride, systemPromptOverrideReq, skills, dataSessionId, channelTools, turnTimeout);
    }

    /** CR-183: 계산 도구 통로를 붙일 대화 세션 번호를 실은 복사본 */
    public LLMRequest withDataSessionId(String chatSessionId) {
        return new LLMRequest(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, toolModeOverride, systemPromptOverrideReq, skillSet, chatSessionId, channelTools, turnTimeout);
    }

    /**
     * CR-182: 통로 aimbase-data 에 열 도구와 대화 세션을 실은 복사본. 열 도구가 없으면 통로를 붙이지 않는다.
     * CLI 연결의 모델은 서버 도구를 실행기 통로로만 부르므로, 대화에만 주는 도구는 이 통로 하나로 보낸다.
     */
    public LLMRequest withDataChannel(String chatSessionId, List<String> tools) {
        boolean open = chatSessionId != null && !chatSessionId.isBlank() && tools != null && !tools.isEmpty();
        return new LLMRequest(model, messages, this.tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, toolModeOverride, systemPromptOverrideReq, skillSet,
                open ? chatSessionId : null, open ? List.copyOf(tools) : null, turnTimeout);
    }

    /** CR-192: CLI 실행기 턴 시한을 실은 복사본(BIZ-310). null 이면 실행기 설정값을 쓴다 */
    public LLMRequest withTurnTimeout(Duration timeout) {
        return new LLMRequest(model, messages, tools, config, stream, sessionId, toolChoice, responseSchema, workingDirectory, toolModeOverride, systemPromptOverrideReq, skillSet, dataSessionId, channelTools, timeout);
    }
}
