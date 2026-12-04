package com.platform.agent.runner;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * CR-071 Phase 2: ClaudeCliRunner HTTP 서비스 설정.
 *
 * <p>application.yml 의 {@code aimbase.runner.*} 또는 {@code --runner-mode} 진입 시
 * 시스템 프로퍼티({@code aimbase.runner.api-key} 등) 로 주입된다.
 */
@ConfigurationProperties(prefix = "aimbase.runner")
public class RunnerProperties {

    /** Runner HTTP 서비스 활성화 여부. {@code --runner-mode} 진입 시 true 로 설정됨. */
    private boolean enabled = false;

    /** Runner 인증 API Key. 호출자(Aimbase 서버 ClaudeCliAdapter) 가 X-Api-Key 헤더로 송신. */
    private String apiKey;

    /**
     * 모델을 싣지 않은 Claude 요청에 쓰는 모델. 값은 실행기 application.yml 에 둔다(CR-213 BIZ-312).
     * 비면 {@code --model} 없이 띄워 CLI 기본 모델로 돈다.
     */
    private String defaultModel;

    /** Claude CLI 바이너리 경로 (없으면 PATH 의 'claude'). */
    private String claudeBinary = "claude";

    /** 최대 동시 워커 수 (BIZ-100). */
    private int maxWorkers = 5;

    /**
     * CR-173: 실행기 전체 Claude 프로세스 상한. maxWorkers 는 run(요청 세션) 하나 안의 상한이라 실행기 전체 수는
     * 막지 못한다. 0 이면 두지 않는다. 넘는 요청은 줄을 서고, 쉬고 있는 세션 프로세스는 닫아 자리를 낸다.
     */
    private int maxProcesses = 0;

    /** CR-173: 실행기 전체 상한에 걸린 요청이 줄에서 기다리는 상한(초). api 가 실행기를 기다리는 시간보다 길 까닭이 없다. */
    private int processQueueTimeoutSeconds = 300;

    /** CR-106: CLI turn 타임아웃(초). 장기 AGENT_CALL(다수 PDF 적재) 대응 설정화. 기본 300s. */
    private int turnTimeoutSeconds = 300;

    /**
     * CR-192: 요청이 실은 턴 시한(AGENT_CALL 단계 timeout_ms)의 상한(초). 더 긴 요청은 이 값으로 줄이고 경고를 남긴다.
     * 공유 실행기에서 워크플로우 정의 하나가 일꾼을 끝없이 잡지 못하게 한다. 0 이하면 상한을 두지 않는다(BIZ-310).
     */
    private int maxTurnTimeoutSeconds = 3600;

    /** CR-152: CLI 가 첫 턴 전에 MCP 서버 연결을 기다릴 상한(초). 그 안에 붙지 않으면 그 턴은 실패한다. */
    private int mcpConnectTimeoutSeconds = 30;

    /**
     * CR-185: CLI 가 서버 도구 호출 하나를 기다릴 상한(초). CLI 기본값은 60초라, 서버가 실행 전 승인을 기다리는
     * 동안(chat.approval-timeout-seconds, 최대 240초) 호출이 먼저 끊긴다. 승인 최대 대기보다 길게 둔다.
     */
    private int mcpToolTimeoutSeconds = 300;

    /** Aimbase MCP 서버 jar 경로 (AIMBASE/HYBRID tool-mode 일 때). */
    private String aimbaseMcpJar;

    /** CR-072: 서버 측 MCP endpoint 호출용 base URL. 비어있으면 미박음 (aimbase-server 항목 안 들어감). */
    private String serverMcpBaseUrl;
    /** CR-072: 서버 측 MCP endpoint 인증용 API Key. */
    private String serverMcpApiKey;
    /** CR-072: 서버 측 MCP endpoint 라우팅용 agent-id. */
    private String serverMcpAgentId;

    /**
     * 외부 MCP 서버 추가 주입 (예: playwright). mcpServers 내부 객체 JSON.
     *
     * <p>예: {@code aimbase.runner.extra-mcp-servers-json={"playwright":{"command":"npx","args":["-y","@playwright/mcp@latest"]}}}
     *
     * <p>브라우저 조작처럼 Runner 가 도는 PC 에서만 의미 있는 도구를 붙일 때 쓴다.
     * aimbase 항목과 병합되며 키가 겹치면 이 값이 이긴다.
     */
    private String extraMcpServersJson;

    /**
     * CR-126: AIMBASE 모드에서 봉인할 CLI built-in 도구 목록 (CSV).
     *
     * <p>비어있으면 {@code ClaudeCliCommandBuilder.DEFAULT_SEALED_NATIVE_TOOLS} 를 쓴다.
     * CLI 버전업으로 새 built-in 이 추가되면 이 설정으로 재배포 없이 봉인 범위를 넓힐 수 있다.
     * 예: {@code aimbase.runner.sealed-native-tools=Bash,Edit,Write,NewTool}
     */
    private String sealedNativeTools;

