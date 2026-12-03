package com.platform.agent.runner;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agent.runner.dto.RunnerCancelRequest;
import com.platform.agent.runner.dto.RunnerInterruptRequest;
import com.platform.agent.runner.dto.RunnerChatRequest;
import com.platform.agent.runner.dto.RunnerChatResponse;
import com.platform.llm.model.LLMRequest;
import com.platform.tool.DataChannelTools;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.ModelConfig;
import com.platform.llm.model.UnifiedMessage;
import com.platform.runner.claudecli.ClaudeCliCommandBuilder;
import com.platform.runner.claudecli.ClaudeCliException;
import com.platform.runner.claudecli.TurnTimeout;
import com.platform.tool.SkillRef;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CR-071 Phase 2: ClaudeCliRunner HTTP API.
 *
 * <ul>
 *   <li>POST /v1/chat            — 단발 응답</li>
 *   <li>POST /v1/chat/stream     — NDJSON 스트림 (Transfer-Encoding: chunked)</li>
 *   <li>POST /v1/cancel          — 진행 중 실행 취소</li>
 *   <li>POST /v1/interrupt       — 답하는 CLI 만 멈춤, 워커는 유지 (CR-175)</li>
 *   <li>GET  /v1/health          — Runner 상태</li>
 * </ul>
 *
 * <p>{@code aimbase.runner.enabled=true} 일 때만 활성화 (--runner-mode 진입 시 자동 설정).
 */
@RestController
@RequestMapping("/v1")
public class RunnerController {

