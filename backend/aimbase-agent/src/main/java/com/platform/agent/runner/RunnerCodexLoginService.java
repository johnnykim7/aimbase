package com.platform.agent.runner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CR-217 PRD-677: 그 계정 폴더(CODEX_HOME)로 Codex 기기 코드 로그인을 띄우고 상태를 둔다.
 *
 * <p>출력에서 주소와 코드를 읽어 돌려주고, 프로세스는 계정 주인이 다른 기기에서 승인할 때까지 기다린다. 주소와 코드는 응답에만
 * 싣고 기록에는 남기지 않는다. 같은 폴더에 기다리는 로그인이 있으면 그것을 끝내고 새로 띄운다.</p>
 */
public class RunnerCodexLoginService {

    private static final Logger log = LoggerFactory.getLogger(RunnerCodexLoginService.class);

    public static final String WAITING = "WAITING";
    public static final String DONE = "DONE";
    public static final String FAILED = "FAILED";
    public static final String EXPIRED = "EXPIRED";
    public static final String ERR_NOT_FOUND = "codex_login_not_found";
    public static final String ERR_START = "codex_login_start_failed";

    static final Duration READ_TIMEOUT = Duration.ofSeconds(30);
    static final Duration KEEP_ENDED = Duration.ofHours(1);
    static final Pattern URL = Pattern.compile("https://\\S+");
    static final Pattern CODE = Pattern.compile("\\b[A-Z0-9]{4,}(?:-[A-Z0-9]{4,})+\\b");
    private static final Pattern ANSI = Pattern.compile("\\u001B\\[[0-9;?]*[ -/]*[@-~]");

    /** 로그인 프로세스를 띄운다. 시험에서는 가짜로 바꾼다. */
    @FunctionalInterface
    public interface Launcher {
        Process launch(List<String> command, Path codexHome) throws IOException;
    }

    static final class Login {
        final String id;
        final String folderKey;
        final Process process;
        final Instant expiresAt;
        volatile String state = WAITING;
        volatile Instant endedAt;

        Login(String id, String folderKey, Process process, Instant expiresAt) {
            this.id = id;
            this.folderKey = folderKey;
            this.process = process;
            this.expiresAt = expiresAt;
        }
    }

    private final RunnerProperties props;
    private final CompanyAccounts companies;
    private final Launcher launcher;
    private final Clock clock;
    private final Map<String, Login> logins = new ConcurrentHashMap<>();
    private final Map<String, String> waitingByFolder = new ConcurrentHashMap<>();

    public RunnerCodexLoginService(RunnerProperties props, CompanyAccounts companies, Clock clock) {
        this(props, companies, defaultLauncher(), clock);
    }

    RunnerCodexLoginService(RunnerProperties props, CompanyAccounts companies, Launcher launcher, Clock clock) {
        this.props = props;
        this.companies = companies;
        this.launcher = launcher;
        this.clock = clock;
    }

