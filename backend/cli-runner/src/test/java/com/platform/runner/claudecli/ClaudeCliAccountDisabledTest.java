package com.platform.runner.claudecli;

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
 * CR-213 TC-CG-125: 조직이 계정의 Claude Code 사용을 막았다는 안내가 든 is_error 결과는
 * {@code cli_account_disabled:<계정 폴더>:} 머리로 올리고, 다른 글의 실패는 지금과 같다.
 */
class ClaudeCliAccountDisabledTest {

    private static final String INIT = "{\"type\":\"system\",\"subtype\":\"init\",\"session_id\":\"sess-disabled\"}";
    private static final String RESULT_ERROR = "{\"type\":\"result\",\"subtype\":\"success\",\"is_error\":true,"
            + "\"result\":\"%s\",\"session_id\":\"sess-disabled\",\"usage\":{\"input_tokens\":0,\"output_tokens\":0}}";
    private static final String DISABLED_TEXT = "Your organization has disabled Claude subscription access for Claude Code"
            + " · Use an Anthropic API key instead, or ask your admin to enable access";

    @TempDir
    Path tempDir;

    private ClaudeCliWorker worker;

    @AfterEach
    void teardown() {
        if (worker != null) worker.close();
    }

    @Test
    void tc_cg_125_disabledNoticeBecomesAccountDisabledHead() throws IOException {
        worker = start("/accounts/work02", RESULT_ERROR.formatted(DISABLED_TEXT));
        List<String> deltas = new ArrayList<>();

        assertThatThrownBy(() -> worker.turnStream(user("hi"), true, deltas::add))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageStartingWith(ClaudeCliWorker.ACCOUNT_DISABLED_PREFIX
                        + "/accounts/work02: CLI result reported is_error=true (subtype=success)")
                .hasMessageContaining("has disabled Claude subscription access");
        assertThat(deltas).isEmpty();
    }

    @Test
    void tc_cg_125_otherErrorTextStaysPlainFailure() throws IOException {
        worker = start("/accounts/work02", RESULT_ERROR.formatted("API Error: socket connection was closed"));

        assertThatThrownBy(() -> worker.turnStream(user("hi"), true, d -> {}))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageStartingWith("CLI result reported is_error=true");
    }

    /** CR-254 TC-CG-128 */
    @Test
    void tc_cg_128_rejectedApiKeyBecomesKeyRejectedHead() throws IOException {
        worker = start("/accounts/api", RESULT_ERROR.formatted("Invalid API key · Fix external API key"));

        assertThatThrownBy(() -> worker.turnStream(user("hi"), true, d -> {}))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageStartingWith(ClaudeCliWorker.ACCOUNT_KEY_REJECTED_PREFIX
                        + "/accounts/api: CLI result reported is_error=true (subtype=success)")
                .hasMessageContaining("Invalid API key");
    }

    private ClaudeCliWorker start(String configDir, String... turnLines) throws IOException {
        ClaudeCliWorker w = new ClaudeCliWorker(stub(turnLines).toString(), null, null, false, configDir, Duration.ofSeconds(10));
        w.start();
        return w;
    }

    private static List<UnifiedMessage> user(String text) {
        return List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, text));
    }

    /** 사용자 메시지가 한 줄 들어올 때마다 turnLines 를 차례로 내보내는 CLI 대역. */
    private Path stub(String... turnLines) throws IOException {
        StringBuilder sb = new StringBuilder("#!/bin/bash\n");
        sb.append("echo '").append(INIT).append("'\n");
        sb.append("while IFS= read -r line; do\n  if [ -z \"$line\" ]; then continue; fi\n");
        for (String l : turnLines) sb.append("  echo '").append(l).append("'\n");
        sb.append("done\n");
        Path p = tempDir.resolve("claude-stub-" + System.nanoTime() + ".sh");
        Files.writeString(p, sb.toString());
        Files.setPosixFilePermissions(p, EnumSet.of(
                PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        return p;
    }
}