    /** CR-210: Codex CLI 바이너리 경로 (없으면 PATH 의 'codex'). */
    private String codexBinary = "codex";
    /** CR-210: 실행기 전체 Codex 프로세스 상한. 0 이면 두지 않는다. 넘는 턴은 process-queue-timeout-seconds 동안 기다린다. */
    private int codexMaxProcesses = 0;
    /**
     * CR-210: Codex 에서 끌 기능 목록(CSV). 비면 {@code CodexCliCommand.DEFAULT_DISABLED_FEATURES}.
     * 모르는 이름이면 Codex 가 시작하지 않으므로 실행기 이미지의 Codex 판(CODEX_VERSION)과 함께 바꾼다.
     */
    private String codexDisabledFeatures;
    /** CR-121: 좀비 reaper sweep 주기(초). 0 이하면 reaper 비활성. 기본 300s(5분). */
    private int reaperIntervalSeconds = 300;
    /** CR-121: idle 임계(초) — 마지막 turn 활동 후 이 시간 넘게 놀고 있는 워커를 회수. 기본 900s(15분). */
    private int reaperIdleThresholdSeconds = 900;

    /**
     * CR-196 BIZ-289: 이 실행기 계정 폴더의 토큰을 누가 넣는가. platform 이면 Aimbase 가 빌려준 계정이라
     * 테넌트 관리자의 넣기를 막는다. 서버에서 실행기 여럿이 한 폴더를 같이 붙이면 api 는 그 겹침을 모른다.
     */
    private String tokenManagedBy = "tenant";

    /** CR-196: 화면에서 넣은 토큰을 확인하는 짧은 질문의 모델. */
    private String tokenVerifyModel = "claude-haiku-5-5";

    /** CR-196: 확인 질문을 기다리는 상한(초). */
    private int tokenVerifyTimeoutSeconds = 120;

    /** CR-196: 화면에서 넣은 토큰의 기한(일). setup-token 이 주는 기한과 같게 둔다. */
    private int tokenDays = 365;

    /** CR-217 BIZ-324: 소비앱 공용 실행기의 회사 Claude 계정 폴더 기준. 회사 폴더는 그 아래 회사 테넌트 ID 다. */
    private String companyClaudeBase = "/home/appuser/.company-accounts/claude";

    /** CR-217 BIZ-324: 회사 Codex 계정 폴더(CODEX_HOME) 기준. */
    private String companyCodexBase = "/home/appuser/.company-accounts/codex";

    /** CR-217 PRD-677: Codex 기기 코드 로그인을 기다리는 상한(초). Codex 기기 코드의 유효 시간과 같게 둔다. */
    private int codexLoginTimeoutSeconds = 900;

    public String getCompanyClaudeBase() { return companyClaudeBase; }
    public void setCompanyClaudeBase(String companyClaudeBase) { this.companyClaudeBase = companyClaudeBase; }
    public String getCompanyCodexBase() { return companyCodexBase; }
    public void setCompanyCodexBase(String companyCodexBase) { this.companyCodexBase = companyCodexBase; }
    public int getCodexLoginTimeoutSeconds() { return codexLoginTimeoutSeconds; }
    public void setCodexLoginTimeoutSeconds(int codexLoginTimeoutSeconds) { this.codexLoginTimeoutSeconds = codexLoginTimeoutSeconds; }

