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
 * CR-192 TC-TURN-006: 일꾼은 요청이 실은 턴 시한을 실행기가 요청을 받은 때부터 세고, 없으면 설정값을 턴 시작부터 센다(BIZ-310).
 *
 * <p>CLI 대역은 질문을 받고 3초 뒤에 답한다.
 */
class ClaudeCliWorkerTurnTimeoutTest {

    private static final String INIT = "{\"type\":\"system\",\"subtype\":\"init\",\"session_id\":\"sess-tt\"}";
    private static final String RESULT_OK = "{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":false,"
            + "\"result\":\"done\",\"session_id\":\"sess-tt\",\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";

    @TempDir
    Path tempDir;

    private final List<ClaudeCliWorker> workers = new ArrayList<>();

    @AfterEach
    void teardown() {
        workers.forEach(ClaudeCliWorker::close);
    }

    @Test
    void without_request_timeout_worker_setting_cuts_the_turn() throws IOException {
        ClaudeCliWorker w = start(Duration.ofSeconds(1));

        assertThatThrownBy(() -> w.turnFirst(user("go"), null, null))
                .isInstanceOf(ClaudeCliTimeoutException.class)
                .hasMessage("turn timeout after 1s");
    }

    @Test
    void request_timeout_longer_than_worker_setting_lets_the_turn_finish() throws IOException {
        ClaudeCliWorker w = start(Duration.ofSeconds(1));

        LLMResponse resp = w.turnFirst(user("go"), null,
                new TurnTimeout(Duration.ofSeconds(5), System.currentTimeMillis()));

        assertThat(resp.textContent()).isEqualTo("done");
    }

    @Test
    void request_timeout_counts_from_receipt_not_from_turn_start() throws IOException {
        ClaudeCliWorker w = start(Duration.ofSeconds(60));
        TurnTimeout receivedEarlier = new TurnTimeout(Duration.ofSeconds(2), System.currentTimeMillis() - 1500);

        long begin = System.currentTimeMillis();
        assertThatThrownBy(() -> w.turnFirst(user("go"), null, receivedEarlier))
                .isInstanceOf(ClaudeCliTimeoutException.class)
                .hasMessage("turn timeout after 2s");
        assertThat(System.currentTimeMillis() - begin).isLessThan(1500);
    }

    @Test
    void request_received_past_its_deadline_fails_without_waiting() throws IOException {
        ClaudeCliWorker w = start(Duration.ofSeconds(60));
        TurnTimeout expired = new TurnTimeout(Duration.ofSeconds(1), System.currentTimeMillis() - 5000);

        assertThatThrownBy(() -> w.turnFirst(user("go"), null, expired))
                .isInstanceOf(ClaudeCliTimeoutException.class)
                .hasMessage("turn timeout after 1s");
    }

    private ClaudeCliWorker start(Duration workerTurnTimeout) throws IOException {
        ClaudeCliWorker w = new ClaudeCliWorker(stub().toString(), null, null, false, null, workerTurnTimeout);
        w.start();
        workers.add(w);
        return w;
    }

    private static List<UnifiedMessage> user(String text) {
        return List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, text));
    }

    /** 질문 한 줄을 받으면 3초 뒤에 결과를 내보내는 CLI 대역. */
    private Path stub() throws IOException {
        String script = "#!/bin/bash\n"
                + "echo '" + INIT + "'\n"
                + "while IFS= read -r line; do\n  if [ -z \"$line\" ]; then continue; fi\n"
                + "  sleep 3\n"
                + "  echo '" + RESULT_OK + "'\n"
                + "done\n";
        Path p = tempDir.resolve("claude-stub-" + System.nanoTime() + ".sh");
        Files.writeString(p, script);
        Files.setPosixFilePermissions(p, EnumSet.of(
                PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        return p;
    }
}
