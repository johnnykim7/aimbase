package com.platform.clitoken;

import com.platform.auth.UserPrincipal;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.adapter.ClaudeCliAdapter;
import com.platform.llm.adapter.ClaudeCliRunnerClient;
import com.platform.llm.adapter.ClaudeCliRunnerClient.AccountTokenReply;
import com.platform.llm.adapter.CodexCliAdapter;
import com.platform.policy.AuditLogger;
import com.platform.repository.ConnectionRepository;
import com.platform.service.AgentEndpoint;
import com.platform.service.AgentRegistryService;
import com.platform.sharedrunner.SharedRunnerService;
import com.platform.tenant.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * CR-217 PRD-677: Codex 연결의 계정 폴더에 기기 코드 로그인을 띄우고 상태를 묻는다.
 *
 * <p>실행기 찾기는 대화와 같다. 자기 테넌트에 실행기가 있으면 연결의 계정 폴더, 없으면 소비앱 공용 실행기의 회사 계정 폴더다.
 * 주소와 코드는 응답에만 싣고 기록에는 로그인 번호, 폴더, 결과만 남긴다.</p>
 */
@Service
public class CodexLoginService {

    private static final Logger log = LoggerFactory.getLogger(CodexLoginService.class);

    public static final String ERR_NOT_SERVER_RUNNER = "codex_login_not_server_runner";
    public static final String ERR_START_FAILED = "codex_login_start_failed";

    private final ConnectionRepository connections;
    private final AgentRegistryService agents;
    private final ClaudeCliRunnerClient runner;
    private final SharedRunnerService sharedRunners;
    private final AuditLogger audit;

    public CodexLoginService(ConnectionRepository connections, AgentRegistryService agents,
                             ClaudeCliRunnerClient runner, SharedRunnerService sharedRunners, AuditLogger audit) {
        this.connections = connections;
        this.agents = agents;
        this.runner = runner;
        this.sharedRunners = sharedRunners;
        this.audit = audit;
    }

    record Reach(AgentEndpoint endpoint, String runnerApiKey, String configDir, String companyAccount) {
        String folder() {
            return companyAccount != null ? "company:" + companyAccount : (configDir != null ? configDir : "");
        }
    }

    public Map<String, Object> start(String connectionId, UserPrincipal principal, String ip) {
        ConnectionEntity conn = codexConnection(connectionId);
        Reach reach = reach(conn);
        String by = principal != null && principal.isImpersonating()
                ? CliAccountTokenService.BY_PLATFORM : CliAccountTokenService.BY_TENANT;
        AccountTokenReply reply = call(reach, () -> runner.startCodexLogin(reach.endpoint(), reach.configDir(),
                reach.companyAccount(), by, reach.runnerApiKey()));
        Object loginId = reply.body().get("login_id");
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("by", by);
        detail.put("actor", principal != null ? principal.getEmail() : null);
        detail.put("folder", reach.folder());
        detail.put("login_id", loginId);
        detail.put("result", reply.ok() ? "STARTED" : "REJECTED:" + reply.error());
        audit.log("codex_login_start", "connection:" + connectionId,
                principal != null ? principal.getId() : null, null, detail, ip);
        log.info("[CR-217] Codex 로그인 띄움: connection={}, folder={}, login_id={}, status={}", connectionId,
                reach.folder(), loginId, reply.status());
        return okOrThrow(reply);
    }

    public Map<String, Object> get(String connectionId, String loginId) {
        ConnectionEntity conn = codexConnection(connectionId);
        Reach reach = reach(conn);
        AccountTokenReply reply = call(reach, () -> runner.codexLogin(reach.endpoint(), loginId, reach.runnerApiKey()));
        if (reply.status() == 404) {
            throw new CliTokenApiException(HttpStatus.NOT_FOUND, "codex_login_not_found");
        }
        Map<String, Object> body = okOrThrow(reply);
        Object state = body.get("state");
        if (state != null && !"WAITING".equals(state)) {
            log.info("[CR-217] Codex 로그인 결과: connection={}, folder={}, login_id={}, state={}", connectionId,
                    reach.folder(), loginId, state);
        }
        return body;
    }

    private ConnectionEntity codexConnection(String connectionId) {
        ConnectionEntity conn = connections.findById(connectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Connection not found: " + connectionId));
        boolean codex = CodexCliAdapter.PROVIDER.equals(ConnectionAdapterFactory.normalizeAdapterType(conn.getAdapter()));
        if (!codex || text(config(conn).get("agent_name")).isEmpty()) {
            throw new CliTokenApiException(HttpStatus.BAD_REQUEST, ERR_NOT_SERVER_RUNNER);
        }
        return conn;
    }

    /** 자기 테넌트 실행기, 없으면 소비앱 공용 실행기. 둘 다 없거나 꺼져 있으면 503. */
    private Reach reach(ConnectionEntity conn) {
        Map<String, Object> cfg = config(conn);
        String agentName = text(cfg.get("agent_name"));
        Optional<AgentEndpoint> own = agents.resolveActiveByAgentName(agentName);
        if (own.isPresent()) {
            String key = text(cfg.get("runner_api_key"));
            String dir = text(cfg.get("config_dir"));
            return new Reach(own.get(), key.isEmpty() ? null : key, dir.isEmpty() ? null : dir, null);
        }
        try {
            return sharedRunners.resolve(TenantContext.getTenantId(), agentName)
                    .map(r -> new Reach(r.endpoint(), r.runnerApiKey(), null, r.company().account()))
                    .orElseThrow(() -> new CliTokenApiException(HttpStatus.SERVICE_UNAVAILABLE,
                            CliAccountTokenService.ERR_OFFLINE));
        } catch (CliTokenApiException e) {
            throw e;
        } catch (RuntimeException offline) {
            throw new CliTokenApiException(HttpStatus.SERVICE_UNAVAILABLE, CliAccountTokenService.ERR_OFFLINE);
        }
    }

    @FunctionalInterface
    private interface RunnerCall {
        AccountTokenReply run() throws IOException, InterruptedException;
    }

    private AccountTokenReply call(Reach reach, RunnerCall c) {
        try {
            return c.run();
        } catch (IOException e) {
            String reason = ClaudeCliAdapter.classifyRunnerFailure(e);
            log.warn("[CR-217] Codex 로그인 실행기 호출 실패: folder={}, {}", reach.folder(), reason);
            throw new CliTokenApiException(HttpStatus.SERVICE_UNAVAILABLE, "cli_runner_unreachable:" + reason + ":");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CliTokenApiException(HttpStatus.SERVICE_UNAVAILABLE, "cli_runner_unreachable:INTERRUPTED:");
        }
    }

    private static Map<String, Object> okOrThrow(AccountTokenReply reply) {
        if (reply.ok()) return reply.body();
        String code = reply.error();
        if ((reply.status() == 400 || reply.status() == 409) && code != null) {
            throw new CliTokenApiException(HttpStatus.valueOf(reply.status()), code);
        }
        if (ERR_START_FAILED.equals(code)) {
            throw new CliTokenApiException(HttpStatus.BAD_GATEWAY, ERR_START_FAILED);
        }
        throw new CliTokenApiException(HttpStatus.BAD_GATEWAY, "cli_runner_error:" + reply.status());
    }

    private static Map<String, Object> config(ConnectionEntity conn) {
        return conn.getConfig() != null ? conn.getConfig() : Map.of();
    }

    private static String text(Object o) {
        return o == null ? "" : o.toString().strip();
    }
}
