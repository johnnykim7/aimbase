package com.platform.agent.runner;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CR-217 TC-CODEXLOGIN-001: 가짜 codex 로 기기 코드 로그인의 주소, 코드, 상태를 본다. */
@DisplayName("Codex 기기 코드 로그인 (CR-217, PRD-677)")
class RunnerCodexLoginServiceTest {

    @TempDir Path tmp;

    private RunnerProperties props;
    private CompanyAccounts companies;
    private final List<Process> started = new ArrayList<>();
    private final AtomicReference<Path> lastHome = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        props = new RunnerProperties();
        props.setCompanyCodexBase(tmp.resolve("codex").toString());
        props.setCompanyClaudeBase(tmp.resolve("claude").toString());
        props.setCodexLoginTimeoutSeconds(30);
        companies = new CompanyAccounts(props);
    }

    @AfterEach
    void tearDown() {
        started.forEach(p -> {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
        });
    }

    private RunnerCodexLoginService service(String script) {
        return new RunnerCodexLoginService(props, companies, (command, home) -> {
            lastHome.set(home);
            Process p = new ProcessBuilder("/bin/sh", "-c", script).redirectErrorStream(true).start();
            started.add(p);
            return p;
        }, Clock.systemUTC());
    }

    private static final String PROMPT = "printf '\\033[1mFollow these steps\\033[0m\\n"
            + "1. Open https://auth.openai.com/codex/device in your browser\\n"
            + "2. Enter this one-time code \\033[94mABCD-12345\\033[0m\\n'; ";

    private static String awaitState(RunnerCodexLoginService s, String id, String expected) throws InterruptedException {
        String state = null;
        for (int i = 0; i < 100; i++) {
            state = (String) s.get(id).get("state");
            if (expected.equals(state)) return state;
            Thread.sleep(50);
        }
        return state;
    }

    @Test
    @DisplayName("출력에서 주소와 코드를 읽고 회사 Codex 폴더를 CODEX_HOME 으로 쓴다. 0 으로 끝나면 DONE")
    void reads_prompt_and_done() throws Exception {
        RunnerCodexLoginService s = service(PROMPT + "sleep 0.3; exit 0");

        Map<String, Object> out = s.start(null, "acme_co", "tenant");

        assertThat(out.get("verification_url")).isEqualTo("https://auth.openai.com/codex/device");
        assertThat(out.get("user_code")).isEqualTo("ABCD-12345");
        assertThat(out).containsKeys("login_id", "expires_at");
        assertThat(lastHome.get()).isEqualTo(tmp.resolve("codex/acme_co").toAbsolutePath().normalize());
        String id = (String) out.get("login_id");
        assertThat(s.get(id).get("state")).isEqualTo(RunnerCodexLoginService.WAITING);
        assertThat(awaitState(s, id, RunnerCodexLoginService.DONE)).isEqualTo(RunnerCodexLoginService.DONE);
    }

    @Test
    @DisplayName("0 이 아니면 FAILED")
    void nonzero_failed() throws Exception {
        RunnerCodexLoginService s = service(PROMPT + "sleep 0.3; exit 3");
        String id = (String) s.start(null, "acme_co", "tenant").get("login_id");
        assertThat(awaitState(s, id, RunnerCodexLoginService.FAILED)).isEqualTo(RunnerCodexLoginService.FAILED);
    }

    @Test
    @DisplayName("기한이 지나면 EXPIRED 이고 프로세스를 끝낸다")
    void expires_and_kills() throws Exception {
        props.setCodexLoginTimeoutSeconds(1);
        RunnerCodexLoginService s = service(PROMPT + "sleep 30");
        String id = (String) s.start(null, "acme_co", "tenant").get("login_id");

        assertThat(awaitState(s, id, RunnerCodexLoginService.EXPIRED)).isEqualTo(RunnerCodexLoginService.EXPIRED);
        Thread.sleep(200);
        assertThat(started.get(0).isAlive()).isFalse();
    }

    @Test
    @DisplayName("앞 로그인을 끝낼 때 그 아래 프로세스도 끝낸다. npm 으로 깐 codex 는 node 아래에서 실제 codex 가 돈다")
    void ends_child_processes_too() throws Exception {
        RunnerCodexLoginService s = service(PROMPT + "sleep 30 & wait");
        s.start(null, "acme_co", "tenant");
        List<ProcessHandle> children = List.of();
        for (int i = 0; i < 40 && children.isEmpty(); i++) {
            children = started.get(0).descendants().toList();
            if (children.isEmpty()) Thread.sleep(50);
        }
        assertThat(children).isNotEmpty();

        s.start(null, "acme_co", "tenant");
        Thread.sleep(300);
        assertThat(children).noneMatch(ProcessHandle::isAlive);
    }

    @Test
    @DisplayName("같은 폴더에 다시 띄우면 앞의 것을 끝내고 뒤의 것만 기다린다")
    void restart_same_folder_ends_previous() throws Exception {
        RunnerCodexLoginService s = service(PROMPT + "sleep 30");
        String first = (String) s.start(null, "acme_co", "tenant").get("login_id");
        String second = (String) s.start(null, "acme_co", "tenant").get("login_id");

        assertThat(s.get(first).get("state")).isEqualTo(RunnerCodexLoginService.FAILED);
        assertThat(s.get(second).get("state")).isEqualTo(RunnerCodexLoginService.WAITING);
        Thread.sleep(200);
        assertThat(started.get(0).isAlive()).isFalse();
        assertThat(started.get(1).isAlive()).isTrue();
    }

    @Test
    @DisplayName("주소와 코드를 못 읽으면 500 codex_login_start_failed 이고 프로세스를 끝낸다")
    void no_prompt_fails() {
        RunnerCodexLoginService s = service("echo nothing here; exit 1");
        assertThatThrownBy(() -> s.start(null, "acme_co", "tenant"))
                .isInstanceOf(RunnerAccountTokenService.TokenRejected.class)
                .hasMessage(RunnerCodexLoginService.ERR_START);
    }

    @Test
    @DisplayName("회사 폴더가 아니고 platform 관리 실행기면 by=platform 만 받는다")
    void platform_managed_own_folder() {
        props.setTokenManagedBy("platform");
        RunnerCodexLoginService s = service(PROMPT + "exit 0");
        assertThatThrownBy(() -> s.start(tmp.resolve("own").toString(), null, "tenant"))
                .hasMessage(RunnerAccountTokenService.ERR_PLATFORM_MANAGED);
        assertThat(s.start(null, "acme_co", "tenant")).containsKey("login_id");
    }
}