    private static final Logger log = LoggerFactory.getLogger(RunnerController.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    public static final String RUNNER_API_KEY_HEADER = "X-Api-Key";
    /** CR-210: 요청 engine 값. 없으면 claude. */
    static final String ENGINE_CLAUDE = "claude";
    static final String ENGINE_CODEX = "codex";

    private final RunnerService service;
    private final RunnerProperties props;
    private final RunnerAccountTokenService accountTokens;
    /** CR-217: 소비앱 공용 실행기의 회사 계정 폴더. */
    private final CompanyAccounts companies;
    /** CR-217: Codex 기기 코드 로그인. */
    private final RunnerCodexLoginService codexLogins;
    private final long startedAtEpochMs = System.currentTimeMillis();

    public RunnerController(RunnerService service, RunnerProperties props, RunnerAccountTokenService accountTokens) {
        this(service, props, accountTokens, new CompanyAccounts(props),
                new RunnerCodexLoginService(props, new CompanyAccounts(props), java.time.Clock.systemUTC()));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public RunnerController(RunnerService service, RunnerProperties props, RunnerAccountTokenService accountTokens,
                            CompanyAccounts companies, RunnerCodexLoginService codexLogins) {
        this.service = service;
        this.props = props;
        this.accountTokens = accountTokens;
        this.companies = companies;
        this.codexLogins = codexLogins;
    }

    /** CR-196 PRD-641: 계정 폴더 토큰 상태. 토큰 값은 싣지 않는다. config_dir 이 비면 기본 계정 폴더다. */
    @org.springframework.web.bind.annotation.GetMapping(value = "/account-token",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> accountToken(
            @RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
            @org.springframework.web.bind.annotation.RequestParam(value = "config_dir", required = false)
            String configDir,
            @org.springframework.web.bind.annotation.RequestParam(value = "company_account", required = false)
            String companyAccount) {
        verifyApiKey(apiKey);
        // CR-217: 회사 계정 폴더면 그 폴더다(BIZ-322)
        if (str(companyAccount) != null) {
            if (str(configDir) != null) {
                throw new RunnerAccountTokenService.TokenRejected(400, CompanyAccounts.ERR_WITH_CONFIG_DIR);
            }
            return accountTokens.describeCompany(companies.claudeDir(companyAccount));
        }
        return accountTokens.describe(configDir);
    }

    /**
     * CR-196 PRD-646: 화면에서 넣은 1년 토큰을 확인 질문 뒤 그 계정 폴더에 적는다. 요청 본문은 기록하지 않는다.
     * 본문 {@code {config_dir, token, by}}.
     */
    @org.springframework.web.bind.annotation.PutMapping(value = "/account-token",
            consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> putAccountToken(
            @RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
            @RequestBody Map<String, Object> body) {
        verifyApiKey(apiKey);
        if (body == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "body required");
        String companyAccount = str(body.get("company_account"));
        if (companyAccount != null) {
            if (str(body.get("config_dir")) != null) {
                throw new RunnerAccountTokenService.TokenRejected(400, CompanyAccounts.ERR_WITH_CONFIG_DIR);
            }
            return accountTokens.putCompany(companies.claudeDir(companyAccount), str(body.get("token")),
                    str(body.get("by")));
        }
        return accountTokens.put(str(body.get("config_dir")), str(body.get("token")), str(body.get("by")));
    }

    /**
     * CR-217 PRD-677: 그 계정 폴더로 Codex 기기 코드 로그인을 띄운다. 본문 {@code {config_dir, company_account, by}}.
     * 답의 주소와 코드는 기록하지 않는다.
     */
    @PostMapping(value = "/codex-login", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> startCodexLogin(
            @RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
            @RequestBody(required = false) Map<String, Object> body) {
        verifyApiKey(apiKey);
        Map<String, Object> b = body != null ? body : Map.of();
        return codexLogins.start(str(b.get("config_dir")), str(b.get("company_account")), str(b.get("by")));
    }

    @org.springframework.web.bind.annotation.GetMapping(value = "/codex-login/{loginId}",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> codexLogin(
            @RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
            @org.springframework.web.bind.annotation.PathVariable String loginId) {
        verifyApiKey(apiKey);
        return codexLogins.get(loginId);
    }

    /**
     * CR-217 BIZ-322: 그 회사의 Claude, Codex 계정 폴더를 지운다. 그 회사 일꾼과 기다리는 로그인을 먼저 닫는다.
     * 없으면 그대로 204 다.
     */
    @org.springframework.web.bind.annotation.DeleteMapping("/company-accounts/{companyAccount}")
    public ResponseEntity<Void> deleteCompanyAccount(
            @RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
            @org.springframework.web.bind.annotation.PathVariable String companyAccount) {
        verifyApiKey(apiKey);
        CompanyAccounts.requireValid(companyAccount);
        service.cancelByPrefix(companyAccount + ":");
        codexLogins.endWaitingFor(CompanyAccounts.folder(props.getCompanyCodexBase(), companyAccount));
        companies.delete(companyAccount);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(RunnerAccountTokenService.TokenRejected.class)
    public ResponseEntity<Map<String, String>> tokenRejected(RunnerAccountTokenService.TokenRejected e) {
        return ResponseEntity.status(e.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", e.getMessage()));
    }

    private static String str(Object v) {
        return v instanceof String s && !s.isBlank() ? s : null;
    }

    @PostMapping(value = "/chat", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public RunnerChatResponse chat(@RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
                                   @RequestBody RunnerChatRequest req) {
        verifyApiKey(apiKey);
        validate(req);
        String engine = parseEngine(req.getEngine());

        LLMRequest llmRequest = toLlmRequest(req, engine);
        // CR-192: 턴 시한은 요청을 받은 이때부터 센다(BIZ-310)
        TurnTimeout turnTimeout = service.turnTimeoutFor(llmRequest);
        ClaudeCliCommandBuilder.ToolMode toolMode = parseToolMode(req.getToolMode());

        String accountDir = accountDir(req, engine);
        String tenantToken = tenantToken(req);
        LLMResponse resp = ENGINE_CODEX.equals(engine)
                ? service.chatCodex(llmRequest, toolMode, accountDir, req.getSystemPromptOverride(),
                        req.getAllowedTools(), null, null, turnTimeout, tenantToken)
                : service.chat(llmRequest, toolMode, accountDir,
                        req.getSystemPromptOverride(), req.getAllowedTools(),
                        Boolean.TRUE.equals(req.getDisallowSubagent()), req.getThinking(), turnTimeout,
                        tenantToken); // CR-117, CR-175, CR-217
        RunnerChatResponse out = toResponse(req.getRunId(), resp);
        out.setEngine(engine);
        return out;
    }

    @PostMapping(value = "/chat/stream", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<StreamingResponseBody> chatStream(
            @RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
            @RequestBody RunnerChatRequest req) {
        verifyApiKey(apiKey);
        validate(req);
        String engine = parseEngine(req.getEngine());

        LLMRequest llmRequest = toLlmRequest(req, engine);
        // CR-192: 턴 시한은 요청을 받은 이때부터 센다. 응답을 흘리는 작업이 줄 서 기다린 시간도 그 안에 든다(BIZ-310)
        TurnTimeout turnTimeout = service.turnTimeoutFor(llmRequest);
        ClaudeCliCommandBuilder.ToolMode toolMode = parseToolMode(req.getToolMode());
        // CR-217: 회사 요청의 폴더와 토큰 검사는 응답을 흘리기 전에 끝내 400 으로 돌려준다
        String accountDir = accountDir(req, engine);
        String tenantToken = tenantToken(req);

        StreamingResponseBody body = (OutputStream out) -> {
            try {
                java.util.function.Consumer<String> deltaConsumer = delta -> emitNdjsonUnchecked(out, Map.of(
                        "type", "delta",
                        "delta", delta != null ? delta : ""));
                // CR-108: CLI 내부 도구 관찰을 turn 도중 NDJSON 중간 이벤트로 흘림 (실시간 가시화).
                // output=null 이면 tool_use(시작), output 이 있으면 tool_result(완료).
                java.util.function.Consumer<com.platform.llm.model.LLMStreamChunk.ObservedTool> observeConsumer =
                        observed -> {
                            Map<String, Object> ev = new LinkedHashMap<>();
                            ev.put("type", observed.output() == null ? "tool_use" : "tool_result");
                            if (observed.toolUseId() != null) ev.put("tool_use_id", observed.toolUseId());
                            if (observed.toolName() != null) ev.put("tool_name", observed.toolName());
                            if (observed.input() != null) ev.put("input", observed.input());
                            if (observed.output() != null) ev.put("output", observed.output());
                            if (observed.durationMs() != null) ev.put("duration_ms", observed.durationMs());
                            emitNdjsonUnchecked(out, ev);
                        };
                LLMResponse resp = ENGINE_CODEX.equals(engine)
                        ? service.chatCodex(llmRequest, toolMode, accountDir, req.getSystemPromptOverride(),
                                req.getAllowedTools(), deltaConsumer, observeConsumer, turnTimeout, tenantToken)
                        : service.chatStream(
                                llmRequest, toolMode, accountDir, req.getSystemPromptOverride(),
                                deltaConsumer, req.getAllowedTools(), observeConsumer,
                                Boolean.TRUE.equals(req.getDisallowSubagent()), // CR-117
                                req.getThinking(),
                                // CR-175: CLI 생각 블록을 답 글과 따로 흘려 위젯 생각 접기로 보낸다.
                                thought -> emitNdjsonUnchecked(out, Map.of("type", "thinking", "delta", thought)),
                                turnTimeout, tenantToken);
                Map<String, Object> done = new LinkedHashMap<>();
                done.put("type", "result");
                done.put("run_id", req.getRunId());
                done.put("engine", engine);
                if (resp.usage() != null) {
                    Map<String, Object> u = new LinkedHashMap<>();
                    u.put("input_tokens", resp.usage().inputTokens());
                    u.put("output_tokens", resp.usage().outputTokens());
                    done.put("usage", u);
                }
                if (resp.finishReason() != null) done.put("finish_reason", resp.finishReason().name());
                if (resp.toolCalls() != null && !resp.toolCalls().isEmpty()) {
                    done.put("tool_calls", resp.toolCalls().stream().map(tc -> {
                        Map<String, Object> m = new LinkedHashMap<>();
                        m.put("id", tc.id());
                        m.put("name", tc.name());
                        m.put("input", tc.input());
                        return m;
                    }).toList());
                }
                emitNdjson(out, done);
                out.flush();
            } catch (RuntimeException e) {
                log.warn("/v1/chat/stream 오류: {}", e.getMessage());
                try {
                    emitNdjson(out, Map.of("type", "error", "message", String.valueOf(e.getMessage())));
                } catch (IOException ignore) {}
            }
        };
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-ndjson"))
                .body(body);
    }

    @PostMapping(value = "/cancel", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> cancel(@RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
                                      @RequestBody RunnerCancelRequest req) {
        verifyApiKey(apiKey);
        if (req == null || req.getRunId() == null || req.getRunId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "run_id required");
        }
        // CR-121: prefix=true 면 접두사로 시작하는 모든 워커를 일괄 종료(LARGE_INPUT 청크 잔여 회수).
        int n = req.isPrefix()
                ? service.cancelByPrefix(req.getRunId())
                : (service.cancel(req.getRunId()) ? 1 : 0);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cancelled", n > 0);
        result.put("closed", n);
        if (n == 0) result.put("reason", "not_found_or_failed");
        return result;
    }

    /** CR-175: 사용자의 응답 중지. 워커를 끄는 /cancel 과 달리 대화를 남긴다. */
    @PostMapping(value = "/interrupt", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> interrupt(@RequestHeader(value = RUNNER_API_KEY_HEADER, required = false) String apiKey,
                                         @RequestBody RunnerInterruptRequest req) {
        verifyApiKey(apiKey);
        if (req == null || req.getRunId() == null || req.getRunId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "run_id required");
        }
        return Map.of("interrupted", service.interrupt(req.getRunId()));
    }

    @org.springframework.web.bind.annotation.GetMapping(value = "/health",
            produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("active_runs", service.activeRunCount());
        body.put("max_workers", props.getMaxWorkers());
        body.put("uptime_seconds", (System.currentTimeMillis() - startedAtEpochMs) / 1000L);
        return body;
    }

    // ─── 내부 ─────────────────────────────────────────────────────────────

    private void verifyApiKey(String provided) {
        String expected = props.getApiKey();
        if (expected == null || expected.isBlank()) {
            // 키 미설정 = 인증 비활성 (개발/테스트 모드 전용). 운영에서는 키 필수.
            return;
        }
        if (provided == null || !expected.equals(provided)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid X-Api-Key");
        }
    }

    /**
     * CR-217 BIZ-322: 이 요청의 계정 폴더. 회사 요청(company_account)이면 회사 계정 폴더이고, 연결의 config_dir 와 함께 오거나
     * 도구 토큰 없이 오면 거절한다. 토큰 없이 띄우면 CLI 가 실행기 키로 host 테넌트 자료를 보게 된다.
     */
    String accountDir(RunnerChatRequest req, String engine) {
        String account = str(req.getCompanyAccount());
        if (account == null) return req.getConfigDir();
        if (str(req.getConfigDir()) != null) {
            throw new RunnerAccountTokenService.TokenRejected(400, CompanyAccounts.ERR_WITH_CONFIG_DIR);
        }
        CompanyAccounts.requireValid(account);
        if (str(req.getMcpTenantToken()) == null) {
            throw new RunnerAccountTokenService.TokenRejected(400, CompanyAccounts.ERR_TOKEN_REQUIRED);
        }
        return (ENGINE_CODEX.equals(engine) ? companies.codexDir(account) : companies.claudeDir(account)).toString();
    }

    /** CR-217: 회사 요청일 때만 도구 토큰을 일꾼에 싣는다. */
    private static String tenantToken(RunnerChatRequest req) {
        return str(req.getCompanyAccount()) != null ? str(req.getMcpTenantToken()) : null;
    }

    private void validate(RunnerChatRequest req) {
        if (req == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "body required");
        if (req.getRunId() == null || req.getRunId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "run_id required");
        }
        if (req.getMessages() == null || req.getMessages().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "messages required");
        }
    }

    /** CR-210: 없거나 claude 면 claude, codex 면 codex. 그 밖의 값은 400. */
    static String parseEngine(String raw) {
        if (raw == null || raw.isBlank()) return ENGINE_CLAUDE;
        String engine = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (ENGINE_CLAUDE.equals(engine) || ENGINE_CODEX.equals(engine)) return engine;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unknown engine: " + raw);
    }

    private LLMRequest toLlmRequest(RunnerChatRequest req, String engine) {
        List<UnifiedMessage> messages = RunnerService.mapMessages(req.getMessages());
        ModelConfig config = req.getMaxTokens() != null
                ? new ModelConfig(null, req.getMaxTokens(), null, null, null, null, null)
                : ModelConfig.defaults();
        // CR-210: Codex 는 모델이 비면 Codex 계정의 기본 모델로 돈다. 실행기 기본 모델은 Claude 모델이라 넣지 않는다.
        String model = (req.getModel() != null && !req.getModel().isBlank())
                ? req.getModel() : (ENGINE_CODEX.equals(engine) ? null : props.getDefaultModel());
        // CR-107 후속: working_directory → CLI cwd 전파 (Worker.pb.directory).
        org.slf4j.LoggerFactory.getLogger(RunnerController.class)
                .info("[CR107-DEBUG] toLlmRequest: runId={}, working_directory(received)={}",
                        req.getRunId(), req.getWorkingDirectory());
        // CR-212: 도구 없음 표시는 Codex 일꾼만 본다. Claude 요청은 지금처럼 비워 둔다.
        String toolChoice = ENGINE_CODEX.equals(engine) && LLMRequest.TOOL_CHOICE_NONE.equals(req.getToolChoice())
                ? LLMRequest.TOOL_CHOICE_NONE : null;
        return new LLMRequest(model, messages, null, config, true, req.getRunId(), toolChoice)
                .withWorkingDirectory(req.getWorkingDirectory())
                .withSkillSet(toSkillSet(req.getSkillSet()))
                .withDataChannel(req.getDataSessionId(), DataChannelTools.open(req.getChannelTools()))
                // CR-192: 0 이하는 싣지 않은 것으로 본다(BIZ-310)
                .withTurnTimeout(req.getTurnTimeoutMs() != null && req.getTurnTimeoutMs() > 0
                        ? java.time.Duration.ofMillis(req.getTurnTimeoutMs()) : null);
    }

    /** CR-147: skill_set 항목을 판까지 받는다. 깨진 항목은 최신 판으로 넘어가지 않게 400 이다(BIZ-123). */
    static List<SkillRef> toSkillSet(List<Map<String, Object>> raw) {
        if (raw == null || raw.isEmpty()) return null;
        List<SkillRef> skills = new ArrayList<>();
        for (Map<String, Object> item : raw) {
            if (item == null
                    || !(item.get("name") instanceof String name) || name.isBlank()
                    || !(item.get("scope") instanceof String scope) || scope.isBlank()
                    || !(item.get("version") instanceof Integer version) || version < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "skill_set item needs name, scope and version >= 1: " + item);
            }
            skills.add(new SkillRef(name, scope, version));
        }
        return skills;
    }

    /**
     * CR-161: /v1/chat 의 CLI 실패를 {@code {"error": 메시지}} 로 돌려준다. 기본 오류 본문은 메시지를 빼서
     * api 가 계정 한도({@code cli_account_limited:})를 알아보지 못하고 다음 계정으로 넘기지 못했다.
     * /v1/chat/stream 은 스트림 안에서 error 이벤트로 이미 메시지를 싣는다.
     */
    @ExceptionHandler(ClaudeCliException.class)
    public ResponseEntity<Map<String, String>> cliFailure(ClaudeCliException e) {
        log.warn("Runner /v1/chat CLI 실패: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("error", String.valueOf(e.getMessage())));
    }

    private static ClaudeCliCommandBuilder.ToolMode parseToolMode(String raw) {
        if (raw == null || raw.isBlank()) return null; // builder default
        try {
            return ClaudeCliCommandBuilder.ToolMode.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "invalid tool_mode: " + raw + " (allowed: AIMBASE, NATIVE, HYBRID)");
        }
    }

    private static RunnerChatResponse toResponse(String runId, LLMResponse resp) {
        RunnerChatResponse out = new RunnerChatResponse();
        out.setRunId(runId);
        out.setModel(resp.model());
        out.setContent(resp.textContent());
        if (resp.toolCalls() != null && !resp.toolCalls().isEmpty()) {
            out.setToolCalls(resp.toolCalls().stream().map(tc -> {
                Map<String, Object> m = new HashMap<>();
                m.put("id", tc.id());
                m.put("name", tc.name());
                m.put("input", tc.input());
                return m;
            }).toList());
        }
        if (resp.usage() != null) {
            Map<String, Object> u = new HashMap<>();
            u.put("input_tokens", resp.usage().inputTokens());
            u.put("output_tokens", resp.usage().outputTokens());
            out.setUsage(u);
        }
        if (resp.finishReason() != null) out.setFinishReason(resp.finishReason().name());
        // CR-102: CLI 내부 도구 루프 관찰 운반 (가시화 전용)
        if (resp.hasObservedToolEvents()) {
            out.setObservedToolEvents(resp.observedToolEvents().stream().map(ev -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("tool_name", ev.toolName());
                m.put("input", ev.input());
                if (ev.output() != null) m.put("output", ev.output());
                if (ev.durationMs() != null) m.put("duration_ms", ev.durationMs());
                return m;
            }).toList());
        }
        return out;
    }

    private static void emitNdjson(OutputStream out, Map<String, Object> event) throws IOException {
        try {
            byte[] line = (MAPPER.writeValueAsString(event) + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
            out.write(line);
            out.flush();
        } catch (JsonProcessingException e) {
            throw new IOException(e);
        }
    }

    /** Consumer 람다용 — IOException 을 RuntimeException 으로 래핑. */
    private static void emitNdjsonUnchecked(OutputStream out, Map<String, Object> event) {
        try {
            emitNdjson(out, event);
        } catch (IOException e) {
            throw new RuntimeException("NDJSON write 실패", e);
        }
    }
}
