package com.platform.runner.codexcli;

import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.UnifiedMessage;
import com.platform.runner.claudecli.ClaudeCliException;
import com.platform.runner.claudecli.ClaudeCliTimeoutException;
import com.platform.runner.claudecli.TurnTimeout;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CR-210 TC-CODEX-004 ~ TC-CODEX-008, TC-CODEX-010(일꾼 몫). 가짜 codex 로 돈다. */
class CodexCliWorkerTest {

    @TempDir Path tempDir;

    private Path binary;
    private Path workDir;
    private CodexCliWorker.TurnSettings settings;

    @BeforeEach
    void setUp() throws IOException {
        binary = FakeCodex.write(tempDir);
        workDir = Files.createDirectories(tempDir.resolve("work"));
        CodexCliCommand.McpServer server = new CodexCliCommand.McpServer("aimbase-server",
                "http://api:8280/mcp/sse", Map.of("X-Aimbase-Server-Key", "srv-key-7f3a"), null);
        settings = new CodexCliWorker.TurnSettings(List.of(server), workDir.toString(), null);
    }

    private CodexCliWorker worker(Path home, Duration turnTimeout) {
        return new CodexCliWorker("run-1", "gpt-6.1-sol", home.toString(),
                FakeCodex.config(binary, turnTimeout), null);
    }

    private static UnifiedMessage text(UnifiedMessage.Role role, String text) {
        return UnifiedMessage.ofText(role, text);
    }

    private static String answer(LLMResponse resp) {
        return ((ContentBlock.Text) resp.content().get(0)).text();
    }

