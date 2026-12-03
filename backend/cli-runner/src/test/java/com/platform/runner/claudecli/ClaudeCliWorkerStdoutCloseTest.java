package com.platform.runner.claudecli;

import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.UnifiedMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CR-216 TC-CLIEOF-001, 002: 턴 도중 CLI 가 끝나면 턴 시한을 기다리지 않고 곧바로 실패하고(BIZ-320),
 * 결과를 낸 뒤 끝난 CLI 의 답은 정상으로 받는다.
 */
class ClaudeCliWorkerStdoutCloseTest {

    private static final String INIT = "{\"type\":\"system\",\"subtype\":\"init\",\"session_id\":\"sess-eof\"}";
    private static final String RESULT_OK = "{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":false,"
            + "\"result\":\"done\",\"session_id\":\"sess-eof\",\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";

    @TempDir
    Path tempDir;

    private final List<ClaudeCliWorker> workers = new ArrayList<>();

    @AfterEach
    void teardown() {
        workers.forEach(ClaudeCliWorker::close);
    }

    @Test
    void cli_exiting_mid_turn_fails_the_turn_without_waiting_for_the_limit() throws IOException {
        ClaudeCliWorker w = start("read -r line\nexit 3\n");

        long begin = System.currentTimeMillis();
        assertThatThrownBy(() -> w.turnFirst(user("go"), null, null))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage("CLI process exited during turn (code=3)");
        assertThat(System.currentTimeMillis() - begin).isLessThan(5000);
        assertThat(w.isAlive()).isFalse();
    }

    @Test
    void result_written_before_exit_is_returned() throws IOException {
        ClaudeCliWorker w = start("read -r line\necho '" + RESULT_OK + "'\nexit 0\n");

        LLMResponse resp = w.turnFirst(user("go"), null, null);

        assertThat(resp.textContent()).isEqualTo("done");
    }

    private ClaudeCliWorker start(String body) throws IOException {
        // 턴 시한을 60초로 두어, 실패가 시한이 아니라 출력 닫힘에서 왔음을 걸린 시간으로 가른다
        ClaudeCliWorker w = new ClaudeCliWorker(stub(body).toString(), null, null, false, null, Duration.ofSeconds(60));
        w.start();
        workers.add(w);
        return w;
    }

    private static List<UnifiedMessage> user(String text) {
        return List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, text));
    }

    private Path stub(String body) throws IOException {
        String script = "#!/bin/bash\necho '" + INIT + "'\n" + body;
        Path p = tempDir.resolve("claude-stub-" + System.nanoTime() + ".sh");
        Files.writeString(p, script);
        Files.setPosixFilePermissions(p, EnumSet.of(
                PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        return p;
    }
}
