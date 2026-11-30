package com.platform.runner.codexcli;

import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.UnifiedMessage;
import com.platform.runner.claudecli.ClaudeCliException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CR-210 TC-CODEX-010(묶음 몫)과 프로세스 상한, 쉬는 대화 정리. */
class CodexCliWorkerPoolTest {

    @TempDir Path tempDir;

    private Path binary;
    private CodexCliWorkerPool pool;
    private final CodexCliWorker.TurnSettings settings = new CodexCliWorker.TurnSettings(List.of(), null, null);

    @BeforeEach
    void setUp() throws IOException {
        binary = FakeCodex.write(tempDir);
    }

    @AfterEach
    void tearDown() {
        if (pool != null) pool.shutdown();
    }

    private CodexCliWorkerPool pool(int maxProcesses) {
        pool = new CodexCliWorkerPool(FakeCodex.config(binary, Duration.ofSeconds(30)), maxProcesses,
                Duration.ZERO, null, Duration.ofMillis(1));
        return pool;
    }

    private CompletableFuture<LLMResponse> hangingTurn(String runId, Path home) {
        CodexCliWorker worker = pool.acquire(runId, null, home.toString());
        return CompletableFuture.supplyAsync(() -> {
            try {
                return worker.turn(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q")), settings, null, null);
            } finally {
                worker.unlease();
            }
        });
    }

    @Test
    void same_run_reuses_worker_until_account_folder_or_model_changes() {
        pool(0);
        CodexCliWorker a = pool.acquire("run-1", "gpt-6.1-sol", "/acct/a");
        a.unlease();
        CodexCliWorker same = pool.acquire("run-1", "gpt-6.1-sol", "/acct/a");
        same.unlease();
        CodexCliWorker otherFolder = pool.acquire("run-1", "gpt-6.1-sol", "/acct/b");
        otherFolder.unlease();
        CodexCliWorker otherModel = pool.acquire("run-1", "gpt-6.1-mini", "/acct/b");
        otherModel.unlease();

        assertThat(same).isSameAs(a);
        assertThat(otherFolder).isNotSameAs(a);
        assertThat(a.isClosed()).isTrue();
        assertThat(otherModel).isNotSameAs(otherFolder);
        assertThat(otherFolder.isClosed()).isTrue();
        assertThat(pool.activeRunCount()).isEqualTo(1);
    }

    @Test
    void cancel_ends_process_and_forgets_run() throws Exception {
        pool(0);
        Path home = FakeCodex.home(tempDir, "acct", "hang");
        CompletableFuture<LLMResponse> turn = hangingTurn("run-1", home);
        FakeCodex.await(() -> Files.exists(home.resolve("ready-1")));

        assertThat(pool.shutdownForRun("run-1")).isTrue();

        assertThatThrownBy(turn::join).hasMessageContaining("Codex worker closed during turn");
        assertThat(pool.activeRunCount()).isZero();
        assertThat(pool.shutdownForRun("run-1")).isFalse();
    }

    @Test
    void interrupt_ends_process_and_keeps_run() throws Exception {
        pool(0);
        assertThat(pool.interruptRun("run-1")).isZero();
        Path home = FakeCodex.home(tempDir, "acct", "hang");
        CompletableFuture<LLMResponse> turn = hangingTurn("run-1", home);
        FakeCodex.await(() -> Files.exists(home.resolve("ready-1")));

        assertThat(pool.interruptRun("run-1")).isEqualTo(1);

        turn.join();
        assertThat(pool.activeRunCount()).isEqualTo(1);
        CodexCliWorker kept = pool.acquire("run-1", null, home.toString());
        kept.unlease();
        assertThat(kept.threadId()).isEqualTo("th-1");
    }

    @Test
    void cancel_by_prefix_ends_every_matching_run() throws Exception {
        pool(0);
        Path homeA = FakeCodex.home(tempDir, "a", "hang");
        Path homeB = FakeCodex.home(tempDir, "b", "hang");
        CompletableFuture<LLMResponse> a = hangingTurn("wf-1:step-a", homeA);
        CompletableFuture<LLMResponse> b = hangingTurn("wf-1:step-b", homeB);
        pool.acquire("wf-2:step-a", null, null).unlease();
        FakeCodex.await(() -> Files.exists(homeA.resolve("ready-1")) && Files.exists(homeB.resolve("ready-1")));

        assertThat(pool.shutdownForRunPrefix("wf-1:")).isEqualTo(2);

        assertThatThrownBy(a::join).hasMessageContaining("closed during turn");
        assertThatThrownBy(b::join).hasMessageContaining("closed during turn");
        assertThat(pool.activeRunCount()).isEqualTo(1);
    }

    @Test
    void process_limit_refuses_turn_when_no_slot_frees_in_time() throws Exception {
        pool(1);
        Path busy = FakeCodex.home(tempDir, "busy", "hang");
        Path idle = FakeCodex.home(tempDir, "idle", "ok");
        CompletableFuture<LLMResponse> running = hangingTurn("run-1", busy);
        FakeCodex.await(() -> Files.exists(busy.resolve("ready-1")));

        CodexCliWorker second = pool.acquire("run-2", null, idle.toString());
        try {
            assertThatThrownBy(() -> second.turn(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q")),
                    settings, null, null))
                    .isInstanceOf(ClaudeCliException.class)
                    .hasMessageContaining("codex process slot wait timeout (max=1");
        } finally {
            second.unlease();
        }
        assertThat(FakeCodex.turns(idle)).isZero();

        pool.shutdownForRun("run-1");
        assertThatThrownBy(running::join).hasMessageContaining("closed during turn");
        CodexCliWorker again = pool.acquire("run-2", null, idle.toString());
        try {
            again.turn(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q")), settings, null, null);
        } finally {
            again.unlease();
        }
        assertThat(FakeCodex.turns(idle)).isEqualTo(1);
    }

    @Test
    void idle_runs_are_reaped_but_leased_ones_stay() throws Exception {
        pool(0);
        CodexCliWorker idle = pool.acquire("run-idle", null, null);
        idle.unlease();
        CodexCliWorker leased = pool.acquire("run-leased", null, null);
        Thread.sleep(20);

        pool.reapIdle();

        assertThat(idle.isClosed()).isTrue();
        assertThat(leased.isClosed()).isFalse();
        assertThat(pool.activeRunCount()).isEqualTo(1);
        leased.unlease();
    }
}
