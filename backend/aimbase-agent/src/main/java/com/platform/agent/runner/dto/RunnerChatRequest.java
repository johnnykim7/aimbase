package com.platform.agent.runner.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.Map;

/**
 * CR-071 Phase 2: ClaudeCliRunner 요청 페이로드.
 * <p>POST /v1/chat 또는 /v1/chat/stream 본문.
 */
public class RunnerChatRequest {

    @JsonProperty("run_id")
    private String runId;

    @JsonProperty("model")
    private String model;

    /** AIMBASE | NATIVE | HYBRID — CR-069 ToolMode. null 이면 AIMBASE. */
    @JsonProperty("tool_mode")
    private String toolMode;

    /** 메시지 목록. {role, content} 형태. */
    @JsonProperty("messages")
    private List<Map<String, Object>> messages;

    @JsonProperty("system_prompt_override")
    private String systemPromptOverride;

    @JsonProperty("config_dir")
    private String configDir;

    /** CR-217 BIZ-322: 소비앱 공용 실행기로 온 회사 요청의 회사 테넌트 ID. 있으면 회사 계정 폴더를 쓴다. */
    @JsonProperty("company_account")
    private String companyAccount;

    /** CR-217 BIZ-322: 회사 테넌트에 묶인 도구 토큰. CLI 의 Aimbase 서버 항목 인증을 이것으로 바꾼다. */
    @JsonProperty("mcp_tenant_token")
    private String mcpTenantToken;

    @JsonProperty("max_tokens")
    private Integer maxTokens;

    @JsonProperty("fork_session")
    private Boolean forkSession;

    /**
     * CR-104: 이 호출에서 CLI 가 사용 가능한 도구 이름 목록 (원본 도구명, prefix 없음).
     * <p>서버 측({@code ClaudeCliRunnerClient}) 이 {@code LLMRequest.tools()}(= API 경로가 모델에
     * 전달하는 {@code getToolDefs(toolFilter)} 와 동일 집합)를 그대로 실어 보낸다.
     * Runner 는 이를 {@code mcp__aimbase-server__<tool>} 형식으로 변환해 CLI {@code --allowedTools} 로 주입,
     * CLI 가 가져가는 도구 = API tools 목록이 되게 한다 (불변식).
     * <p>null/빈 목록이면 제한 미적용 — 서버 MCP endpoint 가 노출하는 전체(CLI_EXPOSED)를 그대로 사용.
     */
    @JsonProperty("allowed_tools")
    private List<String> allowedTools;

    /**
     * CR-107 후속: CLI 프로세스 cwd 로 쓸 작업장 절대경로(워크플로우 run 격리 workspace).
     * Worker 가 {@code pb.directory()} 로 설정 → HYBRID 모드의 CLI 내장 Read/Bash 가
     * 상대경로(예: {@code attachments/...})로도 작업장을 정확히 읽는다. null 이면 cwd 미설정(기존 동작).
     */
    @JsonProperty("working_directory")
    private String workingDirectory;

    /**
     * CR-117: CLI 본체 {@code Agent} 서브에이전트 차단 여부.
     * true 면 Runner 가 {@code --disallowedTools Agent} 를 주입해 자율 서브에이전트 spawn 을 막는다.
     * null/false = 현행(subagent 허용). connection.config.subagent_enabled=false 일 때만 true 로 전송됨.
     */
    @JsonProperty("disallow_subagent")
    private Boolean disallowSubagent;

    /**
     * CR-147: 워크플로우 단계가 고정한 스킬과 판 [{name, scope, version}].
     * Worker 가 서버 MCP 항목에 X-Aimbase-Skill-Set 머리글로 싣고, NATIVE 면 aimbase-skills 항목만 연결한다(BIZ-123).
     * null 이면 지정 없음(기존 동작).
     */
    @JsonProperty("skill_set")
    private List<Map<String, Object>> skillSet;

    /**
     * CR-183: 대화 요청의 세션 번호. Worker 가 계산 도구 통로(aimbase-data) 항목을 더하고
     * X-Aimbase-Session-Id 머리글로 싣는다(BIZ-222). null 이면 붙이지 않는다(워크플로우 단계).
     */
    @JsonProperty("data_session_id")
    private String dataSessionId;

