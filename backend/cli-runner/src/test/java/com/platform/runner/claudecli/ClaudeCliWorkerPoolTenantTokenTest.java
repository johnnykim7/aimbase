package com.platform.runner.claudecli;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-217 TC-RUN-217-003: 같은 실행 번호에 새 도구 토큰이 오면 옛 토큰 기한을 보고 일꾼을 다시 띄운다. */
@DisplayName("공용 실행기 일꾼의 도구 토큰 (CR-217)")
class ClaudeCliWorkerPoolTenantTokenTest {

    @TempDir Path tempDir;
    private Path binary;

    @BeforeEach
    void setup() throws IOException {
        binary = tempDir.resolve("claude-stub.sh");
        Files.writeString(binary, """
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-main"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"s","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """);
        try {
            Files.setPosixFilePermissions(binary, EnumSet.of(PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException ignored) {}
    }

    private ClaudeCliWorkerPool pool() {
        return new ClaudeCliWorkerPool(
                (model, sid, fork, cfg) -> new ClaudeCliWorker(binary.toString(), model, sid, fork, cfg, Duration.ofSeconds(5)),
                5, Duration.ofSeconds(2), null, Duration.ZERO, Duration.ofMinutes(15));
    }

    private static ClaudeCliWorker main(ClaudeCliWorkerPool pool, String runId, String token) {
        ClaudeCliWorker w = pool.getOrCreateMain(runId, null, null, null, null, null, null, false, null, null, null, token);
        w.unlease();
        return w;
    }

    @Test
    @DisplayName("기한이 넉넉하면 새 토큰이 와도 같은 일꾼이다")
    void keeps_worker_when_token_far_from_expiry() {
        ClaudeCliWorkerPool pool = pool();
        Instant now = Instant.now();
        String first = McpTenantTokenTest.token(now.plusSeconds(86400));
        ClaudeCliWorker a = main(pool, "acme_co:s1", first);
        ClaudeCliWorker b = main(pool, "acme_co:s1", McpTenantTokenTest.token(now.plusSeconds(86400 + 60)));

        assertThat(b).isSameAs(a);
        assertThat(b.getMcpTenantToken()).isEqualTo(first);
        pool.shutdownForRun("acme_co:s1");
    }

    @Test
    @DisplayName("옛 토큰 기한이 한 시간 안이면 닫고 새 토큰으로 다시 띄운다")
    void respawns_when_token_near_expiry() {
        ClaudeCliWorkerPool pool = pool();
        Instant now = Instant.now();
        ClaudeCliWorker a = main(pool, "acme_co:s1", McpTenantTokenTest.token(now.plusSeconds(1200)));
        String fresh = McpTenantTokenTest.token(now.plusSeconds(86400));
        ClaudeCliWorker b = main(pool, "acme_co:s1", fresh);

        assertThat(b).isNotSameAs(a);
        assertThat(b.getMcpTenantToken()).isEqualTo(fresh);
        assertThat(b.claimFirstTurn()).isTrue();
        pool.shutdownForRun("acme_co:s1");
    }

    @Test
    @DisplayName("TC-RUN-217-003 두 회사가 같은 대화 번호를 써도 실행 번호가 달라 일꾼이 섞이지 않는다")
    void companies_do_not_share_workers() {
        ClaudeCliWorkerPool pool = pool();
        String t = McpTenantTokenTest.token(Instant.now().plusSeconds(86400));
        ClaudeCliWorker a = main(pool, "acme_co:s1", t);
        ClaudeCliWorker b = main(pool, "beta_co:s1", t);

        assertThat(b).isNotSameAs(a);
        pool.shutdownForRunPrefix("acme_co:");
        assertThat(pool.activeRunCount()).isEqualTo(1);
        pool.shutdownForRun("beta_co:s1");
    }
}