    public String getTokenManagedBy() { return tokenManagedBy; }
    public void setTokenManagedBy(String tokenManagedBy) { this.tokenManagedBy = tokenManagedBy; }
    public String getTokenVerifyModel() { return tokenVerifyModel; }
    public void setTokenVerifyModel(String tokenVerifyModel) { this.tokenVerifyModel = tokenVerifyModel; }
    public int getTokenVerifyTimeoutSeconds() { return tokenVerifyTimeoutSeconds; }
    public void setTokenVerifyTimeoutSeconds(int tokenVerifyTimeoutSeconds) { this.tokenVerifyTimeoutSeconds = tokenVerifyTimeoutSeconds; }
    public int getTokenDays() { return tokenDays; }
    public void setTokenDays(int tokenDays) { this.tokenDays = tokenDays; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getDefaultModel() { return defaultModel; }
    public void setDefaultModel(String defaultModel) { this.defaultModel = defaultModel; }
    public String getClaudeBinary() { return claudeBinary; }
    public void setClaudeBinary(String claudeBinary) { this.claudeBinary = claudeBinary; }
    public int getMaxWorkers() { return maxWorkers; }
    public void setMaxWorkers(int maxWorkers) { this.maxWorkers = maxWorkers; }
    public int getMaxProcesses() { return maxProcesses; }
    public void setMaxProcesses(int maxProcesses) { this.maxProcesses = maxProcesses; }
    public int getProcessQueueTimeoutSeconds() { return processQueueTimeoutSeconds; }
    public void setProcessQueueTimeoutSeconds(int processQueueTimeoutSeconds) { this.processQueueTimeoutSeconds = processQueueTimeoutSeconds; }
    public int getTurnTimeoutSeconds() { return turnTimeoutSeconds; }
    public void setTurnTimeoutSeconds(int turnTimeoutSeconds) { this.turnTimeoutSeconds = turnTimeoutSeconds; }
    public int getMaxTurnTimeoutSeconds() { return maxTurnTimeoutSeconds; }
    public void setMaxTurnTimeoutSeconds(int maxTurnTimeoutSeconds) { this.maxTurnTimeoutSeconds = maxTurnTimeoutSeconds; }
    public int getMcpConnectTimeoutSeconds() { return mcpConnectTimeoutSeconds; }
    public void setMcpConnectTimeoutSeconds(int mcpConnectTimeoutSeconds) { this.mcpConnectTimeoutSeconds = mcpConnectTimeoutSeconds; }
    public int getMcpToolTimeoutSeconds() { return mcpToolTimeoutSeconds; }
    public void setMcpToolTimeoutSeconds(int mcpToolTimeoutSeconds) { this.mcpToolTimeoutSeconds = mcpToolTimeoutSeconds; }
    public String getAimbaseMcpJar() { return aimbaseMcpJar; }
    public void setAimbaseMcpJar(String aimbaseMcpJar) { this.aimbaseMcpJar = aimbaseMcpJar; }

    public String getServerMcpBaseUrl() { return serverMcpBaseUrl; }
    public void setServerMcpBaseUrl(String serverMcpBaseUrl) { this.serverMcpBaseUrl = serverMcpBaseUrl; }

    public String getServerMcpApiKey() { return serverMcpApiKey; }
    public void setServerMcpApiKey(String serverMcpApiKey) { this.serverMcpApiKey = serverMcpApiKey; }

    public String getServerMcpAgentId() { return serverMcpAgentId; }
    public void setServerMcpAgentId(String serverMcpAgentId) { this.serverMcpAgentId = serverMcpAgentId; }

    public String getExtraMcpServersJson() { return extraMcpServersJson; }
    public void setExtraMcpServersJson(String extraMcpServersJson) { this.extraMcpServersJson = extraMcpServersJson; }

    public String getSealedNativeTools() { return sealedNativeTools; }
    public void setSealedNativeTools(String sealedNativeTools) { this.sealedNativeTools = sealedNativeTools; }

    /**
     * CR-126: CSV 설정을 목록으로 파싱. 미설정/공백이면 null → 빌더 기본 상수 폴백.
     */
    public java.util.List<String> resolveSealedNativeTools() {
        if (sealedNativeTools == null || sealedNativeTools.isBlank()) return null;
        java.util.List<String> parsed = java.util.Arrays.stream(sealedNativeTools.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return parsed.isEmpty() ? null : parsed;
    }

    public String getCodexBinary() { return codexBinary; }
    public void setCodexBinary(String codexBinary) { this.codexBinary = codexBinary; }
    public int getCodexMaxProcesses() { return codexMaxProcesses; }
    public void setCodexMaxProcesses(int codexMaxProcesses) { this.codexMaxProcesses = codexMaxProcesses; }
    public String getCodexDisabledFeatures() { return codexDisabledFeatures; }
    public void setCodexDisabledFeatures(String codexDisabledFeatures) { this.codexDisabledFeatures = codexDisabledFeatures; }

    /** CR-210: 끌 기능 CSV 를 목록으로. 비었으면 null 이라 기본 목록을 쓴다. */
    public java.util.List<String> resolveCodexDisabledFeatures() {
        if (codexDisabledFeatures == null || codexDisabledFeatures.isBlank()) return null;
        java.util.List<String> parsed = java.util.Arrays.stream(codexDisabledFeatures.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        return parsed.isEmpty() ? null : parsed;
    }

    public int getReaperIntervalSeconds() { return reaperIntervalSeconds; }
    public void setReaperIntervalSeconds(int reaperIntervalSeconds) { this.reaperIntervalSeconds = reaperIntervalSeconds; }

    public int getReaperIdleThresholdSeconds() { return reaperIdleThresholdSeconds; }
    public void setReaperIdleThresholdSeconds(int reaperIdleThresholdSeconds) { this.reaperIdleThresholdSeconds = reaperIdleThresholdSeconds; }
}