    /**
     * CR-182: 통로 aimbase-data 에 열 도구(data_query, create_file 중). 없으면 data_query 하나로 본다(CR-183 서버).
     * Worker 가 X-Aimbase-Channel-Tools 머리글로 서버에 돌려줘 서버가 그 도구만 부른다(BIZ-210).
     */
    @JsonProperty("channel_tools")
    private List<String> channelTools;

    /** CR-175: 깊게 생각하기. null 이면 CLI 생각 설정에 손대지 않는다. */
    @JsonProperty("thinking")
    private Boolean thinking;

    /**
     * CR-192: 이 요청의 턴 시한 밀리초(BIZ-310). 서버는 AGENT_CALL 단계에 timeout_ms 가 있을 때만 싣는다.
     * 없거나 0 이하면 실행기 설정 turn-timeout-seconds 를 쓴다.
     */
    @JsonProperty("turn_timeout_ms")
    private Long turnTimeoutMs;

    public Long getTurnTimeoutMs() { return turnTimeoutMs; }
    public void setTurnTimeoutMs(Long turnTimeoutMs) { this.turnTimeoutMs = turnTimeoutMs; }

    /** CR-210: 일꾼 종류. 없거나 claude 면 Claude 일꾼, codex 면 Codex 일꾼. 그 밖의 값은 400. */
    @JsonProperty("engine")
    private String engine;

    /** CR-212: none 이면 Codex 턴에 MCP 서버를 붙이지 않는다(워크플로우 LLM_CALL). Claude 일꾼은 보지 않는다. */
    @JsonProperty("tool_choice")
    private String toolChoice;

    public String getRunId() { return runId; }
    public void setRunId(String runId) { this.runId = runId; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getToolMode() { return toolMode; }
    public void setToolMode(String toolMode) { this.toolMode = toolMode; }
    public List<Map<String, Object>> getMessages() { return messages; }
    public void setMessages(List<Map<String, Object>> messages) { this.messages = messages; }
    public String getSystemPromptOverride() { return systemPromptOverride; }
    public void setSystemPromptOverride(String s) { this.systemPromptOverride = s; }
    public String getCompanyAccount() { return companyAccount; }
    public void setCompanyAccount(String companyAccount) { this.companyAccount = companyAccount; }
    public String getMcpTenantToken() { return mcpTenantToken; }
    public void setMcpTenantToken(String mcpTenantToken) { this.mcpTenantToken = mcpTenantToken; }
    public String getConfigDir() { return configDir; }
    public void setConfigDir(String configDir) { this.configDir = configDir; }
    public Integer getMaxTokens() { return maxTokens; }
    public void setMaxTokens(Integer maxTokens) { this.maxTokens = maxTokens; }
    public Boolean getForkSession() { return forkSession; }
    public void setForkSession(Boolean forkSession) { this.forkSession = forkSession; }
    public List<String> getAllowedTools() { return allowedTools; }
    public void setAllowedTools(List<String> allowedTools) { this.allowedTools = allowedTools; }
    public String getWorkingDirectory() { return workingDirectory; }
    public void setWorkingDirectory(String workingDirectory) { this.workingDirectory = workingDirectory; }
    public Boolean getDisallowSubagent() { return disallowSubagent; }
    public void setDisallowSubagent(Boolean disallowSubagent) { this.disallowSubagent = disallowSubagent; }
    public List<Map<String, Object>> getSkillSet() { return skillSet; }
    public void setSkillSet(List<Map<String, Object>> skillSet) { this.skillSet = skillSet; }
    public String getDataSessionId() { return dataSessionId; }
    public void setDataSessionId(String dataSessionId) { this.dataSessionId = dataSessionId; }
    public List<String> getChannelTools() { return channelTools; }
    public void setChannelTools(List<String> channelTools) { this.channelTools = channelTools; }
    public Boolean getThinking() { return thinking; }
    public void setThinking(Boolean thinking) { this.thinking = thinking; }
    public String getEngine() { return engine; }
    public void setEngine(String engine) { this.engine = engine; }
    public String getToolChoice() { return toolChoice; }
    public void setToolChoice(String toolChoice) { this.toolChoice = toolChoice; }
}