    @Test
    void first_turn_carries_history_and_next_turn_resumes_with_question_only() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "ok");
        CodexCliWorker worker = worker(home, Duration.ofSeconds(10));
        List<UnifiedMessage> messages = new ArrayList<>(List.of(
                text(UnifiedMessage.Role.SYSTEM, "검토관 지시"),
                text(UnifiedMessage.Role.USER, "첫 질문"),
                text(UnifiedMessage.Role.ASSISTANT, "첫 답"),
                text(UnifiedMessage.Role.USER, "둘째 질문")));

        List<String> deltas = new ArrayList<>();
        LLMResponse first = worker.turn(messages, settings, deltas::add, null);

        assertThat(answer(first)).isEqualTo("answer 1");
        assertThat(deltas).containsExactly("answer 1");
        assertThat(first.model()).isEqualTo("gpt-6.1-sol");
        assertThat(worker.threadId()).isEqualTo("th-1");
        assertThat(FakeCodex.args(home, 1)).doesNotContain("resume").contains("gpt-6.1-sol");
        assertThat(FakeCodex.read(home, "stdin-1"))
                .contains("검토관 지시", "<previous_conversation>", "첫 질문", "첫 답", "둘째 질문");
        assertThat(FakeCodex.read(home, "cwd-1").trim()).isEqualTo(workDir.toRealPath().toString());
        assertThat(FakeCodex.read(home, "env-1")).contains("AIMBASE_CODEX_MCP_0_0=srv-key-7f3a");

        messages.add(text(UnifiedMessage.Role.ASSISTANT, "answer 1"));
        messages.add(UnifiedMessage.turnScopedSystem("이번 턴 지시"));
        messages.add(text(UnifiedMessage.Role.USER, "셋째 질문"));
        LLMResponse second = worker.turn(messages, settings, null, null);

        assertThat(answer(second)).isEqualTo("answer 2");
        List<String> args = FakeCodex.args(home, 2);
        assertThat(args.subList(0, 2)).containsExactly("exec", "resume");
        assertThat(args.subList(args.size() - 2, args.size())).containsExactly("th-1", "-");
        assertThat(FakeCodex.read(home, "stdin-2")).contains("이번 턴 지시", "셋째 질문")
                .doesNotContain("검토관 지시", "<previous_conversation>", "첫 질문");
    }

    @Test
    void failed_turns_carry_reason() throws Exception {
        assertThatThrownBy(() -> worker(FakeCodex.home(tempDir, "a", "failed"), Duration.ofSeconds(10))
                .turn(List.of(text(UnifiedMessage.Role.USER, "q")), settings, null, null))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage("codex turn failed: model overloaded");
        assertThatThrownBy(() -> worker(FakeCodex.home(tempDir, "b", "exit1"), Duration.ofSeconds(10))
                .turn(List.of(text(UnifiedMessage.Role.USER, "q")), settings, null, null))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage("codex exited with code 1");
        assertThatThrownBy(() -> worker(FakeCodex.home(tempDir, "c", "noend"), Duration.ofSeconds(10))
                .turn(List.of(text(UnifiedMessage.Role.USER, "q")), settings, null, null))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage("codex exited without turn.completed (code=0): mcp server aimbase-server failed to start");
    }

    @Test
    void usage_limit_failure_has_account_limited_head() throws Exception {
        assertThatThrownBy(() -> worker(FakeCodex.home(tempDir, "a", "limit"), Duration.ofSeconds(10))
                .turn(List.of(text(UnifiedMessage.Role.USER, "q")), settings, null, null))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageStartingWith("cli_account_limited:resets_at=:type=usage_limit:");
    }

    @Test
    void turn_timeout_kills_process() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "hang");
        CodexCliWorker worker = worker(home, Duration.ofSeconds(1));
        long start = System.currentTimeMillis();

        assertThatThrownBy(() -> worker.turn(List.of(text(UnifiedMessage.Role.USER, "q")), settings, null, null))
                .isInstanceOf(ClaudeCliTimeoutException.class)
                .hasMessage("turn timeout after 1s");
        assertThat(System.currentTimeMillis() - start).isLessThan(8_000);
        assertThat(worker.isRunning()).isFalse();
    }

    /** CR-192: 요청 시한은 실행기가 요청을 받은 때부터 센다(BIZ-310). */
    @Test
    void requested_timeout_counts_from_receipt() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "hang");
        CodexCliWorker worker = worker(home, Duration.ofSeconds(30));
        List<UnifiedMessage> q = List.of(text(UnifiedMessage.Role.USER, "q"));

        assertThatThrownBy(() -> worker.turn(q, settings, null, null,
                new TurnTimeout(Duration.ofSeconds(1), System.currentTimeMillis())))
                .isInstanceOf(ClaudeCliTimeoutException.class)
                .hasMessage("turn timeout after 1s");
        assertThat(FakeCodex.turns(home)).isEqualTo(1);

        assertThatThrownBy(() -> worker.turn(q, settings, null, null,
                new TurnTimeout(Duration.ofSeconds(1), System.currentTimeMillis() - 5_000)))
                .isInstanceOf(ClaudeCliTimeoutException.class)
                .hasMessage("turn timeout after 1s");
        assertThat(FakeCodex.turns(home)).isEqualTo(1);
    }

    @Test
    void document_attachment_is_refused_without_starting_codex() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "ok");
        UnifiedMessage withPdf = UnifiedMessage.ofUserContent(List.of(
                new ContentBlock.Text("이 문서를 보세요"), ContentBlock.Document.ofBase64("application/pdf", "AAAA", "a.pdf")));

        assertThatThrownBy(() -> worker(home, Duration.ofSeconds(10)).turn(List.of(withPdf), settings, null, null))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage(CodexCliWorker.REJECT_ATTACHMENT);
        assertThat(FakeCodex.turns(home)).isZero();
    }

    private static UnifiedMessage withImage(String text, byte[] png) {
        return UnifiedMessage.ofUserContent(List.of(new ContentBlock.Text(text),
                ContentBlock.Image.ofBase64("image/png", Base64.getEncoder().encodeToString(png))));
    }

    private static boolean anyImageDirLeft(Path home, int turn) throws IOException {
        Path list = home.resolve("imgpath-" + turn);
        if (!Files.exists(list)) return false;
        return Files.readAllLines(list).stream().anyMatch(p -> Files.exists(Path.of(p).getParent()));
    }

    /** CR-212 TC-CODEX-015: 첫 턴은 지난 질문 그림까지, 이어 가는 턴은 이번 질문 그림만. 끝나면 임시 폴더가 없다. */
    @Test
    void images_are_passed_as_files_and_removed_after_turn() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "ok");
        CodexCliWorker worker = worker(home, Duration.ofSeconds(10));
        byte[] older = {1, 2, 3};
        byte[] current = {4, 5, 6, 7};
        List<UnifiedMessage> messages = new ArrayList<>(List.of(
                withImage("앞 질문", older), text(UnifiedMessage.Role.ASSISTANT, "앞 답"), withImage("이번 질문", current)));

        worker.turn(messages, settings, null, null);

        assertThat(Files.readAllBytes(home.resolve("img-1-1"))).isEqualTo(older);
        assertThat(Files.readAllBytes(home.resolve("img-1-2"))).isEqualTo(current);
        assertThat(FakeCodex.read(home, "stdin-1")).contains("앞 질문").contains("이번 질문");
        assertThat(anyImageDirLeft(home, 1)).isFalse();

        messages.add(text(UnifiedMessage.Role.ASSISTANT, "answer 1"));
        messages.add(withImage("셋째 질문", older));
        worker.turn(messages, settings, null, null);

        assertThat(FakeCodex.args(home, 2)).containsSubsequence("resume", "--image");
        assertThat(Files.readAllLines(home.resolve("imgpath-2"))).hasSize(1);
        assertThat(Files.readAllBytes(home.resolve("img-2-1"))).isEqualTo(older);
        assertThat(anyImageDirLeft(home, 2)).isFalse();
    }

    @Test
    void image_dir_is_removed_when_turn_fails() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "failed");

        assertThatThrownBy(() -> worker(home, Duration.ofSeconds(10))
                .turn(List.of(withImage("q", new byte[] {9})), settings, null, null))
                .isInstanceOf(ClaudeCliException.class);
        assertThat(Files.exists(home.resolve("img-1-1"))).isTrue();
        assertThat(anyImageDirLeft(home, 1)).isFalse();
    }

    @Test
    void interrupt_ends_turn_with_partial_answer_and_keeps_thread() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "hang");
        CodexCliWorker worker = worker(home, Duration.ofSeconds(30));
        CompletableFuture<LLMResponse> turn = CompletableFuture.supplyAsync(
                () -> worker.turn(List.of(text(UnifiedMessage.Role.USER, "q")), settings, null, null));
        FakeCodex.await(() -> Files.exists(home.resolve("ready-1")));

        assertThat(worker.interrupt()).isTrue();
        LLMResponse resp = turn.get(10, TimeUnit.SECONDS);

        assertThat(answer(resp)).isEqualTo("partial");
        assertThat(worker.isRunning()).isFalse();
        assertThat(worker.isClosed()).isFalse();
        assertThat(worker.threadId()).isEqualTo("th-1");
        assertThat(worker.interrupt()).isFalse();
    }

    @Test
    void close_during_turn_fails_turn_and_forgets_thread() throws Exception {
        Path home = FakeCodex.home(tempDir, "acct", "hang");
        CodexCliWorker worker = worker(home, Duration.ofSeconds(30));
        CompletableFuture<LLMResponse> turn = CompletableFuture.supplyAsync(
                () -> worker.turn(List.of(text(UnifiedMessage.Role.USER, "q")), settings, null, null));
        FakeCodex.await(() -> Files.exists(home.resolve("ready-1")));

        worker.close();

        assertThatThrownBy(() -> turn.join())
                .isInstanceOf(CompletionException.class)
                .hasMessageContaining("Codex worker closed during turn");
        assertThat(worker.isRunning()).isFalse();
        assertThat(worker.threadId()).isNull();
    }
}