    /**
     * @param configDir      연결의 계정 폴더. 회사 요청이 아니면 이 폴더다(비면 Codex 기본 폴더)
     * @param companyAccount 회사 테넌트 ID. 있으면 회사 Codex 계정 폴더다
     * @param by             api 가 정한 넣는 쪽. 회사 폴더가 아니고 이 실행기가 platform 관리면 platform 만 받는다
     */
    public Map<String, Object> start(String configDir, String companyAccount, String by) {
        Path home;
        if (companyAccount != null) {
            if (configDir != null) throw new RunnerAccountTokenService.TokenRejected(400, CompanyAccounts.ERR_WITH_CONFIG_DIR);
            home = companies.codexDir(companyAccount);
        } else {
            if (RunnerAccountTokenService.MANAGED_BY_PLATFORM.equalsIgnoreCase(strip(props.getTokenManagedBy()))
                    && !RunnerAccountTokenService.MANAGED_BY_PLATFORM.equals(by)) {
                throw new RunnerAccountTokenService.TokenRejected(409, RunnerAccountTokenService.ERR_PLATFORM_MANAGED);
            }
            home = configDir != null ? Path.of(configDir) : null;
        }
        purge();
        String folderKey = home != null ? home.toAbsolutePath().normalize().toString() : "(default)";
        endWaiting(folderKey);

        Process process;
        try {
            process = launcher.launch(List.of(props.getCodexBinary(), "login", "--device-auth"), home);
        } catch (IOException e) {
            log.warn("[CR-217] Codex 로그인을 띄우지 못함: folder={}, {}", folderKey, e.getClass().getSimpleName());
            throw new RunnerAccountTokenService.TokenRejected(500, ERR_START);
        }
        Instant expiresAt = clock.instant().plusSeconds(props.getCodexLoginTimeoutSeconds());
        Login login = new Login(UUID.randomUUID().toString(), folderKey, process, expiresAt);

        CompletableFuture<String[]> prompt = new CompletableFuture<>();
        Thread.ofVirtual().start(() -> readOutput(process, prompt));
        String[] urlAndCode;
        try {
            urlAndCode = prompt.get(READ_TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            stop(process);
            log.warn("[CR-217] Codex 로그인 주소와 코드를 {}초 안에 읽지 못함: folder={}", READ_TIMEOUT.toSeconds(), folderKey);
            throw new RunnerAccountTokenService.TokenRejected(500, ERR_START);
        }
        logins.put(login.id, login);
        waitingByFolder.put(folderKey, login.id);
        Thread.ofVirtual().start(() -> watch(login));
        log.info("[CR-217] Codex 로그인 띄움: login_id={}, folder={}", login.id, folderKey);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("login_id", login.id);
        out.put("verification_url", urlAndCode[0]);
        out.put("user_code", urlAndCode[1]);
        out.put("expires_at", iso(expiresAt));
        return out;
    }

    public Map<String, Object> get(String loginId) {
        purge();
        Login login = loginId != null ? logins.get(loginId) : null;
        if (login == null) throw new RunnerAccountTokenService.TokenRejected(404, ERR_NOT_FOUND);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("login_id", login.id);
        out.put("state", login.state);
        out.put("expires_at", iso(login.expiresAt));
        return out;
    }

    /** 그 폴더에서 기다리는 로그인을 끝낸다. 회사 계정 폴더를 지우기 전에 부른다. */
    public void endWaitingFor(Path codexHome) {
        endWaiting(codexHome.toAbsolutePath().normalize().toString());
    }

    private void endWaiting(String folderKey) {
        String id = waitingByFolder.remove(folderKey);
        Login old = id != null ? logins.get(id) : null;
        if (old != null && WAITING.equals(old.state)) {
            old.state = FAILED;
            old.endedAt = clock.instant();
            stop(old.process);
            log.info("[CR-217] 기다리던 Codex 로그인을 끝냄: login_id={}, folder={}", old.id, folderKey);
        }
    }

    /** 출력에서 주소와 코드를 찾는다. 찾은 뒤에도 끝까지 읽어 프로세스가 출력에 막히지 않게 한다. */
    private static void readOutput(Process process, CompletableFuture<String[]> prompt) {
        String url = null;
        String code = null;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (prompt.isDone()) continue;
                String clean = ANSI.matcher(line).replaceAll("");
                if (url == null) {
                    Matcher m = URL.matcher(clean);
                    if (m.find()) url = m.group();
                }
                if (code == null) {
                    Matcher m = CODE.matcher(clean);
                    if (m.find()) code = m.group();
                }
                if (url != null && code != null) prompt.complete(new String[]{url, code});
            }
        } catch (IOException ignored) {
            // 프로세스가 끝나면 읽기도 끝난다
        }
        if (!prompt.isDone()) prompt.completeExceptionally(new IllegalStateException("no device code in output"));
    }

    private void watch(Login login) {
        long waitMs = Math.max(0, Duration.between(clock.instant(), login.expiresAt).toMillis());
        String result;
        try {
            if (login.process.waitFor(waitMs, TimeUnit.MILLISECONDS)) {
                result = login.process.exitValue() == 0 ? DONE : FAILED;
            } else {
                stop(login.process);
                result = EXPIRED;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            stop(login.process);
            result = FAILED;
        }
        if (WAITING.equals(login.state)) {
            login.state = result;
            login.endedAt = clock.instant();
        }
        waitingByFolder.remove(login.folderKey, login.id);
        log.info("[CR-217] Codex 로그인 끝남: login_id={}, folder={}, state={}", login.id, login.folderKey, login.state);
    }

    /** 프로세스와 그 아래 프로세스를 끝낸다. npm 으로 깐 codex 는 node 가 실제 codex 를 자식으로 띄워 node 만 끝내면 자식이 남는다. */
    static void stop(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    private void purge() {
        Instant cutoff = clock.instant().minus(KEEP_ENDED);
        logins.values().removeIf(l -> l.endedAt != null && l.endedAt.isBefore(cutoff));
    }

    static Launcher defaultLauncher() {
        return (command, codexHome) -> {
            ProcessBuilder pb = new ProcessBuilder(new ArrayList<>(command)).redirectErrorStream(true);
            if (codexHome != null) pb.environment().put("CODEX_HOME", codexHome.toString());
            Process p = pb.start();
            p.getOutputStream().close();
            return p;
        };
    }

    private static String iso(Instant t) {
        return OffsetDateTime.ofInstant(t, ZoneOffset.UTC).toString();
    }

    private static String strip(String s) {
        return s == null ? null : s.strip();
    }

    int loginCount() {
        return logins.size();
    }

    boolean isWaiting(String folderKey) {
        return Objects.nonNull(waitingByFolder.get(folderKey));
    }
}
