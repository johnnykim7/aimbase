package com.platform.runner.claudecli;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.api.filter.AgentIdRequestFilter;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.TokenUsage;
import com.platform.llm.model.ToolCall;
import com.platform.llm.model.UnifiedMessage;
import com.platform.skill.SkillSetHeader;
import com.platform.tool.SkillRef;
import com.platform.tool.DataChannelTools;
import com.platform.tool.builtin.SkillOpenTool;
import com.platform.tool.builtin.SkillReadTool;
import com.platform.tool.builtin.SkillRunTool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/**
 * CR-050 Phase 1 (PRD-306).
 * 단일 Claude CLI 프로세스 래퍼.
 *
 * 수명:
 *   new ClaudeCliWorker(...) → start() → turnFirst(...) → turn(...) * N → close()
 *
 * 중요:
 *   - stderr drain 스레드 필수 (버퍼 차면 프로세스 hang).
 *   - stdout도 별도 스레드에서 NDJSON 라인 단위로 읽어 {@code eventQueue}에 적재.
 *   - 동일 워커에 대한 {@code turn} 호출은 {@link ReentrantLock}으로 직렬화된다.
 *   - {@code --tools ""} 로 도구 전면 봉인 — 순수 LLM_CALL 경로만 지원.
 */
public class ClaudeCliWorker implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(ClaudeCliWorker.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final String REDACTED = "[REDACTED]";
    /**
     * CR-161: 계정 한도 실패 메시지의 머리. platform-core {@code ConnectionGroupSelector.ACCOUNT_LIMITED_PREFIX}
     * 와 같은 값이다. 두 모듈이 서로 의존하지 않아 한쪽을 바꾸면 다른 쪽도 바꾼다.
     */
    public static final String ACCOUNT_LIMITED_PREFIX = "cli_account_limited:";
    /**
     * CR-213 BIZ-313: 조직 설정으로 계정의 Claude Code 사용이 막힌 실패의 머리. platform-core
     * {@code ConnectionGroupSelector.ACCOUNT_DISABLED_PREFIX} 와 같은 값이다.
     */
    public static final String ACCOUNT_DISABLED_PREFIX = "cli_account_disabled:";
    /** CLI 는 이 실패를 is_error 결과의 안내 글로만 알리므로 글에서 본다. CLI 판이 바뀌어 글이 달라지면 여기를 고친다. */
    static final String ACCOUNT_DISABLED_MARKER = "has disabled claude subscription access";
    /**
     * CR-254 BIZ-371: Claude 가 계정 폴더의 API 키를 거절한 실패의 머리. platform-core
     * {@code ConnectionGroupSelector.ACCOUNT_KEY_REJECTED_PREFIX} 와 같은 값이다.
     */
    public static final String ACCOUNT_KEY_REJECTED_PREFIX = "cli_account_key_rejected:";
    /** {@link #ACCOUNT_DISABLED_MARKER} 처럼 CLI 안내 글에서만 알 수 있다. */
    static final String ACCOUNT_KEY_REJECTED_MARKER = "invalid api key";

    /** stdout 파싱 스레드가 라인별로 적재하는 이벤트 큐. consumer 측은 {@code type=result} 이벤트까지 polling. */
    private final BlockingQueue<StreamEvent> eventQueue = new LinkedBlockingQueue<>();

    private final String binaryPath;
    private final String model;            // nullable → CLI 기본값 사용
    private final String resumeSessionId;  // nullable → 신규 세션
    private final boolean forkSession;
    private final String configDir;        // CLAUDE_CONFIG_DIR, nullable
    private final Duration turnTimeout;
    /** Phase 9: --mcp-config 로 CLI 에 주입할 JSON. 비어있으면 {"mcpServers":{}} 로 격리. */
    private final String mcpConfigJson;
    /** CR-069: 도구 노출 모드 (AIMBASE/NATIVE/HYBRID). null/미설정 시 빌더 default(AIMBASE). */
    private volatile ClaudeCliCommandBuilder.ToolMode toolMode;
    /**
     * CR-126: AIMBASE 모드에서 봉인할 CLI built-in 도구 목록 override.
     * null/빈 목록이면 {@link ClaudeCliCommandBuilder#DEFAULT_SEALED_NATIVE_TOOLS} 폴백.
     * CLI 버전업으로 built-in 이 늘었을 때 재배포 없이 대응하기 위한 설정 경로.
     */
    private volatile List<String> sealedNativeTools;
    /**
     * CR-104: 이 워커가 CLI 에 허용할 도구(원본 도구명) 목록. null/빈 목록이면 미적용
     * (서버 MCP endpoint 가 노출하는 전체를 그대로 사용). 설정 시 {@code mcp__aimbase-server__<tool>}
     * 형식으로 변환해 CLI {@code --allowedTools} 로 주입 → CLI 가 가져가는 도구 = API tools 목록.
     * start() 호출 전에만 setAllowedTools 로 변경 가능.
     */
    private volatile List<String> allowedToolNames;
    /**
     * CR-117: CLI 본체 {@code Agent} 서브에이전트 차단 여부. true 면 buildCommand 가
     * {@code --disallowedTools Agent} 를 주입해 자율 서브에이전트 spawn 을 막는다.
     * 기본 false(=현행: subagent 허용). connection.config.subagent_enabled=false 일 때만 true.
     */
    private volatile boolean disallowSubagent;
    /**
     * CR-107 후속: CLI 프로세스 cwd(working directory). 워크플로우 run 격리 workspace 절대경로.
     * 설정 시 start() 가 {@code pb.directory()} 로 적용 → HYBRID 모드의 CLI 내장 Read/Bash 가
     * 상대경로(attachments/...)로도 작업장을 읽는다. null 이면 미설정(기존 동작 = 프로세스 기본 cwd).
     * start() 호출 전에만 setWorkingDirectory 로 변경 가능.
     */
    private volatile String workingDirectory;
    /** CR-104: --allowedTools 에 붙일 MCP server prefix. resolveMcpConfigJson 의 server 키와 일치해야 함. */
    private static final String MCP_SERVER_PREFIX = "mcp__aimbase-server__";
    /**
     * CR-147: 단계가 고정한 스킬과 판. 있으면 aimbase-server 항목 머리글 X-Aimbase-Skill-Set 으로 서버에 돌려주고,
     * NATIVE 면 MCP 설정을 비우지 않고 aimbase-skills 항목 하나만 넣는다(BIZ-123).
     * start() 호출 전에만 setSkillSet 으로 변경 가능.
     */
    private volatile List<SkillRef> skillSet;
    /** CR-147: NATIVE 가 스킬 지정이 있을 때만 연결하는 스킬 도구 통로의 MCP 항목 키와 서버 경로. */
    static final String SKILLS_SERVER_KEY = "aimbase-skills";
    private static final String SKILLS_PATH = "/mcp-skills";
    private static final String SKILLS_PREFIX = "mcp__" + SKILLS_SERVER_KEY + "__";
    private static final List<String> SKILL_TOOLS = List.of(SkillOpenTool.NAME, SkillReadTool.NAME, SkillRunTool.NAME);
    /**
     * CR-183: 대화 요청이면 채우는 대화 세션 번호. 있으면 모든 모드에 계산 도구 통로(aimbase-data) 항목을 더하고
     * 머리글 X-Aimbase-Session-Id 로 서버에 돌려준다(BIZ-222). start() 호출 전에만 setDataSessionId 로 변경 가능.
     */
    private volatile String dataSessionId;
    /**
     * CR-185: 이 워커의 run 번호. 대화에서는 run 번호가 대화 세션 번호라, 서버가 승인이 필요한 도구를 그 대화에
     * 묻도록 aimbase-server 항목 머리글 X-Aimbase-Session-Id 로 싣는다. 계산 도구를 붙이지 않은 대화도 물어야 해서
     * dataSessionId 와 따로 둔다. start() 호출 전에만 setRunId 로 변경 가능.
     */
    private volatile String runId;
    /** CR-217: 소비앱 공용 실행기로 온 회사 요청의 도구 토큰. 있으면 Aimbase 서버 항목의 인증을 이것으로 바꾼다. */
    private volatile String mcpTenantToken;
    /**
     * CR-182: 통로에 열 도구(DataChannelTools.NAMES 중). null 이면 data_query 하나다. 머리글
     * X-Aimbase-Channel-Tools 로 서버에 돌려줘 서버가 그 도구만 부른다(BIZ-210). start() 전에만 바꾼다.
     */
    private volatile List<String> channelTools;
    public static final String DATA_SERVER_KEY = "aimbase-data";
    private static final String DATA_PATH = "/mcp-data";
    private static final String DATA_PREFIX = "mcp__" + DATA_SERVER_KEY + "__";
    /**
     * CR-068 후속: --system-prompt flag 로 CLI 의 기본 system prompt 를 우리 prompt 로 교체.
     * null 이면 CLI 기본(Claude Code 학습 패턴) 사용. 비어있으면 SYSTEM 메시지 prepend 폴백.
     * start() 호출 전에만 setSystemPrompt 로 변경 가능.
     */
    private volatile String systemPromptOverride;
    /**
     * CR-152: CLI 가 MCP 서버 연결을 기다릴 상한. CLI 는 기본값으로 연결을 기다리지 않고 첫 턴을 시작해서,
     * 서버가 아직 붙지 않은 채 모델이 도구 없이 답을 끝낸다. null 이면 CLI 기본 상한(5초)을 쓴다.
     */
    private volatile Duration mcpConnectTimeout;
    /**
     * CR-185: CLI 가 MCP 도구 호출 하나를 기다릴 상한. CLI 기본값(60초)은 서버가 실행 전 승인을 기다리는 시간보다
     * 짧아, 사용자가 정하기 전에 호출이 끊기고 모델이 시간 초과로 답을 끝낸다. null 이면 CLI 기본값을 쓴다.
     */
    private volatile Duration mcpToolTimeout;
    /** CR-196, CR-237: 계정 인증(1년 토큰 또는 API 키). null 이면 CLI 가 계정 폴더의 로그인으로 인증한다(단위시험 전용). */
    private volatile ClaudeAccountAuth accountAuth;
    /** CR-152: 이 워커가 CLI 에 넘긴 MCP 서버 이름. 턴을 시작할 때 모두 connected 여야 한다. */
    private volatile Set<String> requiredMcpServers = Set.of();
    static final String ENV_MCP_NONBLOCKING = "MCP_CONNECTION_NONBLOCKING";
    static final String ENV_MCP_CONNECT_TIMEOUT_MS = "MCP_CONNECT_TIMEOUT_MS";
    static final String ENV_MCP_TOOL_TIMEOUT_MS = "MCP_TOOL_TIMEOUT";

    private final ReentrantLock turnLock = new ReentrantLock();
    // CR-175: 응답 중지 신호는 턴을 쥔 스레드 밖에서 온다. 질문 줄과 섞이지 않고, 다음 질문보다 먼저 CLI 에
    // 닿도록 stdin 쓰기를 이 잠금 하나로 묶는다. 가상 스레드라 synchronized 대신 ReentrantLock 이다.
    private final ReentrantLock stdinLock = new ReentrantLock();
    private volatile boolean turnActive;
    private volatile boolean interruptRequested;
    static final String INTERRUPT_REQUEST_PREFIX = "interrupt-";

    private Process process;
    private BufferedWriter stdin;
    private Thread stdoutThread;
    private Thread stderrThread;

    private volatile String sessionId;       // CLI `system/init` 이벤트에서 추출
    private volatile boolean firstTurnSent;
    /** CR-216(BIZ-320): 표준출력이 닫혔다. 턴 시작 때 큐를 비워 닫힘 표시가 지워져도 이 깃발로 안다. */
    private volatile boolean stdoutClosed;

    // CR-175: 이 CLI 프로세스에 마지막으로 보낸 깊게 생각하기 값. CLI 는 한 번 바꾼 값을 다음 질문에도 쓰므로
    // 요청 값이 이것과 다를 때만 신호를 보낸다. turnLock 안에서만 읽고 쓴다.
    private Boolean appliedThinking;
    static final String THINKING_CONTROL_SUBTYPE = "set_max_thinking_tokens";
    // CR-195: 생각 내용을 요약해 싣게 한다. 대화창 생각 칸(CR-175)이 이 글을 보여 준다.
    static final String THINKING_DISPLAY = "summarized";

    // CR-173: 실행기 전체 상한에 걸리면 풀이 쉬고 있는 워커를 닫아 자리를 낸다. 요청이 쥐고 있는 워커는 닫지 않는다.
    private final java.util.concurrent.atomic.AtomicInteger leases = new java.util.concurrent.atomic.AtomicInteger();
    // CR-173: 첫 턴(대화 전체 주입) 여부를 워커에 묶는다. 유휴 회수나 자리 내기로 새 워커가 되면 다시 첫 턴이다.
    private final java.util.concurrent.atomic.AtomicBoolean firstTurnClaimed = new java.util.concurrent.atomic.AtomicBoolean();
    private final java.util.concurrent.atomic.AtomicReference<Runnable> closeListener =
            new java.util.concurrent.atomic.AtomicReference<>();

    // CR-121: 좀비 reaper 가 idle 워커를 판별하기 위한 활동 타임스탬프.
    private final long createdAtMs = System.currentTimeMillis();
    private volatile long lastActivityMs = System.currentTimeMillis();

    /** 기본 생성자 — 도구 비연결(빈 MCP 설정) 모드. 기존 호출부 호환. */
    public ClaudeCliWorker(String binaryPath, String model, String resumeSessionId,
                           boolean forkSession, String configDir, Duration turnTimeout) {
        this(binaryPath, model, resumeSessionId, forkSession, configDir, turnTimeout, null);
    }

    public ClaudeCliWorker(String binaryPath, String model, String resumeSessionId,
                           boolean forkSession, String configDir, Duration turnTimeout,
                           String mcpConfigJson) {
        this.binaryPath = binaryPath;
        this.model = model;
        this.resumeSessionId = resumeSessionId;
        this.forkSession = forkSession;
        this.configDir = configDir;
        this.turnTimeout = turnTimeout != null ? turnTimeout : Duration.ofSeconds(300);
        this.mcpConfigJson = (mcpConfigJson == null || mcpConfigJson.isBlank())
                ? "{\"mcpServers\":{}}"
                : mcpConfigJson;
    }

    /**
     * CR-068: start() 호출 전 SYSTEM 메시지를 --system-prompt flag 로 주입할 텍스트 설정.
     * null/빈 문자열 → CLI 기본 system prompt (Claude Code 학습 패턴) 사용.
     * 설정 시 — CLI 기본 prompt 대체 + user 메시지 SYSTEM prepend 도 생략 (이중 노출 방지).
     */
    public void setSystemPromptOverride(String systemPrompt) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set systemPromptOverride after start()");
        }
        this.systemPromptOverride = (systemPrompt == null || systemPrompt.isBlank()) ? null : systemPrompt;
    }

    /** SYSTEM prepend 폴백 여부 — override 가 설정됐으면 false. */
    boolean hasSystemPromptOverride() {
        return systemPromptOverride != null;
    }

    /**
     * CR-069: start() 호출 전 도구 노출 모드 설정.
     * null 이면 빌더 default(AIMBASE) 적용.
     */
    public void setToolMode(ClaudeCliCommandBuilder.ToolMode mode) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set toolMode after start()");
        }
        this.toolMode = mode;
    }

    /**
     * CR-126: start() 호출 전, AIMBASE 봉인 대상 built-in 목록 override.
     * null/빈 목록이면 빌더 기본 상수 사용.
     */
    public void setSealedNativeTools(List<String> toolNames) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set sealedNativeTools after start()");
        }
        this.sealedNativeTools = (toolNames == null || toolNames.isEmpty()) ? null : List.copyOf(toolNames);
    }

    /**
     * CR-104: start() 호출 전, 이 워커가 CLI 에 허용할 도구(원본 도구명) 목록 설정.
     * null/빈 목록이면 미적용. 같은 runId 워커가 이미 살아있으면 호출처에서 무시(Pool 정책).
     */
    public void setAllowedTools(List<String> toolNames) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set allowedTools after start()");
        }
        this.allowedToolNames = (toolNames == null || toolNames.isEmpty()) ? null : List.copyOf(toolNames);
    }

    /**
     * CR-117: start() 호출 전, CLI 본체 {@code Agent} 서브에이전트 차단 여부 설정.
     * true 면 buildCommand 가 {@code --disallowedTools Agent} 를 주입한다. 같은 runId 워커가
     * 이미 살아있으면 호출처에서 무시(Pool 정책 — run 단위 도구 집합 고정).
     */
    public void setDisallowSubagent(boolean disallow) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set disallowSubagent after start()");
        }
        this.disallowSubagent = disallow;
    }

    /**
     * CR-107 후속: start() 호출 전, CLI 프로세스 cwd(작업장 절대경로) 설정.
     * null/빈 값이면 미적용(프로세스 기본 cwd 유지).
     */
    public void setWorkingDirectory(String dir) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set workingDirectory after start()");
        }
        this.workingDirectory = (dir == null || dir.isBlank()) ? null : dir;
    }

    /** CR-152: start() 호출 전, CLI 가 MCP 서버 연결을 기다릴 상한 설정. */
    public void setMcpConnectTimeout(Duration timeout) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set mcpConnectTimeout after start()");
        }
        this.mcpConnectTimeout = timeout;
    }

    /**
     * CR-196: start() 호출 전, CLI 가 쓸 계정의 1년 토큰 설정. 설정하면 CLAUDE_CODE_OAUTH_TOKEN 으로 넘기고
     * 그보다 앞서는 인증 값은 CLI 환경에서 뺀다. 워커 팩토리가 {@link ClaudeAccountToken#load} 로 읽어 넣는다.
     */
    public void setOauthToken(String token) {
        setAccountAuth(token == null ? null : ClaudeAccountAuth.oauth(token));
    }

    /** CR-237 BIZ-352: start() 호출 전, CLI 가 쓸 계정 인증 설정. 워커 공장이 {@link ClaudeAccountAuth#load} 로 읽어 넣는다. */
    public void setAccountAuth(ClaudeAccountAuth auth) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set account auth after start()");
        }
        this.accountAuth = auth;
    }

    /** CR-185: start() 호출 전, CLI 가 MCP 도구 호출 하나를 기다릴 상한 설정. */
    public void setMcpToolTimeout(Duration timeout) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set mcpToolTimeout after start()");
        }
        this.mcpToolTimeout = timeout;
    }

    /** CR-147: 단계가 고정한 스킬과 판. 비어 있으면 지정 없음(기존 동작). */
    public void setSkillSet(List<SkillRef> skills) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set skillSet after start()");
        }
        this.skillSet = (skills == null || skills.isEmpty()) ? null : List.copyOf(skills);
    }

    /** CR-183: 대화 세션 번호. 비어 있으면 계산 도구 통로를 붙이지 않는다(워크플로우 단계). */
    public void setDataSessionId(String sessionId) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set dataSessionId after start()");
        }
        this.dataSessionId = (sessionId == null || sessionId.isBlank()) ? null : sessionId.trim();
    }

    /** CR-217: 회사 요청의 도구 토큰. 비어 있으면 실행기 설정의 인증 그대로다. */
    public void setMcpTenantToken(String token) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set mcpTenantToken after start()");
        }
        this.mcpTenantToken = (token == null || token.isBlank()) ? null : token.trim();
    }

    public String getMcpTenantToken() {
        return mcpTenantToken;
    }

    /** CR-185: run 번호. 비어 있으면 대화 세션 머리글을 싣지 않는다. */
    public void setRunId(String runId) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set runId after start()");
        }
        this.runId = (runId == null || runId.isBlank()) ? null : runId.trim();
    }

    /** CR-182: 통로에 열 도구. 비어 있으면 data_query 하나다. */
    public void setChannelTools(List<String> tools) {
        if (process != null) {
            throw new IllegalStateException("Worker already started; cannot set channelTools after start()");
        }
        this.channelTools = (tools == null || tools.isEmpty()) ? null : List.copyOf(tools);
    }

    /** 이 CLI 가 통로에 연 도구. 통로가 없으면 빈 목록이다. 실행기가 이어 쓸지 정할 때 요청과 견준다. */
    public List<String> channelKey() {
        return channelKey(dataSessionId, channelTools);
    }

    /** 요청이 열 통로 도구. 세션이 없으면(워크플로우 단계) 통로가 없다. */
    public static List<String> channelKey(String sessionId, List<String> tools) {
        if (sessionId == null || sessionId.isBlank()) return List.of();
        return DataChannelTools.open(tools);
    }

    /** CR-196: 토큰을 넘기고, 공식 인증 순서에서 그보다 앞서는 값은 CLI 환경에서 뺀다. 토큰이 없으면 손대지 않는다. */
    static void applyOauthToken(Map<String, String> env, String token) {
        applyAccountAuth(env, token == null ? null : ClaudeAccountAuth.oauth(token));
    }

    /** CR-237: 고른 인증 하나만 CLI 환경에 넣고 다른 인증 값은 뺀다. 인증이 없으면 손대지 않는다. */
    static void applyAccountAuth(Map<String, String> env, ClaudeAccountAuth auth) {
        if (auth == null) return;
        auth.applyTo(env);
    }

    /** 프로세스 기동 + 파서/드레인 스레드 시작. 반환 후 turn*() 호출 가능 상태. */
    public synchronized void start() throws IOException {
        if (process != null) {
            throw new IllegalStateException("Worker already started");
        }
        List<String> cmd = buildCommand();
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(false);
        if (configDir != null && !configDir.isBlank()) {
            pb.environment().put("CLAUDE_CONFIG_DIR", configDir);
        }
        pb.environment().remove("CLAUDECODE");   // 중첩 세션 방지
        applyAccountAuth(pb.environment(), accountAuth);
        // CR-152: 넘긴 MCP 서버가 있으면 연결이 끝난 뒤에 첫 턴을 시작하게 한다.
        if (!requiredMcpServers.isEmpty()) {
            pb.environment().put(ENV_MCP_NONBLOCKING, "false");
            if (mcpConnectTimeout != null && mcpConnectTimeout.toMillis() > 0) {
                pb.environment().put(ENV_MCP_CONNECT_TIMEOUT_MS, String.valueOf(mcpConnectTimeout.toMillis()));
            }
            if (mcpToolTimeout != null && mcpToolTimeout.toMillis() > 0) {
                pb.environment().put(ENV_MCP_TOOL_TIMEOUT_MS, String.valueOf(mcpToolTimeout.toMillis()));
            }
        }

        // CR-107 후속: CLI cwd 를 작업장으로 설정 → HYBRID CLI 내장 Read/Bash 가 상대경로로도 작업장을 읽는다.
        // 존재하는 디렉토리일 때만 적용(없는 경로면 ProcessBuilder.start 가 IOException → 안전하게 무시).
        if (workingDirectory != null) {
            java.io.File wd = new java.io.File(workingDirectory);
            if (wd.isDirectory()) {
                pb.directory(wd);
            } else {
                log.warn("ClaudeCliWorker: workingDirectory '{}' is not a directory — using default cwd", workingDirectory);
            }
        }

        log.info("ClaudeCliWorker start: cmd={}, configDir={}, cwd={}", redactForLog(cmd), configDir,
                pb.directory() != null ? pb.directory() : "(default)");
        this.process = pb.start();
        this.stdin = new BufferedWriter(new OutputStreamWriter(
                process.getOutputStream(), StandardCharsets.UTF_8));

        // CR-163: 출력 읽기는 CLI 가 살아 있는 내내 파이프에서 기다린다. 가상 스레드로 두면 기다리는 읽기가
        // CPU 수만큼 쌓인 뒤 새 가상 스레드가 실행 자리를 얻지 못해, 다른 실행의 출력까지 읽지 못하고 멈춘다.
        this.stdoutThread = Thread.ofPlatform().daemon()
                .name("cli-worker-stdout-" + process.pid())
                .start(this::drainStdout);
        this.stderrThread = Thread.ofPlatform().daemon()
                .name("cli-worker-stderr-" + process.pid())
                .start(this::drainStderr);
    }

    /** 첫 턴: 전체 messages 주입 (CLI 맥락 초기화). */
    public LLMResponse turnFirst(List<UnifiedMessage> messages) {
        return turnInternal(messages, true);
    }

    /** CR-175: 첫 턴. {@code thinking} 이 null 이 아니면 질문 앞에 깊게 생각하기를 맞춘다. */
    public LLMResponse turnFirst(List<UnifiedMessage> messages, Boolean thinking) {
        return turnInternal0(messages, true, null, null, null, thinking, null);
    }

    /** CR-175: 이후 턴. {@code thinking} 이 null 이 아니면 질문 앞에 깊게 생각하기를 맞춘다. */
    public LLMResponse turn(UnifiedMessage lastUser, Boolean thinking) {
        return turnInternal0(List.of(lastUser), false, null, null, null, thinking, null);
    }

    /**
     * CR-178: 이후 턴. 호출자가 넘긴 대화를 스트리밍 턴과 같은 규칙({@link #trimToCurrentTurn})으로 잘라
     * 이번 질문과 이번 질문 몫 시스템 지시만 쓴다.
     */
    public LLMResponse turn(List<UnifiedMessage> messages, Boolean thinking) {
        return turnInternal0(messages, false, null, null, null, thinking, null);
    }

    /** 이후 턴: 마지막 user 메시지만 주입 (CLI가 이전 맥락 유지). */
    public LLMResponse turn(UnifiedMessage lastUser) {
        return turnInternal(List.of(lastUser), false);
    }

    /**
     * 스트리밍 턴. {@code eventConsumer} 는 stdout의 assistant 이벤트 텍스트 델타를 수신한다.
     * 최종 LLMResponse는 result 이벤트 수신 후 반환.
     */
    public LLMResponse turnStream(List<UnifiedMessage> messages, boolean first,
                                   Consumer<String> deltaConsumer) {
        return turnInternal0(messages, first, deltaConsumer, null, null, null, null);
    }

    /**
     * CR-108: 텍스트 델타 + CLI 내부 도구 관찰을 turn 도중에 실시간으로 흘리는 스트리밍 턴.
     * {@code observeConsumer} 는 tool_use(관찰 시작, output=null) / tool_result(완료, output 채워짐)를
     * 도착 즉시 수신한다 — AGENT_CALL 진행 중에도 도구 흐름을 실시간 적재하기 위함.
     */
    public LLMResponse turnStream(List<UnifiedMessage> messages, boolean first,
                                   Consumer<String> deltaConsumer,
                                   Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer) {
        return turnInternal0(messages, first, deltaConsumer, observeConsumer, null, null, null);
    }

    /**
     * CR-175: 깊게 생각하기를 맞추고 생각 내용을 {@code thinkingConsumer} 로 흘리는 스트리밍 턴.
     * {@code thinking} 이 null 이면 CLI 생각 설정에 손대지 않는다.
     */
    public LLMResponse turnStream(List<UnifiedMessage> messages, boolean first,
                                   Consumer<String> deltaConsumer,
                                   Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                   Consumer<String> thinkingConsumer, Boolean thinking) {
        return turnInternal0(messages, first, deltaConsumer, observeConsumer, thinkingConsumer, thinking, null);
    }

    /**
     * CR-192: 요청 하나의 턴 시한(BIZ-310)으로 끊는 첫 턴. {@code turnTimeout} 이 null 이면 일꾼 설정값을 턴 시작부터 센다.
     */
    public LLMResponse turnFirst(List<UnifiedMessage> messages, Boolean thinking, TurnTimeout turnTimeout) {
        return turnInternal0(messages, true, null, null, null, thinking, turnTimeout);
    }

    /** CR-192: 요청 하나의 턴 시한으로 끊는 이후 턴. 대화를 자르는 규칙은 {@link #turn(List, Boolean)} 과 같다. */
    public LLMResponse turn(List<UnifiedMessage> messages, Boolean thinking, TurnTimeout turnTimeout) {
        return turnInternal0(messages, false, null, null, null, thinking, turnTimeout);
    }

    /** CR-192: 요청 하나의 턴 시한으로 끊는 스트리밍 턴. 나머지는 CR-175 스트리밍 턴과 같다. */
    public LLMResponse turnStream(List<UnifiedMessage> messages, boolean first,
                                   Consumer<String> deltaConsumer,
                                   Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                   Consumer<String> thinkingConsumer, Boolean thinking,
                                   TurnTimeout turnTimeout) {
        return turnInternal0(messages, first, deltaConsumer, observeConsumer, thinkingConsumer, thinking, turnTimeout);
    }

    public String getSessionId() {
        return sessionId;
    }

    /** CR-175: 띄울 때 정한 모델. 실행 중에는 바꿀 수 없어 모델이 바뀌면 작업자를 새로 띄운다. */
    public String getModel() {
        return model;
    }

    public String getConfigDir() {
        return configDir;
    }

    public boolean isAlive() {
        // CR-216: 출력이 닫힌 일꾼은 살아 있어도 답을 줄 수 없어 다시 쓰지 않는다
        return process != null && process.isAlive() && !stdoutClosed;
    }

    /** CR-121: 마지막 turn 활동 시각(epoch ms) — reaper idle 판정용. */
    public long lastActivityMs() {
        return lastActivityMs;
    }

    /** CR-121: 워커 생성 시각(epoch ms). */
    public long createdAtMs() {
        return createdAtMs;
    }

    /** CR-121: 종료된 프로세스 pid(로그/진단용). */
    public long pid() {
        return process != null ? process.pid() : -1L;
    }

    public void lease() {
        leases.incrementAndGet();
    }

    public void unlease() {
        leases.updateAndGet(n -> n > 0 ? n - 1 : 0);
    }

    public boolean isLeased() {
        return leases.get() > 0;
    }

    /** 이 워커에서 처음 부르면 true. 같은 run 의 동시 호출 가운데 하나만 대화 전체를 넣는다. */
    public boolean claimFirstTurn() {
        return firstTurnClaimed.compareAndSet(false, true);
    }

    /** close 가 끝난 뒤 한 번 부른다. 풀이 실행기 전체 자리를 돌려받는 데 쓴다. */
    public void setCloseListener(Runnable listener) {
        closeListener.set(listener);
    }

    @Override
    public void close() {
        try {
            closeProcess();
        } finally {
            Runnable listener = closeListener.getAndSet(null);
            if (listener != null) listener.run();
        }
    }

    private void closeProcess() {
        if (process == null) return;
        try {
            if (stdin != null) {
                try { stdin.close(); } catch (IOException ignored) {}
            }
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        } finally {
            if (stdoutThread != null) stdoutThread.interrupt();
            if (stderrThread != null) stderrThread.interrupt();
            log.info("ClaudeCliWorker closed (pid={})", process.pid());
        }
    }

    // ─── 내부 ────────────────────────────────────────────────────────────

    private LLMResponse turnInternal(List<UnifiedMessage> messages, boolean first) {
        return turnInternal0(messages, first, null, null, null, null, null);
    }

    private LLMResponse turnInternal0(List<UnifiedMessage> messages, boolean first,
                                       Consumer<String> deltaConsumer,
                                       Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                       Consumer<String> thinkingConsumer, Boolean thinking,
                                       TurnTimeout requestTimeout) {
        if (process == null || !process.isAlive() || stdoutClosed) {
            throw new ClaudeCliException("Worker not running");
        }
        acquireTurnLock(requestTimeout);
        long start = System.currentTimeMillis();
        lastActivityMs = start; // CR-121: reaper idle 판정 갱신
        try {
            if (first && firstTurnSent) {
                throw new IllegalStateException("turnFirst already called on this worker");
            }
            if (!first && !firstTurnSent) {
                throw new IllegalStateException("turn() called before turnFirst()");
            }

            eventQueue.clear();
            if (stdoutClosed) {
                throw new ClaudeCliException("Worker not running");
            }
            stdinLock.lock();
            try {
                interruptRequested = false;
                writeThinkingControlIfChanged(thinking);
                writeUserMessages(first ? messages : trimToCurrentTurn(messages));
                turnActive = true;
            } finally {
                stdinLock.unlock();
            }
            if (first) firstTurnSent = true;

            try {
                return awaitResult(start, deltaConsumer, observeConsumer, thinkingConsumer, requestTimeout);
            } finally {
                // 끝난 뒤 늦게 온 멈춤은 CLI 가 쉬는 중에 받아 응답만 하고 넘긴다. 다음 질문보다 먼저 쓰이므로
                // 다음 턴을 멈추지 않는다.
                turnActive = false;
            }
        } catch (IOException e) {
            throw new ClaudeCliException("stdin write failed: " + e.getMessage(), e);
        } finally {
            turnLock.unlock();
        }
    }

    /**
     * 2턴째 이후 입력을 "이번 턴 몫"으로 자른다.
     *
     * <p>워커는 {@code --resume} 으로 자기 세션 이력을 이미 들고 있으므로, 호출자가 넘긴 전체 대화
     * 이력을 그대로 stdin 에 쓰면 <b>과거 사용자 질문이 매 턴 재전송</b>된다. CLI 입장에서는 이미 답한
     * 질문을 다시 받은 것이라 앞선 지시부터 재수행하고, 정작 이번 질문은 묻힌다(운영 사례:
     * "/tmp 가 어디냐" 질문에 엑셀·PPT 를 다시 만들어 답한 세션 sess-1785039270248-pyhw08hb).
     * 턴이 쌓일수록 재전송 줄 수가 늘어 응답 시간도 함께 악화된다.
     *
     * <p>비스트리밍 경로({@code RunnerService.runTurn})는 호출 전에 {@code lastUserMessage} 로 이미
     * 1개만 뽑아 넘겨 우연히 정상이었고, 스트리밍 경로만 전체를 넘겨 증상이 났다. 절단을 워커 안으로
     * 옮겨 두 경로가 같은 규칙을 따르게 한다.
     *
     * <p>TOOL_RESULT 는 도구 루프가 진행 중인 이번 턴의 입력이므로 보존한다. 마지막 USER 메시지보다
     * 뒤에 오는 TOOL_RESULT 만 남기고, 그 앞의 과거 이력은 버린다.
     *
     * <p>CR-178: 이번 질문 몫 표시가 달린 시스템 메시지(화면 맥락, 검색 자료, 기억, 프로젝트 지시문)는 CLI 세션에
     * 없는 이번 질문의 입력이라 남긴다. 표시 없는 지난 시스템 메시지는 지난 질문과 함께 이미 갔으므로 버린다.
     */
    // visible for testing
    public static List<UnifiedMessage> trimToCurrentTurn(List<UnifiedMessage> messages) {
        if (messages == null || messages.isEmpty()) return messages;
        int lastUserIdx = -1;
        for (int i = messages.size() - 1; i >= 0; i--) {
            UnifiedMessage m = messages.get(i);
            if (m != null && m.role() == UnifiedMessage.Role.USER) {
                lastUserIdx = i;
                break;
            }
        }
        // USER 가 없으면 도구 루프 중(TOOL_RESULT 만 재주입) — 전량 보존.
        if (lastUserIdx < 0) return messages;

        List<UnifiedMessage> trimmed = new ArrayList<>();
        for (int i = 0; i < lastUserIdx; i++) {
            UnifiedMessage m = messages.get(i);
            if (m != null && m.role() == UnifiedMessage.Role.SYSTEM && m.turnScoped()) {
                trimmed.add(m);
            }
        }
        for (int i = lastUserIdx; i < messages.size(); i++) {
            UnifiedMessage m = messages.get(i);
            if (m == null) continue;
            if (m.role() == UnifiedMessage.Role.USER || m.role() == UnifiedMessage.Role.TOOL_RESULT) {
                trimmed.add(m);
            }
        }
        int dropped = messages.size() - trimmed.size();
        if (dropped > 0) {
            log.debug("[CLI-STDIN] 이전 턴 이력 {}건 절단 (CLI 세션이 자체 보유) — 이번 턴 {}건만 전송",
                    dropped, trimmed.size());
        }
        return trimmed;
    }

    private void writeUserMessages(List<UnifiedMessage> messages) throws IOException {
        // CR-068 후속: systemPromptOverride 가 설정됐으면 SYSTEM 메시지는 이미 --system-prompt flag 로
        // CLI 에 주입됨 → user prepend 생략 (이중 노출 방지). 미설정 시 기존 prepend 폴백 유지.
        int lastUserIdx = -1;
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).role() == UnifiedMessage.Role.USER) {
                lastUserIdx = i;
                break;
            }
        }

        // CR-178: 대체값이 있어도 이번 질문 몫 표시가 달린 시스템 메시지는 대체값에 없는 이번 질문의 지시라 붙인다.
        // 질문이 없는 도구 루프 재주입에는 붙이지 않는다(질문과 함께 이미 갔다).
        StringBuilder systemPrefix = new StringBuilder();
        for (UnifiedMessage msg : messages) {
            if (msg.role() != UnifiedMessage.Role.SYSTEM) continue;
            boolean include = systemPromptOverride == null
                    // CR-050: SYSTEM 메시지는 첫 user 메시지 앞에 prepend (CLI stream-json 은 system role 재주입 미지원).
                    || (msg.turnScoped() && lastUserIdx >= 0);
            if (include) {
                if (systemPrefix.length() > 0) systemPrefix.append("\n\n");
                systemPrefix.append(flattenText(msg));
            }
        }

        if (lastUserIdx < 0) {
            // CR-050: 도구 루프 중 OrchestratorEngine 이 도구 결과만 다시 넣는 경우.
            for (UnifiedMessage msg : messages) {
                if (msg.role() == UnifiedMessage.Role.TOOL_RESULT) writeToolResultLine(msg);
            }
            // SYSTEM 만 있던 경우(이론적, override 없을 때만), system 만 user 라인으로 보낸다.
            if (systemPrefix.length() > 0) writeUserLine(systemPrefix.toString());
            stdin.flush();
            return;
        }

        // 새로 뜬 CLI 는 user 줄마다 따로 답하고(result 하나씩) 이 턴은 첫 result 에서 끝난다. 지난 질문을
        // 줄마다 쓰면 가장 오래된 질문의 답이 이번 답으로 나가므로(CR-175 모델 바꾸기, CR-121 쉬던 작업자
        // 정리 뒤), 지난 대화는 질문과 답째 이번 질문 앞에 붙여 한 줄로 보낸다.
        StringBuilder prefixBuilder = new StringBuilder(systemPrefix);
        String earlier = previousConversation(messages.subList(0, lastUserIdx));
        if (!earlier.isEmpty()) {
            if (prefixBuilder.length() > 0) prefixBuilder.append("\n\n");
            prefixBuilder.append(earlier);
        }
        String prefix = prefixBuilder.length() > 0 ? prefixBuilder.toString() : null;

        UnifiedMessage current = messages.get(lastUserIdx);
        // CR-098: 멀티모달(Image/Document) 블록이 있으면 stream-json content 배열로 전송.
        boolean hasMultimodal = current.content().stream()
                .anyMatch(b -> b instanceof ContentBlock.Image || b instanceof ContentBlock.Document);
        if (hasMultimodal) {
            writeUserContentBlocks(current, prefix);
        } else {
            String text = flattenText(current);
            if (prefix != null) text = prefix + "\n\n" + text;
            writeUserLine(text);
        }
        // CR-050: 이번 질문 뒤에 붙은 도구 결과(도구 루프 진행 중)는 CLI 가 기다리는 입력이라 그대로 보낸다.
        for (int i = lastUserIdx + 1; i < messages.size(); i++) {
            UnifiedMessage msg = messages.get(i);
            if (msg.role() == UnifiedMessage.Role.TOOL_RESULT) writeToolResultLine(msg);
        }
        stdin.flush();
    }

    /**
     * 이번 질문 앞의 질문과 답을 한 덩어리로 만든다. 지난 도구 결과는 짝이 되는 도구 호출이 새 CLI 에 없어
     * 넣지 않고, 지난 질문의 첨부는 글만 남는다.
     */
    // visible for testing
    public static String previousConversation(List<UnifiedMessage> earlier) {
        StringBuilder sb = new StringBuilder();
        for (UnifiedMessage m : earlier) {
            String tag = switch (m.role()) {
                case USER -> "user";
                case ASSISTANT -> "assistant";
                default -> null;
            };
            if (tag == null) continue;
            String text = flattenText(m);
            if (text.isBlank()) continue;
            sb.append('<').append(tag).append(">\n").append(text).append("\n</").append(tag).append(">\n");
        }
        return sb.length() == 0 ? "" : "<previous_conversation>\n" + sb + "</previous_conversation>";
    }

    /**
     * CR-175: 사용자가 응답을 멈추면 답하고 있는 CLI 에 멈춤 신호를 쓴다. CLI 는 그 자리에서 답을 끝내고
     * 오류 끝(result is_error)을 내며, 이 턴은 그때까지 받은 글로 정상 끝난다. 작업자를 끄지 않아 CLI 가
     * 기억하는 대화가 남고 다음 질문에 그대로 답한다.
     *
     * @return 이 턴에 멈춤을 보냈으면 true. 답하는 중이 아니면 쓰지 않고 false
     */
    public boolean interrupt() {
        stdinLock.lock();
        try {
            if (!turnActive || stdin == null || process == null || !process.isAlive()) return false;
            if (interruptRequested) return true;
            interruptRequested = true;
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("type", "control_request");
            event.put("request_id", INTERRUPT_REQUEST_PREFIX + UUID.randomUUID());
            event.put("request", Map.of("subtype", "interrupt"));
            stdin.write(MAPPER.writeValueAsString(event));
            stdin.newLine();
            stdin.flush();
            log.info("[CLI-STDIN] interrupt (session={})", sessionId);
            return true;
        } catch (IOException e) {
            log.warn("[CLI-STDIN] interrupt write failed: {}", e.getMessage());
            return false;
        } finally {
            stdinLock.unlock();
        }
    }

    /**
     * CR-175: 깊게 생각하기를 질문 줄보다 먼저 맞춘다. CLI 는 stdin 을 순서대로 읽으므로 답을 기다리지 않고
     * 질문을 이어 써도 이 질문부터 적용되고, 답(control_response)은 awaitResult 가 받는다. 끔은 한도 0, 켬은
     * 한도를 지워 CLI 기본 생각으로 돌린다. 새 예산 수치를 만들지 않는다(BIZ-150).
     */
    private void writeThinkingControlIfChanged(Boolean thinking) throws IOException {
        if (thinking == null || thinking.equals(appliedThinking)) return;
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("subtype", THINKING_CONTROL_SUBTYPE);
        request.put("max_thinking_tokens", thinking ? null : 0);
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "control_request");
        event.put("request_id", "thinking-" + UUID.randomUUID());
        event.put("request", request);
        stdin.write(MAPPER.writeValueAsString(event));
        stdin.newLine();
        appliedThinking = thinking;
        log.info("[CLI-STDIN] thinking {}", thinking ? "on" : "off");
    }

    private void writeUserLine(String text) throws IOException {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "user");
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", text);
        event.put("message", message);
        String line = MAPPER.writeValueAsString(event);
        log.info("[CLI-STDIN] writing user line: textLen={}, jsonLen={}, preview='{}'",
                text != null ? text.length() : 0,
                line.length(),
                text != null && text.length() > 200 ? text.substring(0, 200) + "..." : text);
        stdin.write(line);
        stdin.newLine();
    }

    /**
     * CR-098: 멀티모달 USER 메시지를 stream-json content 배열로 전송.
     * claude CLI(2.1.143) stream-json 이 받는 Anthropic content block 포맷 그대로:
     *   {type:"user", message:{role:"user", content:[{type:"text",...},{type:"document",source:{base64}},{type:"image",...}]}}
     * base64 source 만 지원. prefix(시스템 prepend)가 있으면 맨 앞 text 블록으로 추가.
     */
    private void writeUserContentBlocks(UnifiedMessage msg, String prefix) throws IOException {
        java.util.List<Map<String, Object>> blocks = new java.util.ArrayList<>();
        if (prefix != null && !prefix.isBlank()) {
            blocks.add(textBlock(prefix));
        }
        for (ContentBlock b : msg.content()) {
            if (b instanceof ContentBlock.Text t) {
                if (t.text() != null && !t.text().isEmpty()) blocks.add(textBlock(t.text()));
            } else if (b instanceof ContentBlock.Image img && img.isBase64()) {
                blocks.add(sourceBlock("image", img.mediaType(), img.data()));
            } else if (b instanceof ContentBlock.Document doc && doc.isBase64()) {
                blocks.add(sourceBlock("document", doc.mediaType(), doc.data()));
            }
            // URL 방식·기타 블록은 CLI stream-json 미지원 → 생략
        }
        if (blocks.isEmpty()) return;

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "user");
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", blocks);
        event.put("message", message);
        String line = MAPPER.writeValueAsString(event);
        log.info("[CLI-STDIN] writing multimodal user line: blocks={}, jsonLen={}", blocks.size(), line.length());
        stdin.write(line);
        stdin.newLine();
    }

    private static Map<String, Object> textBlock(String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "text");
        m.put("text", text);
        return m;
    }

    private static Map<String, Object> sourceBlock(String type, String mediaType, String base64) {
        Map<String, Object> source = new LinkedHashMap<>();
        source.put("type", "base64");
        source.put("media_type", mediaType);
        source.put("data", base64);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", type);
        m.put("source", source);
        return m;
    }

    private void writeToolResultLine(UnifiedMessage msg) throws IOException {
        java.util.List<Map<String, Object>> blocks = new java.util.ArrayList<>();
        for (ContentBlock b : msg.content()) {
            if (b instanceof ContentBlock.ToolResult tr) {
                Map<String, Object> block = new LinkedHashMap<>();
                block.put("type", "tool_result");
                block.put("tool_use_id", tr.toolUseId());
                block.put("content", tr.content());
                blocks.add(block);
            }
        }
        if (blocks.isEmpty()) return;
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("type", "user");
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("role", "user");
        message.put("content", blocks);
        event.put("message", message);
        String line = MAPPER.writeValueAsString(event);
        stdin.write(line);
        stdin.newLine();
    }

    private static String flattenText(UnifiedMessage msg) {
        StringBuilder sb = new StringBuilder();
        for (ContentBlock block : msg.content()) {
            if (block instanceof ContentBlock.Text t) sb.append(t.text());
        }
        return sb.toString();
    }

    /**
     * CR-192: 요청 시한이 있으면 같은 일꾼의 앞 턴을 기다리는 것도 그 시한 안에서만 한다(BIZ-310).
     * 시한이 없으면 지금처럼 앞 턴이 끝날 때까지 기다린다.
     */
    private void acquireTurnLock(TurnTimeout requestTimeout) {
        if (requestTimeout == null) {
            turnLock.lock();
            return;
        }
        long remaining = requestTimeout.remainingMs(System.currentTimeMillis());
        boolean locked;
        try {
            locked = remaining > 0 && turnLock.tryLock(remaining, TimeUnit.MILLISECONDS);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new ClaudeCliException("interrupted while waiting for the previous turn");
        }
        if (!locked) {
            throw new ClaudeCliTimeoutException(timeoutMessage(requestTimeout.limitSeconds()));
        }
    }

    private static String timeoutMessage(long seconds) {
        return "turn timeout after " + seconds + "s";
    }

    private LLMResponse awaitResult(long startMs, Consumer<String> deltaConsumer,
                                     Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer,
                                     Consumer<String> thinkingConsumer, TurnTimeout requestTimeout) {
        // CR-192: 요청 시한은 실행기가 요청을 받은 때부터, 없으면 일꾼 설정값을 턴 시작부터 센다(BIZ-310).
        long deadline = requestTimeout != null ? requestTimeout.deadlineMs() : startMs + turnTimeout.toMillis();
        long limitSeconds = requestTimeout != null ? requestTimeout.limitSeconds() : turnTimeout.toSeconds();
        StringBuilder assistantBuffer = new StringBuilder();
        TokenUsage usage = new TokenUsage(0, 0);
        double costUsd = 0.0;
        String id = UUID.randomUUID().toString();
        String modelReport = model != null ? model : "anthropic-cli";
        // CR-102: CLI 내부 도구 루프 관찰 — tool_use(assistant 이벤트) ↔ tool_result(user 이벤트) 를
        // tool_use_id 로 페어링해 LLMResponse.observedToolEvents 로 운반 (가시화 전용, 루프 재진입 아님)
        Map<String, PendingToolObservation> pendingTools = new java.util.LinkedHashMap<>();
        List<com.platform.llm.model.ObservedToolEvent> observedTools = new ArrayList<>();
        // CR-161: 계정 한도 거절 신호 뒤의 글자는 잡아 둔다. 한도 안내문이 실시간으로 먼저 나가면
        // api 의 연결 묶음이 이미 응답을 내보낸 것으로 보고 다음 계정으로 넘기지 못한다.
        RateLimitRejection rejection = null;
        List<String> heldDeltas = new ArrayList<>();
        // CR-175: 조각으로 받은 글은 받는 즉시 넘긴다. 같은 블록이 끝날 때 assistant 이벤트로 통째로 한 번 더
        // 오므로, 조각으로 받은 메시지의 그 종류 블록은 거기서 다시 넘기지 않는다.
        String partialMessageId = null;
        java.util.Set<String> textStreamed = new java.util.HashSet<>();
        java.util.Set<String> thinkingStreamed = new java.util.HashSet<>();
        // CR-230: 새 글 블록이 시작됐는지. 도구 앞에 쓴 짧은 말과 도구 뒤 답이 한 문단으로 붙지 않게 첫 조각 앞에 빈 줄을 둔다.
        boolean textBlockStarting = false;

        while (true) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                throw new ClaudeCliTimeoutException(timeoutMessage(limitSeconds));
            }
            StreamEvent ev;
            try {
                ev = eventQueue.poll(remaining, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new ClaudeCliException("interrupted while awaiting result");
            }
            if (ev == null) {
                if (!process.isAlive()) {
                    throw new ClaudeCliException(
                            "CLI process exited during turn (code=" + process.exitValue() + ")");
                }
                continue;
            }
            if (ev.kind == StreamEventKind.ERROR) {
                throw new ClaudeCliException("stdout parser error: " + ev.rawLine);
            }
            if (ev.kind == StreamEventKind.CLOSED) {
                // CR-216(BIZ-320): 출력이 닫혔으면 시한까지 기다리지 않는다. 그 전에 나온 결과는 이미 받았다
                throw new ClaudeCliException("CLI process exited during turn (code=" + exitCodeAfterClose() + ")");
            }

            Map<String, Object> json = ev.parsed;
            String type = json != null ? (String) json.get("type") : null;
            if (type == null) continue;

            switch (type) {
                case "system" -> {
                    Object sid = json.get("session_id");
                    if (sid != null && sessionId == null) {
                        sessionId = sid.toString();
                        log.debug("CLI session_id captured: {}", sessionId);
                    }
                    if ("init".equals(json.get("subtype"))) {
                        log.info("[CLI-INIT] tools={}, mcp_servers={}",
                                json.get("tools"), json.get("mcp_servers"));
                        // CR-152: 서버가 붙지 않은 채 턴을 돌리면 모델이 도구 없이 설명문만 내고 정상 종료해
                        // 호출 측이 COMPLETED 로 받는다. 시작 시점에 실패로 끊어 기존 재시도에 태운다.
                        List<String> unconnected = unconnectedMcpServers(json.get("mcp_servers"), requiredMcpServers);
                        if (!unconnected.isEmpty()) {
                            log.warn("[CLI-INIT] MCP server not connected at turn start: {}", unconnected);
                            throw new ClaudeCliException("MCP server not connected at turn start: " + unconnected);
                        }
                    }
                }
                case "stream_event" -> {
                    // 하위 에이전트의 조각은 받지 않는다. 그 글은 지금처럼 assistant 이벤트로 받는다.
                    if (json.get("parent_tool_use_id") == null && json.get("event") instanceof Map<?, ?> se) {
                        if ("message_start".equals(se.get("type"))) {
                            partialMessageId = se.get("message") instanceof Map<?, ?> m && m.get("id") != null
                                    ? m.get("id").toString() : null;
                        } else if ("content_block_start".equals(se.get("type"))
                                && se.get("content_block") instanceof Map<?, ?> cb && "text".equals(cb.get("type"))) {
                            textBlockStarting = true;
                        } else if ("content_block_delta".equals(se.get("type")) && se.get("delta") instanceof Map<?, ?> d) {
                            if ("text_delta".equals(d.get("type")) && d.get("text") instanceof String text && !text.isEmpty()) {
                                textStreamed.add(partialMessageId);
                                String piece = textBlockStarting ? joinTextBlock(assistantBuffer, text) : text;
                                textBlockStarting = false;
                                assistantBuffer.append(piece);
                                if (deltaConsumer != null) {
                                    if (rejection != null) heldDeltas.add(piece);
                                    else deltaConsumer.accept(piece);
                                }
                            } else if ("thinking_delta".equals(d.get("type"))
                                    && d.get("thinking") instanceof String thought && !thought.isEmpty()) {
                                thinkingStreamed.add(partialMessageId);
                                if (thinkingConsumer != null && rejection == null) thinkingConsumer.accept(thought);
                            }
                        }
                    }
                }
                case "assistant" -> {
                    String messageId = json.get("message") instanceof Map<?, ?> m && m.get("id") != null
                            ? m.get("id").toString() : null;
                    // CR-175: 생각 블록은 답 글에 섞지 않고 따로 흘린다. 한도 거절 뒤에는 다음 계정이 다시 답하므로 버린다.
                    String thought = thinkingStreamed.contains(messageId) ? "" : extractBlockText(json, "thinking", "thinking");
                    if (thinkingConsumer != null && rejection == null && !thought.isEmpty()) {
                        thinkingConsumer.accept(thought);
                    }
                    String delta = textStreamed.contains(messageId) ? null : extractAssistantText(json);
                    if (delta != null && !delta.isEmpty()) {
                        delta = joinTextBlock(assistantBuffer, delta);
                        assistantBuffer.append(delta);
                        if (deltaConsumer != null) {
                            if (rejection != null) heldDeltas.add(delta);
                            else deltaConsumer.accept(delta);
                        }
                    }
                    // CR-050 Phase 9: CLI 의 tool_use/tool_result 흐름은 CLI 내부에서 완결된다 (실측됨).
                    // 외부(우리 어댑터)는 관찰만 하고 OrchestratorEngine 도구 루프에 포함시키지 않는다 —
                    // 포함시키면 OrchestratorEngine 이 다음 턴 tool_result 를 주입하려 하지만 CLI 가
                    // 이미 자기 안에서 결과를 받아 다음 응답 생성 중이라 충돌한다.
                    java.util.List<ToolCall> tu = extractToolUses(json);
                    if (!tu.isEmpty()) {
                        log.info("[CLI-OBS] CLI invoked {} tool(s) internally: {}",
                                tu.size(),
                                tu.stream().map(ToolCall::name).toList());
                        // CR-102: 관찰 등록 — tool_result(user 이벤트) 도착 시 페어링
                        for (ToolCall t : tu) {
                            if (t.id() != null) {
                                pendingTools.put(t.id(), new PendingToolObservation(
                                        t.name(), t.input(), System.currentTimeMillis()));
                            } else {
                                observedTools.add(new com.platform.llm.model.ObservedToolEvent(
                                        t.name(), t.input(), null, null));
                            }
                            // CR-108: tool_use 도착 즉시 실시간 방출 (output 미수신 → null).
                            if (observeConsumer != null) {
                                observeConsumer.accept(new com.platform.llm.model.LLMStreamChunk.ObservedTool(
                                        t.id(), t.name(), t.input(), null, null));
                            }
                        }
                    }
                }
                case "user" -> {
                    // CR-102: CLI 가 내부 도구 결과를 user 메시지(tool_result 블록)로 transcript 에 흘린다
                    for (ToolResultObservation tr : extractToolResults(json)) {
                        PendingToolObservation p = pendingTools.remove(tr.toolUseId());
                        if (p != null) {
                            long durMs = System.currentTimeMillis() - p.startMs();
                            observedTools.add(new com.platform.llm.model.ObservedToolEvent(
                                    p.name(), p.input(), tr.output(), durMs));
                            // CR-108: tool_result 도착 즉시 실시간 방출 — output + durationMs 채움.
                            if (observeConsumer != null) {
                                observeConsumer.accept(new com.platform.llm.model.LLMStreamChunk.ObservedTool(
                                        tr.toolUseId(), p.name(), p.input(), tr.output(), durMs));
                            }
                        }
                    }
                }
                case "result" -> {
                    Object sid = json.get("session_id");
                    if (sid != null && sessionId == null) sessionId = sid.toString();
                    Object cost = json.get("total_cost_usd");
                    if (cost instanceof Number n) costUsd = n.doubleValue();
                    usage = parseUsage(json);
                    String finalText = assistantBuffer.toString();
                    Object resultField = json.get("result");
                    if ((finalText == null || finalText.isEmpty()) && resultField instanceof String rs) {
                        finalText = rs;
                    }
                    long latency = System.currentTimeMillis() - startMs;

                    // CR-112: CLI 가 socket closed / API 에러를 is_error:true 인 result 이벤트로 둔갑시켜
                    // 발행하는 경우(claude code stream-json: subtype=success 라도 isApiError=true 면
                    // is_error:true, error_* subtype 도 is_error:true)를 FinishReason.END 로 정상 반환하면
                    // 호출 측이 COMPLETED 로 오판해 다음 워크플로우 스텝에 쓰레기 입력(에러 텍스트)을 넘긴다.
                    // is_error 가 단일 진실 소스(success/error 모든 subtype 공통) → 예외로 승격해
                    // RunnerService→RunnerController error 이벤트→어댑터→AgentCallStepExecutor→
                    // WorkflowEngine.executeWithRetry(retry/--resume 이어하기) 정책에 태운다.
                    if (Boolean.TRUE.equals(json.get("is_error")) && interruptRequested) {
                        // CR-175: 사용자가 멈춘 턴이다. 오류로 올리지 않고 받은 데까지를 답으로 끝낸다.
                        // result 칸의 글은 CLI 의 오류 안내라 답에 쓰지 않는다.
                        finalText = assistantBuffer.toString();
                        log.info("[CLI-RESULT] stopped by user (subtype={}, latency={}ms, chars={})",
                                json.get("subtype"), latency, finalText.length());
                    } else if (Boolean.TRUE.equals(json.get("is_error"))) {
                        String subtype = json.get("subtype") != null ? json.get("subtype").toString() : "unknown";
                        String errText = (finalText != null && !finalText.isBlank())
                                ? finalText : "(no result text)";
                        log.warn("[CLI-RESULT] is_error=true (subtype={}, latency={}ms): {}",
                                subtype, latency,
                                errText.length() > 300 ? errText.substring(0, 300) + "..." : errText);
                        String failure = "CLI result reported is_error=true (subtype=" + subtype + "): " + errText;
                        if (rejection != null) {
                            throw new ClaudeCliException(ACCOUNT_LIMITED_PREFIX + "resets_at=" + rejection.resetsAt()
                                    + ":type=" + rejection.type() + ":" + failure);
                        }
                        String notice = errText.toLowerCase(Locale.ROOT);
                        if (notice.contains(ACCOUNT_DISABLED_MARKER)) {
                            throw new ClaudeCliException(ACCOUNT_DISABLED_PREFIX
                                    + ClaudeAccountToken.accountDir(configDir) + ": " + failure);
                        }
                        if (notice.contains(ACCOUNT_KEY_REJECTED_MARKER)) {
                            throw new ClaudeCliException(ACCOUNT_KEY_REJECTED_PREFIX
                                    + ClaudeAccountToken.accountDir(configDir) + ": " + failure);
                        }
                        throw new ClaudeCliException(failure);
                    }

                    // CR-161: 거절 신호가 왔어도 턴이 성공했으면 잡아 둔 글자를 받은 순서대로 내보낸다.
                    if (deltaConsumer != null) heldDeltas.forEach(deltaConsumer);

                    // CR-050 Phase 9: CLI 가 도구 루프를 자체적으로 완결하므로 외부에는 항상
                    // 최종 텍스트 + finishReason=END 만 노출. tool_use 는 toolCalls 에 싣지 않는다
                    // (실으면 외부 도구 루프가 재진입 시도 — CLI 내부 완결과 충돌).
                    // CR-102: 대신 관찰 전용 observedToolEvents 로 운반 — run 타임라인 가시화용.
                    java.util.List<ContentBlock> content = new ArrayList<>();
                    content.add(new ContentBlock.Text(finalText != null ? finalText : ""));

                    // tool_result 미도착 분(비정상 종료 등)도 input 만이라도 관찰에 포함
                    for (PendingToolObservation p : pendingTools.values()) {
                        observedTools.add(new com.platform.llm.model.ObservedToolEvent(
                                p.name(), p.input(), null, null));
                    }

                    return new LLMResponse(
                            id,
                            modelReport,
                            content,
                            java.util.List.of(),
                            usage,
                            LLMResponse.FinishReason.END,
                            latency,
                            costUsd,
                            observedTools.isEmpty() ? null : java.util.List.copyOf(observedTools)
                    );
                }
                case "control_response" -> {
                    // CR-175: 깊게 생각하기 신호가 거절되면 바라는 설정으로 답할 수 없으므로 턴을 끊는다.
                    // 멈춤 신호의 응답은 성공이든 거절이든 이 턴의 결과를 바꾸지 않는다.
                    if (json.get("response") instanceof Map<?, ?> r && "error".equals(r.get("subtype"))
                            && !String.valueOf(r.get("request_id")).startsWith(INTERRUPT_REQUEST_PREFIX)) {
                        appliedThinking = null;
                        throw new ClaudeCliException("thinking control rejected: " + r.get("error"));
                    }
                }
                case "rate_limit_event" -> {
                    log.warn("CLI rate_limit_event: {}", json);
                    RateLimitRejection r = rateLimitRejection(json);
                    if (r != null) rejection = r;
                }
                default -> log.trace("CLI event ignored: type={}", type);
            }
        }
    }

    /**
     * CR-230: 앞서 받은 글 뒤에 새 글 블록을 이을 때 둘 사이가 빈 줄이 되게 앞에 줄바꿈을 붙인 글.
     * 첫 블록이거나 이미 빈 줄로 나뉘었으면 그대로다.
     */
    static String joinTextBlock(CharSequence before, String text) {
        if (before.length() == 0) return text;
        int newlines = 0;
        for (int i = before.length() - 1; i >= 0 && newlines < 2 && before.charAt(i) == '\n'; i--) newlines++;
        for (int i = 0; i < text.length() && newlines < 2 && text.charAt(i) == '\n'; i++) newlines++;
        return newlines >= 2 ? text : "\n".repeat(2 - newlines) + text;
    }

    @SuppressWarnings("unchecked")
    private String extractAssistantText(Map<String, Object> event) {
        Object message = event.get("message");
        if (!(message instanceof Map<?, ?>)) return null;
        return extractBlockText(event, "text", "text");
    }

    /** assistant 이벤트 content[] 중 {@code blockType} 블록의 {@code field} 글을 이어 붙인다. 없으면 빈 글. */
    private static String extractBlockText(Map<String, Object> event, String blockType, String field) {
        StringBuilder sb = new StringBuilder();
        if (event.get("message") instanceof Map<?, ?> msg && msg.get("content") instanceof List<?> list) {
            for (Object b : list) {
                if (b instanceof Map<?, ?> block && blockType.equals(block.get("type"))) {
                    Object t = block.get(field);
                    if (t != null) sb.append(t);
                }
            }
        }
        return sb.toString();
    }

    /**
     * assistant 이벤트의 content[] 에서 type=tool_use 블록만 추출해 ToolCall 로 변환.
     * stream-json 포맷: {type:"tool_use", id:"toolu_...", name:"...", input:{...}}
     *
     * <p>Phase 9: MCP 채널로 노출된 도구는 CLI 가 {@code mcp__<server>__<tool>} 형식으로 발행한다.
     * OrchestratorEngine 의 ToolRegistry 는 원본 도구명({@code <tool>}) 으로 등록되어 있으므로
     * prefix 를 제거해 매핑한다.
     */
    @SuppressWarnings("unchecked")
    private java.util.List<ToolCall> extractToolUses(Map<String, Object> event) {
        Object message = event.get("message");
        if (!(message instanceof Map<?, ?> msg)) return java.util.List.of();
        Object content = msg.get("content");
        if (!(content instanceof List<?> list)) return java.util.List.of();
        java.util.List<ToolCall> out = new ArrayList<>();
        for (Object b : list) {
            if (!(b instanceof Map<?, ?> block)) continue;
            if (!"tool_use".equals(block.get("type"))) continue;
            String tid = block.get("id") != null ? block.get("id").toString() : null;
            String rawName = block.get("name") != null ? block.get("name").toString() : null;
            String name = stripMcpPrefix(rawName);
            Object input = block.get("input");
            Map<String, Object> inputMap = input instanceof Map<?, ?> m
                    ? (Map<String, Object>) m
                    : Map.of();
            out.add(new ToolCall(tid, name, inputMap));
        }
        return out;
    }

    /** CR-102: tool_use 관찰 대기 항목 (tool_result 페어링 전) */
    private record PendingToolObservation(String name, Map<String, Object> input, long startMs) {}

    /** CR-102: user 이벤트에서 추출한 tool_result 관찰 */
    private record ToolResultObservation(String toolUseId, String output) {}

    /** CR-161: 계정 한도 거절. 값이 없으면 빈 문자열이고, api 는 resets_at 이 비면 5분 뒤로 본다. */
    private record RateLimitRejection(String resetsAt, String type) {}

    /**
     * CR-161: {@code rate_limit_info.status=rejected} 일 때만 돌려준다.
     * {@code overageStatus} 는 추가 사용분 상태라 평소에도 rejected 로 와서 보지 않는다.
     */
    private static RateLimitRejection rateLimitRejection(Map<String, Object> event) {
        if (!(event.get("rate_limit_info") instanceof Map<?, ?> info)) return null;
        if (!"rejected".equals(info.get("status"))) return null;
        Object resetsAt = info.get("resetsAt");
        Object type = info.get("rateLimitType");
        return new RateLimitRejection(
                resetsAt instanceof Number n ? String.valueOf(n.longValue()) : "",
                type != null ? type.toString() : "");
    }

    /**
     * CR-102: user 이벤트의 content[] 에서 type=tool_result 블록 추출.
     * stream-json 포맷: {type:"user", message:{content:[{type:"tool_result", tool_use_id, content}]}}
     */
    private List<ToolResultObservation> extractToolResults(Map<String, Object> event) {
        Object message = event.get("message");
        if (!(message instanceof Map<?, ?> msg)) return java.util.List.of();
        Object content = msg.get("content");
        if (!(content instanceof List<?> list)) return java.util.List.of();
        List<ToolResultObservation> out = new ArrayList<>();
        for (Object b : list) {
            if (!(b instanceof Map<?, ?> block)) continue;
            if (!"tool_result".equals(block.get("type"))) continue;
            Object tid = block.get("tool_use_id");
            if (tid == null) continue;
            out.add(new ToolResultObservation(tid.toString(), flattenToolResultContent(block.get("content"))));
        }
        return out;
    }

    /** tool_result content 는 string 또는 [{type:text,text}] 배열 — 텍스트로 평탄화 */
    private static String flattenToolResultContent(Object content) {
        if (content == null) return null;
        if (content instanceof String s) return s;
        if (content instanceof List<?> list) {
            StringBuilder sb = new StringBuilder();
            for (Object b : list) {
                if (b instanceof Map<?, ?> block && "text".equals(block.get("type"))
                        && block.get("text") != null) {
                    sb.append(block.get("text"));
                }
            }
            return sb.toString();
        }
        return String.valueOf(content);
    }

    /**
     * CLI 가 발행하는 MCP 도구 이름 {@code mcp__<server>__<tool>} 에서 server prefix 를 제거.
     * 예: {@code mcp__aimbase__bash} → {@code bash}. 비-MCP 도구 이름은 그대로 반환.
     */
    public static String stripMcpPrefix(String name) {
        if (name == null || !name.startsWith("mcp__")) return name;
        int second = name.indexOf("__", 5);
        if (second < 0) return name;
        return name.substring(second + 2);
    }

    @SuppressWarnings("unchecked")
    private TokenUsage parseUsage(Map<String, Object> resultEvent) {
        // 결정 2: stream-json에서 우선 파싱, 실패 시 0 폴백.
        // CLI result 이벤트는 보통 { "usage": { "input_tokens": N, "output_tokens": N,
        //   "cache_creation_input_tokens": N, "cache_read_input_tokens": N } } 를 포함.
        Object u = resultEvent.get("usage");
        if (!(u instanceof Map<?, ?> usage)) {
            log.debug("CLI result event has no 'usage' — reporting 0 tokens (usage_unavailable=true)");
            return new TokenUsage(0, 0);
        }
        int in = asInt(usage.get("input_tokens"));
        int out = asInt(usage.get("output_tokens"));
        int cwrite = asInt(usage.get("cache_creation_input_tokens"));
        int cread = asInt(usage.get("cache_read_input_tokens"));
        return new TokenUsage(in, out, cwrite, cread, 0, 0);
    }

    private static int asInt(Object o) {
        if (o instanceof Number n) return n.intValue();
        return 0;
    }

    /**
     * CR-069: 공통 ClaudeCliCommandBuilder 사용. Worker 는 stream-json + verbose 모드 +
     * connection.config 의 {@code system_prompt_override} 를 CLI {@code --system-prompt}
     * 로 완전 교체한다 (CR-075 보강 — append 만으로는 CLI 본래의 코딩 에이전트 행동을
     * 못 덮으므로 override 가 필요).
     * tool_mode 는 application.yml 의 platform.llm.anthropic-cli.tool-mode 가 default,
     * 호출처가 setToolMode(...) 로 override.
     */
    /** CR-117: 서버 MCP 도구가 run 격리 작업장을 보도록 X-Aimbase-Workspace-Path 헤더 키. */
    private static final String WORKSPACE_HEADER = AgentIdRequestFilter.WORKSPACE_HEADER;
    private static final String SESSION_HEADER = AgentIdRequestFilter.SESSION_HEADER;
    static final String CHANNEL_TOOLS_HEADER = AgentIdRequestFilter.CHANNEL_TOOLS_HEADER;

    /**
     * CR-117: MCP config 의 aimbase-server.headers 에 {@code X-Aimbase-Workspace-Path} 헤더를 주입한다.
     *
     * <p>CLI 가 서버 MCP(file_write 등)를 호출할 때 이 헤더로 run 격리 cwd 를 전달 →
     * {@link com.platform.mcp.server.ServerMcpToolDispatcher} 가 ToolContext.workspacePath 로 채워
     * 내장 도구 cwd 와 동일 작업장을 보게 한다. CR-107 이 cwd(pb.directory)만 전파하고
     * 서버 MCP 도구는 default/general 폴백을 타던 이원화를 해소.
     *
     * <p>CR-147: 스킬 지정이 있으면 X-Aimbase-Skill-Set 머리글도 같은 자리에 넣는다.
     *
     * <p>CR-185: run 번호를 X-Aimbase-Session-Id 로 넣는다. 대화에서는 run 번호가 대화 세션이라 서버가 승인이 필요한
     * 도구를 그 대화에 묻고, 워크플로우 run 은 열린 대화 턴이 없어 실행하지 않는다(BIZ-241).
     *
     * <p>셋 다 없거나 mcpConfig 에 aimbase-server 항목이 없으면 원본을 그대로 반환(기존 동작 보존).
     */
    @SuppressWarnings("unchecked")
    public static String injectServerHeaders(String mcpConfig, String workingDir, List<SkillRef> skills,
                                      String chatSessionId) {
        Map<String, String> added = new LinkedHashMap<>();
        if (workingDir != null && !workingDir.isBlank()) {
            added.put(WORKSPACE_HEADER, workingDir);
        }
        if (skills != null && !skills.isEmpty()) {
            added.put(SkillSetHeader.NAME, SkillSetHeader.encode(skills));
        }
        if (chatSessionId != null) {
            added.put(SESSION_HEADER, chatSessionId);
        }
        if (added.isEmpty() || mcpConfig == null || mcpConfig.isBlank()) {
            return mcpConfig;
        }
        try {
            Map<String, Object> root = MAPPER.readValue(mcpConfig, MAP_TYPE);
            Object serversObj = root.get("mcpServers");
            if (!(serversObj instanceof Map)) {
                return mcpConfig;
            }
            Map<String, Object> servers = (Map<String, Object>) serversObj;
            Object serverObj = servers.get("aimbase-server");
            if (!(serverObj instanceof Map)) {
                return mcpConfig;   // 서버 MCP 미노출 (NATIVE/stdio-only) — 헤더 불필요
            }
            Map<String, Object> server = (Map<String, Object>) serverObj;
            Object headersObj = server.get("headers");
            Map<String, Object> headers = (headersObj instanceof Map)
                    ? (Map<String, Object>) headersObj
                    : new LinkedHashMap<>();
            headers.putAll(added);
            server.put("headers", headers);
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            // 파싱/직렬화 실패 시 원본 유지 — 기능 안전 폴백.
            log.warn("ClaudeCliWorker: failed to inject headers into MCP config, using original: {}",
                    e.getMessage());
            return mcpConfig;
        }
    }

    /**
     * CR-147: NATIVE 에 스킬 지정이 있을 때 넘길 MCP 설정. aimbase-server 항목을 본떠 주소만 /mcp-skills 로 바꾼
     * aimbase-skills 항목 하나다(같은 열쇠, 같은 머리글). 다른 서버 도구는 붙이지 않는다(BIZ-123).
     */
    static String skillsOnlyConfig(String mcpConfig) {
        Map<String, Object> skills = new LinkedHashMap<>(serverEntry(mcpConfig));
        skills.put("url", skillsUrl(String.valueOf(skills.get("url"))));
        try {
            return MAPPER.writeValueAsString(Map.of("mcpServers", Map.of(SKILLS_SERVER_KEY, skills)));
        } catch (Exception e) {
            throw new IllegalStateException("BIZ-123: 스킬 도구 MCP 설정을 만들지 못했습니다: " + e.getMessage(), e);
        }
    }

    /**
     * CR-147: aimbase-server 항목. 스킬 지정이 있는데 이 항목이 없으면 스킬 도구에 닿을 길이 없다.
     * 그대로 돌리면 모델이 없는 도구를 찾다가 지정과 무관한 답을 내므로 워커 기동을 실패시킨다.
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> serverEntry(String mcpConfig) {
        try {
            Map<String, Object> root = MAPPER.readValue(mcpConfig, MAP_TYPE);
            if (root.get("mcpServers") instanceof Map<?, ?> servers
                    && servers.get("aimbase-server") instanceof Map<?, ?> server
                    && server.get("url") instanceof String) {
                return (Map<String, Object>) server;
            }
        } catch (Exception e) {
            log.warn("ClaudeCliWorker: failed to read MCP config for skills: {}", e.getMessage());
        }
        throw new IllegalStateException(
                "BIZ-123: 스킬 지정이 있는데 러너 MCP 설정에 aimbase-server 항목이 없어 스킬 도구를 연결할 수 없습니다");
    }

    /**
     * CR-154: 기록에 남길 명령. --mcp-config 값 안의 머리글과 환경변수 값을 가린다. 서버 API 키가 머리글에 들어 있다.
     * 읽지 못하는 값은 통째로 가린다.
     * CR-222: 지시문(--system-prompt, --append-system-prompt)은 글자 수만 남긴다. 연결 지시문에 접속 비밀번호가
     * 글로 들어 있던 일이 있었고, 지시문은 연결 설정에서 볼 수 있어 기록에는 들어갔는지와 길이만 있으면 된다.
     */
    static List<String> redactForLog(List<String> cmd) {
        List<String> out = new ArrayList<>(cmd);
        for (int i = 0; i + 1 < out.size(); i++) {
            String flag = out.get(i);
            if ("--mcp-config".equals(flag)) {
                out.set(i + 1, redactMcpSecrets(out.get(i + 1)));
            } else if ("--system-prompt".equals(flag) || "--append-system-prompt".equals(flag)) {
                out.set(i + 1, "(" + out.get(i + 1).length() + " chars)");
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static String redactMcpSecrets(String mcpConfig) {
        try {
            Map<String, Object> root = MAPPER.readValue(mcpConfig, MAP_TYPE);
            if (root.get("mcpServers") instanceof Map<?, ?> servers) {
                for (Object server : servers.values()) {
                    if (!(server instanceof Map<?, ?> entry)) continue;
                    for (String key : List.of("headers", "env")) {
                        if (entry.get(key) instanceof Map<?, ?> values) {
                            ((Map<String, Object>) values).replaceAll((k, v) -> REDACTED);
                        }
                    }
                }
            }
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            return REDACTED;
        }
    }

    /** CR-152: MCP 설정 JSON 의 서버 이름. 읽지 못하면 빈 집합이라 연결 확인 없이 기존대로 돈다. */
    static Set<String> mcpServerNames(String mcpConfig) {
        if (mcpConfig == null || mcpConfig.isBlank()) return Set.of();
        try {
            if (MAPPER.readValue(mcpConfig, MAP_TYPE).get("mcpServers") instanceof Map<?, ?> servers) {
                Set<String> names = new LinkedHashSet<>();
                servers.keySet().forEach(k -> names.add(String.valueOf(k)));
                return Collections.unmodifiableSet(names);
            }
        } catch (Exception e) {
            log.warn("ClaudeCliWorker: failed to read MCP server names: {}", e.getMessage());
        }
        return Set.of();
    }

    /**
     * CR-152: 턴 시작(system/init) 때 connected 가 아닌 서버를 "이름=상태" 로 돌려준다. 목록에 없으면 missing.
     * init 에 mcp_servers 목록이 없으면 판단할 근거가 없어 빈 목록이다.
     */
    static List<String> unconnectedMcpServers(Object mcpServers, Set<String> required) {
        if (required.isEmpty() || !(mcpServers instanceof List<?> list)) return List.of();
        Map<String, String> status = new LinkedHashMap<>();
        for (Object o : list) {
            if (o instanceof Map<?, ?> m && m.get("name") != null) {
                status.put(String.valueOf(m.get("name")), String.valueOf(m.get("status")));
            }
        }
        List<String> unconnected = new ArrayList<>();
        for (String name : required) {
            String s = status.getOrDefault(name, "missing");
            if (!"connected".equals(s)) unconnected.add(name + "=" + s);
        }
        return unconnected;
    }

    /** aimbase-server 주소 .../mcp 를 .../mcp-skills 로. 끝이 /mcp 가 아니면 호스트 바로 아래로 둔다. */
    static String skillsUrl(String serverUrl) {
        return siblingUrl(serverUrl, SKILLS_PATH);
    }

    private static String siblingUrl(String serverUrl, String path) {
        String base = serverUrl.endsWith("/") ? serverUrl.substring(0, serverUrl.length() - 1) : serverUrl;
        if (base.endsWith("/mcp")) {
            return base.substring(0, base.length() - "/mcp".length()) + path;
        }
        return URI.create(base).resolve(path).toString();
    }

    /**
     * CR-183: MCP 설정에 aimbase-data 항목을 더한다. aimbase-server 항목을 본떠 주소를 /mcp-data 로 바꾸고
     * 머리글에 대화 세션 번호를 싣는다. 바탕 설정이 비었으면(NATIVE) 이 항목 하나가 된다.
     * aimbase-server 항목이 없으면 계산 도구에 닿을 길이 없어 바탕 설정을 그대로 돌려준다.
     * CR-182: 통로에는 도구가 늘 함께 등록돼 있으므로 이번에 연 도구를 머리글로 함께 싣는다.
     */
    @SuppressWarnings("unchecked")
    public static String withDataEntry(String baseConfig, String serverConfig, String chatSessionId, List<String> tools) {
        Map<String, Object> server;
        try {
            server = serverEntry(serverConfig);
        } catch (IllegalStateException e) {
            log.warn("ClaudeCliWorker: no aimbase-server entry, data_query channel not attached");
            return baseConfig;
        }
        Map<String, Object> data = new LinkedHashMap<>(server);
        data.put("url", siblingUrl(String.valueOf(server.get("url")), DATA_PATH));
        Map<String, Object> headers = new LinkedHashMap<>();
        if (server.get("headers") instanceof Map<?, ?> h) {
            h.forEach((k, v) -> headers.put(String.valueOf(k), v));
        }
        headers.remove(WORKSPACE_HEADER);
        headers.remove(SkillSetHeader.NAME);
        headers.put(SESSION_HEADER, chatSessionId);
        headers.put(CHANNEL_TOOLS_HEADER, DataChannelTools.encode(tools));
        data.put("headers", headers);
        try {
            Map<String, Object> root = (baseConfig == null || baseConfig.isBlank())
                    ? new LinkedHashMap<>()
                    : MAPPER.readValue(baseConfig, MAP_TYPE);
            Map<String, Object> servers = root.get("mcpServers") instanceof Map<?, ?> m
                    ? (Map<String, Object>) m
                    : new LinkedHashMap<>();
            servers.put(DATA_SERVER_KEY, data);
            root.put("mcpServers", servers);
            return MAPPER.writeValueAsString(root);
        } catch (Exception e) {
            log.warn("ClaudeCliWorker: failed to add data_query channel, using original: {}", e.getMessage());
            return baseConfig;
        }
    }

    private List<String> buildCommand() {
        // CR-104: 원본 도구명 → mcp__aimbase-server__<tool> 로 변환해 --allowedTools 주입.
        // CLI 가 MCP 서버에서 받는 도구는 server prefix 가 붙으므로 allowedTools 매칭도 같은 prefix 필요.
        // 비어있으면 null → 빌더 미적용(endpoint 노출 전체 사용).
        boolean nativeWithSkills = toolMode == ClaudeCliCommandBuilder.ToolMode.NATIVE && skillSet != null;
        List<String> mcpAllowed = null;
        if (allowedToolNames != null && !allowedToolNames.isEmpty()) {
            List<String> names = new ArrayList<>();
            // CR-183, CR-182: 통로 도구는 aimbase-server 에 없고 아래에서 aimbase-data 이름으로 더한다.
            allowedToolNames.stream().filter(n -> !DataChannelTools.NAMES.contains(n))
                    .forEach(n -> names.add(MCP_SERVER_PREFIX + n));
            // CR-147: NATIVE 의 스킬 도구는 aimbase-skills 항목에서 오므로 그 이름으로도 허용한다.
            if (nativeWithSkills) {
                allowedToolNames.stream().filter(SKILL_TOOLS::contains).forEach(n -> names.add(SKILLS_PREFIX + n));
            }
            mcpAllowed = names;
        }
        // CR-117 작업장 경로, CR-147 스킬 지정, CR-185 대화 세션 머리글을 aimbase-server 항목에 싣는다.
        String mcpConfig = injectServerHeaders(mcpConfigJson, workingDirectory, skillSet, runId);
        // CR-217: 스킬, 계산 통로 항목이 aimbase-server 머리글을 본뜨므로 그 전에 회사 도구 토큰으로 바꾼다.
        mcpConfig = McpTenantToken.apply(mcpConfig, mcpTenantToken);
        String nativeMcpConfig = null;
        if (nativeWithSkills) {
            nativeMcpConfig = skillsOnlyConfig(mcpConfig);
        } else if (skillSet != null) {
            serverEntry(mcpConfig);   // AIMBASE, HYBRID 도 스킬 도구가 실릴 aimbase-server 항목이 있어야 한다
        }
        // CR-117: subagent OFF 면 CLI 본체 Agent 도구를 --disallowedTools 로 차단(자율 서브에이전트 spawn 방지).
        List<String> disallowed = new ArrayList<>();
        if (disallowSubagent) disallowed.add("Agent");
        // CR-183: 대화 요청이면 모든 모드에 계산 도구 통로를 더한다. data_query 는 /mcp 노출 목록에 없다.
        // CR-182: create_file 도 이 통로로 싣는다. 열지 않은 통로 도구는 허용 목록이 없는 방식에서도 모델에 보이지 않게 막는다.
        if (dataSessionId != null) {
            List<String> open = channelKey();
            if (toolMode == ClaudeCliCommandBuilder.ToolMode.NATIVE) {
                nativeMcpConfig = withDataEntry(nativeMcpConfig, mcpConfig, dataSessionId, open);
            } else {
                mcpConfig = withDataEntry(mcpConfig, mcpConfig, dataSessionId, open);
            }
            if (mcpAllowed != null) {
                for (String t : open) mcpAllowed.add(DATA_PREFIX + t);
            }
            DataChannelTools.NAMES.stream().filter(t -> !open.contains(t)).forEach(t -> disallowed.add(DATA_PREFIX + t));
        }
        // CR-152: CLI 가 실제로 받는 설정은 NATIVE 면 nativeMcpConfig, 그 밖은 mcpConfig 다(빌더 resolveMcpJson 과 같은 기준).
        requiredMcpServers = mcpServerNames(
                toolMode == ClaudeCliCommandBuilder.ToolMode.NATIVE ? nativeMcpConfig : mcpConfig);
        return ClaudeCliCommandBuilder.builder(binaryPath)
                .toolMode(toolMode)               // null 이면 빌더 default(AIMBASE)
                .sealedNativeTools(sealedNativeTools)  // CR-126: null 이면 빌더 기본 상수
                .mcpConfigJson(mcpConfig)
                .nativeMcpConfigJson(nativeMcpConfig)  // CR-147: NATIVE 에서만 쓰인다. null 이면 빈 설정
                .allowedTools(mcpAllowed)         // CR-104: null 이면 빌더가 무시
                .disallowedTools(disallowed)      // CR-117, CR-182: 비어 있으면 빌더가 더하지 않는다
                .streamJson(true)
                .verbose(true)
                .includePartialMessages(true)
                .thinkingDisplay(THINKING_DISPLAY)
                .resume(resumeSessionId, forkSession)
                .systemPromptOverride(systemPromptOverride)
                .model(model)
                .build();
    }

    private void drainStdout() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) continue;
                try {
                    Map<String, Object> parsed = MAPPER.readValue(trimmed, MAP_TYPE);
                    eventQueue.offer(new StreamEvent(StreamEventKind.EVENT, parsed, trimmed));
                } catch (Exception e) {
                    log.trace("CLI stdout parse skip: {}", trimmed);
                }
            }
        } catch (IOException e) {
            if (!Thread.currentThread().isInterrupted()) {
                log.warn("CLI stdout drain error: {}", e.getMessage());
            }
        } finally {
            // CR-216(BIZ-320): 기다리는 턴에 출력이 끝났음을 알린다. 알리지 않으면 턴 시한까지 기다린다
            stdoutClosed = true;
            eventQueue.offer(new StreamEvent(StreamEventKind.CLOSED, null, null));
        }
    }

    /** 출력이 닫힌 CLI 의 종료 코드. 2초 안에 끝나지 않으면 unknown. */
    private String exitCodeAfterClose() {
        try {
            if (process.waitFor(2, TimeUnit.SECONDS)) return String.valueOf(process.exitValue());
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
        return "unknown";
    }

    private void drainStderr() {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.debug("CLI stderr: {}", line);
            }
        } catch (IOException e) {
            if (!Thread.currentThread().isInterrupted()) {
                log.warn("CLI stderr drain error: {}", e.getMessage());
            }
        }
    }

    // ─── 내부 모델 ───────────────────────────────────────────────────────

    enum StreamEventKind { EVENT, ERROR, CLOSED }

    record StreamEvent(StreamEventKind kind, Map<String, Object> parsed, String rawLine) {}
}
