package com.platform.runner.claudecli;

import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMResponse;
import com.platform.llm.model.UnifiedMessage;
import com.platform.skill.SkillSetHeader;
import com.platform.tool.SkillRef;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * CR-050 Phase 1 단위 테스트.
 *
 * 실제 claude 바이너리 대신 bash 스텁 스크립트를 사용해 stream-json 프로토콜을 에뮬레이트한다.
 * 스텁은 stdin NDJSON을 받아 stdout으로 system/assistant/result 이벤트를 NDJSON으로 내보낸다.
 */
class ClaudeCliWorkerTest {

    @TempDir
    Path tempDir;

    private Path binary;
    private ClaudeCliWorker worker;

    @BeforeEach
    void setup() throws IOException {
        // 기본 스텁: 사용자 메시지가 1줄 들어올 때마다 init(첫 호출만) + assistant + result 방출
        binary = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-stub-001"}'
                FIRST=1
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  if [ "$FIRST" = "1" ]; then
                    FIRST=0
                  fi
                  echo '{"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"hello"}]}}'
                  echo '{"type":"result","subtype":"success","result":"hello","session_id":"sess-stub-001","total_cost_usd":0.0007,"usage":{"input_tokens":12,"output_tokens":3,"cache_creation_input_tokens":0,"cache_read_input_tokens":0}}'
                done
                """);
    }

    @AfterEach
    void teardown() {
        if (worker != null) worker.close();
    }

    @Test
    void turnFirst_returns_assistant_text_and_usage() throws IOException {
        worker = new ClaudeCliWorker(
                binary.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        LLMResponse resp = worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hello?")));

        assertThat(resp.textContent()).isEqualTo("hello");
        assertThat(resp.usage().inputTokens()).isEqualTo(12);
        assertThat(resp.usage().outputTokens()).isEqualTo(3);
        assertThat(resp.costUsd()).isEqualTo(0.0007);
        assertThat(resp.finishReason()).isEqualTo(LLMResponse.FinishReason.END);
        assertThat(worker.getSessionId()).isEqualTo("sess-stub-001");
    }

    @Test
    void subsequent_turn_requires_turnFirst() throws IOException {
        worker = new ClaudeCliWorker(
                binary.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        assertThatThrownBy(() -> worker.turn(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("turnFirst");
    }

    @Test
    void multi_turn_sends_only_last_user_message() throws IOException {
        worker = new ClaudeCliWorker(
                binary.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "turn-1")));
        LLMResponse second = worker.turn(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "turn-2"));

        assertThat(second.textContent()).isEqualTo("hello");
    }

    /**
     * 스트리밍 경로에서 2턴째 이후 <b>이전 턴 사용자 질문이 재전송되지 않는지</b> 검증.
     *
     * <p>회귀 대상: 워커가 {@code first} 플래그를 상태 검증에만 쓰고 받은 messages 를 전부 stdin 에
     * 쓰던 시절, 위젯(스트리밍) 대화에서 과거 질문이 매 턴 누적 전송됐다. CLI 는 이미 답한 질문을
     * 다시 받아 앞선 지시부터 재수행하고 정작 이번 질문은 묻혔다(운영 세션 sess-1785039270248-pyhw08hb:
     * "/tmp 가 어디냐" 에 엑셀·PPT 재생성으로 응답).
     */
    @Test
    void stream_turn_does_not_resend_previous_user_messages() throws IOException {
        Path stdinDump = tempDir.resolve("stdin-" + System.nanoTime() + ".txt");
        Path dumpStub = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-dump"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo "$line" >> '%s'
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-dump","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(stdinDump.toString()));

        worker = new ClaudeCliWorker(dumpStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        // 1턴째 — 전체 주입 (CLI 맥락 초기화)
        worker.turnStream(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "turn-1")), true, d -> {});

        // 2턴째 — 호출자가 누적 이력 전체를 넘겨도 이번 턴 질문만 나가야 한다
        worker.turnStream(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "turn-1"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "turn-2")), false, d -> {});

        List<String> lines = Files.readAllLines(stdinDump);
        assertThat(lines).hasSize(2);
        assertThat(lines.get(0)).contains("turn-1");
        // 핵심: 2턴째 라인에 이전 턴 질문이 섞이면 안 된다
        assertThat(lines.get(1)).contains("turn-2");
        assertThat(lines.get(1)).doesNotContain("turn-1");
    }

    /**
     * 도구 루프 중 재주입되는 TOOL_RESULT 는 이번 턴 입력이므로 절단되면 안 된다.
     *
     * <p>stdin 덤프 대신 절단 함수를 직접 검증한다 — 스텁이 첫 줄을 읽자마자 {@code result} 를 내보내
     * turn 이 반환되므로, 두 번째 줄의 기록 시점은 스텁 프로세스와 경쟁 상태가 된다(무엇을 <b>보냈는지</b>가
     * 검증 대상이지 스텁이 언제 받아쓰는지가 아니다).
     */
    @Test
    void trim_keeps_current_turn_user_and_tool_results_only() {
        List<UnifiedMessage> input = List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "old-question"),
                UnifiedMessage.ofText(UnifiedMessage.Role.ASSISTANT, "old-answer"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "current-question"),
                UnifiedMessage.ofToolResults(List.of(
                        new ContentBlock.ToolResult("tu-1", "tool-output-kept"))));

        List<UnifiedMessage> trimmed = ClaudeCliWorker.trimToCurrentTurn(input);

        assertThat(trimmed).hasSize(2);
        assertThat(trimmed.get(0).role()).isEqualTo(UnifiedMessage.Role.USER);
        assertThat(flatten(trimmed.get(0))).isEqualTo("current-question");
        assertThat(trimmed.get(1).role()).isEqualTo(UnifiedMessage.Role.TOOL_RESULT);
    }

    /**
     * TC-CHT-048 (CR-178 BIZ-172): 이어 쓰는 질문에도 이번 질문 몫 시스템 메시지(검색 자료, 화면 맥락, 프로젝트 지시문)는
     * 순서대로 남기고, 표시 없는 지난 시스템 메시지는 버린다.
     */
    @Test
    void trim_keeps_turn_scoped_system_messages_in_order() {
        List<UnifiedMessage> input = List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, "old-screen"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "old-question"),
                UnifiedMessage.ofText(UnifiedMessage.Role.ASSISTANT, "old-answer"),
                UnifiedMessage.turnScopedSystem("rag"),
                UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, "screen").asTurnScoped(),
                UnifiedMessage.turnScopedSystem("project"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "current-question"));

        List<UnifiedMessage> trimmed = ClaudeCliWorker.trimToCurrentTurn(input);

        assertThat(trimmed).extracting(ClaudeCliWorkerTest::flatten)
                .containsExactly("rag", "screen", "project", "current-question");
        assertThat(trimmed.subList(0, 3)).allMatch(UnifiedMessage::turnScoped);
    }

    /** USER 없이 TOOL_RESULT 만 재주입되는 도구 루프 중간 턴은 전량 보존한다. */
    @Test
    void trim_preserves_all_when_no_user_message() {
        List<UnifiedMessage> input = List.of(
                UnifiedMessage.ofToolResults(List.of(
                        new ContentBlock.ToolResult("tu-1", "only-tool-result"))));

        assertThat(ClaudeCliWorker.trimToCurrentTurn(input)).isEqualTo(input);
    }

    private static String flatten(UnifiedMessage msg) {
        return msg.content().stream()
                .filter(b -> b instanceof ContentBlock.Text)
                .map(b -> ((ContentBlock.Text) b).text())
                .reduce("", String::concat);
    }

    @Test
    void turn_timeout_throws_timeout_exception() throws IOException {
        // 응답을 보내지 않는 스텁
        Path hang = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-hang"}'
                sleep 10
                """);
        worker = new ClaudeCliWorker(
                hang.toString(), null, null, false, null, Duration.ofSeconds(1));
        worker.start();

        assertThatThrownBy(() -> worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi"))))
                .isInstanceOf(ClaudeCliTimeoutException.class);
    }

    @Test
    void crash_during_turn_throws_exception() throws IOException {
        Path crash = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-crash"}'
                exit 7
                """);
        worker = new ClaudeCliWorker(
                crash.toString(), null, null, false, null, Duration.ofSeconds(5));
        worker.start();

        assertThatThrownBy(() -> worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi"))))
                .isInstanceOf(ClaudeCliException.class);
    }

    @Test
    void close_terminates_process() throws IOException {
        worker = new ClaudeCliWorker(
                binary.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();
        assertThat(worker.isAlive()).isTrue();

        worker.close();
        // close 후 isAlive는 false 여야 한다 (destroyForcibly 포함).
        // 프로세스 정리는 비동기이므로 최대 2초 대기.
        long deadline = System.currentTimeMillis() + 2000;
        while (worker.isAlive() && System.currentTimeMillis() < deadline) {
            try { Thread.sleep(50); } catch (InterruptedException ignored) {}
        }
        assertThat(worker.isAlive()).isFalse();
    }

    @Test
    void cr104_setAllowedTools_injects_mcp_server_prefixed_allowedTools_flag() throws IOException {
        // stub 가 받은 전체 명령 인자($@)를 파일에 덤프 → buildCommand 의 prefix 변환 검증
        Path argsDump = tempDir.resolve("args-" + System.nanoTime() + ".txt");
        Path argStub = writeStub("""
                #!/bin/bash
                echo "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-args"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-args","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));

        worker = new ClaudeCliWorker(argStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.setAllowedTools(List.of("file_write", "builtin_grep"));
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        String args = Files.readString(argsDump);
        // CR-104: 원본 도구명 → mcp__aimbase-server__<tool> 변환 + --allowedTools 플래그
        assertThat(args).contains("--allowedTools mcp__aimbase-server__file_write");
        assertThat(args).contains("--allowedTools mcp__aimbase-server__builtin_grep");
    }

    @Test
    void cr104_no_allowedTools_means_no_allowedTools_flag() throws IOException {
        Path argsDump = tempDir.resolve("args2-" + System.nanoTime() + ".txt");
        Path argStub = writeStub("""
                #!/bin/bash
                echo "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-args2"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-args2","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));

        worker = new ClaudeCliWorker(argStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        // setAllowedTools 미호출 — 노출 제한 없음
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        String args = Files.readString(argsDump);
        assertThat(args).doesNotContain("--allowedTools");
    }

    @Test
    void cr117subagent_disallowSubagent_injects_disallowedTools_Agent_flag() throws IOException {
        Path argsDump = tempDir.resolve("args-sa-" + System.nanoTime() + ".txt");
        Path argStub = writeStub("""
                #!/bin/bash
                echo "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-sa"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-sa","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));

        worker = new ClaudeCliWorker(argStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.setDisallowSubagent(true); // CR-117: subagent OFF
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        String args = Files.readString(argsDump);
        assertThat(args).contains("--disallowedTools Agent");
    }

    @Test
    void cr117subagent_default_does_not_inject_disallowedTools() throws IOException {
        Path argsDump = tempDir.resolve("args-sa2-" + System.nanoTime() + ".txt");
        Path argStub = writeStub("""
                #!/bin/bash
                echo "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-sa2"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-sa2","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));

        worker = new ClaudeCliWorker(argStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        // setDisallowSubagent 미호출 — 기본 ON(현행: subagent 허용)
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        String args = Files.readString(argsDump);
        // CR-126 이후 AIMBASE 봉인이 --disallowedTools 로 built-in 을 차단하므로 플래그 자체는 존재한다.
        // 이 테스트의 관심사는 "Agent(서브에이전트) 가 차단되지 않는가" 이므로 그것만 검증한다.
        assertThat(args).doesNotContain("--disallowedTools Agent");
    }

    @Test
    void cr112_result_is_error_true_with_success_subtype_throws() throws IOException {
        // 사용자가 지목한 진범: CLI 가 socket closed / API 에러를 subtype=success 라도
        // is_error:true 인 result 이벤트로 둔갑시켜 발행 → COMPLETED 오판 방지를 위해 예외 승격.
        Path errStub = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-err1"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","is_error":true,"result":"API Error: socket connection was closed","session_id":"sess-err1","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """);
        worker = new ClaudeCliWorker(errStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        assertThatThrownBy(() -> worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi"))))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageContaining("is_error=true")
                .hasMessageContaining("socket connection was closed");
    }

    @Test
    void cr112_result_is_error_true_with_error_subtype_throws() throws IOException {
        // error_during_execution 등 error_* subtype 도 is_error:true → 동일하게 예외 승격.
        Path errStub = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-err2"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"error_during_execution","is_error":true,"session_id":"sess-err2","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """);
        worker = new ClaudeCliWorker(errStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        assertThatThrownBy(() -> worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi"))))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageContaining("error_during_execution");
    }

    @Test
    void cr112_result_is_error_false_returns_normally() throws IOException {
        // 정상 success(is_error:false) 는 오탐 없이 그대로 반환 — 회귀 방지.
        Path okStub = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-ok"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"done"}]}}'
                  echo '{"type":"result","subtype":"success","is_error":false,"result":"done","session_id":"sess-ok","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """);
        worker = new ClaudeCliWorker(okStub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        LLMResponse resp = worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "hi")));
        assertThat(resp.textContent()).isEqualTo("done");
        assertThat(resp.finishReason()).isEqualTo(LLMResponse.FinishReason.END);
    }

    @Test
    void cr117_workingDirectory_injects_workspace_header_into_aimbase_server_mcp_config() throws IOException {
        Path argsDump = tempDir.resolve("args-ws-" + System.nanoTime() + ".txt");
        Path argStub = writeStub("""
                #!/bin/bash
                echo "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-ws"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-ws","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));

        // aimbase-server 항목이 있는 MCP config (CR-072 서버 노출 형태)
        String mcpConfig = """
                {"mcpServers":{"aimbase-server":{"type":"sse","url":"http://h/mcp/sse",\
                "headers":{"X-API-Key":"k"}}}}""";
        worker = new ClaudeCliWorker(argStub.toString(), null, null, false, null,
                Duration.ofSeconds(10), mcpConfig);
        // run 격리 작업장 (실존 디렉토리)
        Path runWs = Files.createDirectory(tempDir.resolve("runs-" + System.nanoTime()));
        worker.setWorkingDirectory(runWs.toString());
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        String args = Files.readString(argsDump);
        // --mcp-config JSON 에 workspace 헤더가 run 작업장 경로로 주입되어야 한다.
        assertThat(args).contains("X-Aimbase-Workspace-Path");
        assertThat(args).contains(runWs.toString());
        // 기존 헤더(X-API-Key)는 보존
        assertThat(args).contains("X-API-Key");
    }

    @Test
    void cr117_no_workingDirectory_leaves_mcp_config_untouched() throws IOException {
        Path argsDump = tempDir.resolve("args-nows-" + System.nanoTime() + ".txt");
        Path argStub = writeStub("""
                #!/bin/bash
                echo "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-nows"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-nows","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));

        String mcpConfig = """
                {"mcpServers":{"aimbase-server":{"type":"sse","url":"http://h/mcp/sse"}}}""";
        worker = new ClaudeCliWorker(argStub.toString(), null, null, false, null,
                Duration.ofSeconds(10), mcpConfig);
        // setWorkingDirectory 미호출 → 헤더 주입 없이 기존 동작 보존
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        String args = Files.readString(argsDump);
        assertThat(args).doesNotContain("X-Aimbase-Workspace-Path");
    }

    @Test
    void cr117_workingDirectory_without_aimbase_server_leaves_config_untouched() throws IOException {
        Path argsDump = tempDir.resolve("args-local-" + System.nanoTime() + ".txt");
        Path argStub = writeStub("""
                #!/bin/bash
                echo "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-local"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-local","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));

        // 서버 MCP 미노출 (stdio-only 'aimbase' 키만) → 헤더 주입 대상 없음
        String mcpConfig = """
                {"mcpServers":{"aimbase":{"command":"java","args":["-jar","x.jar","--mcp-stdio"]}}}""";
        worker = new ClaudeCliWorker(argStub.toString(), null, null, false, null,
                Duration.ofSeconds(10), mcpConfig);
        Path runWs = Files.createDirectory(tempDir.resolve("runs-local-" + System.nanoTime()));
        worker.setWorkingDirectory(runWs.toString());
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        String args = Files.readString(argsDump);
        // aimbase-server 항목이 없으므로 헤더 미주입 (기존 동작 보존)
        assertThat(args).doesNotContain("X-Aimbase-Workspace-Path");
    }

    // CR-147: 단계가 고정한 스킬 판을 서버로 돌려주는 머리글과 NATIVE 의 스킬 전용 통로(BIZ-123). TC-SKB-024.

    private static final List<SkillRef> PINS = List.of(new SkillRef("ax-proposal", "tenant", 1));
    private static final String SERVER_MCP = """
            {"mcpServers":{"aimbase-server":{"type":"http","url":"http://h:8181/mcp",\
            "headers":{"X-API-Key":"k"}}}}""";

    private Path argDumpStub(Path argsDump) throws IOException {
        return writeStub("""
                #!/bin/bash
                printf '%%s\\n' "$@" > '%s'
                echo '{"type":"system","subtype":"init","session_id":"sess-sk"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-sk","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(argsDump.toString()));
    }

    private List<String> runAndDumpArgs(ClaudeCliCommandBuilder.ToolMode mode, List<SkillRef> skills,
                                        List<String> allowedTools, String mcpConfig) throws IOException {
        Path argsDump = tempDir.resolve("args-sk-" + System.nanoTime() + ".txt");
        worker = new ClaudeCliWorker(argDumpStub(argsDump).toString(), null, null, false, null,
                Duration.ofSeconds(10), mcpConfig);
        worker.setToolMode(mode);
        if (allowedTools != null) worker.setAllowedTools(allowedTools);
        worker.setSkillSet(skills);
        worker.start();
        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));
        return Files.readAllLines(argsDump);
    }

    private static String argAfter(List<String> args, String flag) {
        return args.get(args.indexOf(flag) + 1);
    }

    @Test
    void cr147_aimbase_mode_sends_pins_in_the_server_header() throws IOException {
        List<String> args = runAndDumpArgs(ClaudeCliCommandBuilder.ToolMode.AIMBASE, PINS, null, SERVER_MCP);

        String mcp = argAfter(args, "--mcp-config");
        assertThat(mcp).contains("\"aimbase-server\"", "\"X-API-Key\"",
                "\"" + SkillSetHeader.NAME + "\":\"" + SkillSetHeader.encode(PINS) + "\"");
        assertThat(mcp).doesNotContain("aimbase-skills");
    }

    @Test
    void cr147_native_mode_with_pins_gets_only_the_skill_route() throws IOException {
        List<String> args = runAndDumpArgs(ClaudeCliCommandBuilder.ToolMode.NATIVE, PINS,
                List.of("skill_open", "skill_read", "get_opportunity"), SERVER_MCP);

        String mcp = argAfter(args, "--mcp-config");
        assertThat(mcp).contains("\"aimbase-skills\"", "http://h:8181/mcp-skills", "\"X-API-Key\"",
                SkillSetHeader.NAME);
        assertThat(mcp).doesNotContain("aimbase-server", "http://h:8181/mcp\"");
        assertThat(args).contains("mcp__aimbase-skills__skill_open", "mcp__aimbase-skills__skill_read");
        assertThat(args).doesNotContain("mcp__aimbase-skills__get_opportunity");
    }

    @Test
    void cr147_native_mode_without_pins_keeps_the_empty_config() throws IOException {
        List<String> args = runAndDumpArgs(ClaudeCliCommandBuilder.ToolMode.NATIVE, null, null, SERVER_MCP);

        assertThat(argAfter(args, "--mcp-config")).isEqualTo("{\"mcpServers\":{}}");
    }

    @Test
    void cr147_pins_without_a_server_entry_fail_at_start() throws IOException {
        for (ClaudeCliCommandBuilder.ToolMode mode : ClaudeCliCommandBuilder.ToolMode.values()) {
            ClaudeCliWorker w = new ClaudeCliWorker(binary.toString(), null, null, false, null,
                    Duration.ofSeconds(10), "{\"mcpServers\":{\"aimbase\":{\"command\":\"java\"}}}");
            w.setToolMode(mode);
            w.setSkillSet(PINS);
            assertThatThrownBy(w::start).as(mode.name())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("BIZ-123");
            assertThat(w.isAlive()).isFalse();
        }
    }

    @Test
    void cr147_skill_set_cannot_change_after_start() throws IOException {
        worker = new ClaudeCliWorker(binary.toString(), null, null, false, null, Duration.ofSeconds(10), SERVER_MCP);
        worker.start();
        assertThatThrownBy(() -> worker.setSkillSet(PINS)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cr147_skills_url_sits_next_to_the_server_route() {
        assertThat(ClaudeCliWorker.skillsUrl("http://h:8181/mcp")).isEqualTo("http://h:8181/mcp-skills");
        assertThat(ClaudeCliWorker.skillsUrl("http://h:8181/mcp/")).isEqualTo("http://h:8181/mcp-skills");
        assertThat(ClaudeCliWorker.skillsUrl("https://a.example.com/base/mcp")).isEqualTo("https://a.example.com/base/mcp-skills");
        assertThat(ClaudeCliWorker.skillsUrl("http://h/mcp/sse")).isEqualTo("http://h/mcp-skills");
    }

    // CR-152: CLI 는 기본값으로 MCP 연결을 기다리지 않고 첫 턴을 시작한다. 스텁은 실제 CLI 처럼
    // 입력을 받은 뒤 턴마다 init 을 내고, 기동 때 받은 환경변수를 파일에 남긴다.

    private Path initStub(String mcpServers, Path envDump) throws IOException {
        return writeStub("""
                #!/bin/bash
                echo "${MCP_CONNECTION_NONBLOCKING:-unset} ${MCP_CONNECT_TIMEOUT_MS:-unset} ${MCP_TOOL_TIMEOUT:-unset}" > '%s'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"system","subtype":"init","session_id":"sess-mcp","mcp_servers":%s}'
                  echo '{"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"done"}]}}'
                  echo '{"type":"result","subtype":"success","result":"done","session_id":"sess-mcp","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(envDump.toString(), mcpServers));
    }

    private ClaudeCliWorker startWithInit(String mcpServers, String mcpConfig, Path envDump) throws IOException {
        worker = new ClaudeCliWorker(initStub(mcpServers, envDump).toString(), null, null, false, null,
                Duration.ofSeconds(10), mcpConfig);
        worker.setMcpConnectTimeout(Duration.ofSeconds(15));
        worker.setMcpToolTimeout(Duration.ofSeconds(300));
        worker.start();
        return worker;
    }

    @Test
    @DisplayName("IT-01-003 1 연결중이면_턴이_실패한다")
    void cr152_turn_fails_when_the_server_is_still_pending() throws IOException {
        Path env = tempDir.resolve("env-" + System.nanoTime() + ".txt");
        startWithInit("[{\"name\":\"aimbase-server\",\"status\":\"pending\"}]", SERVER_MCP, env);

        assertThatThrownBy(() -> worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go"))))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageContaining("aimbase-server=pending");
    }

    @Test
    @DisplayName("IT-01-003 2 목록에_없으면_턴이_실패한다")
    void cr152_turn_fails_when_the_server_is_not_listed() throws IOException {
        Path env = tempDir.resolve("env-" + System.nanoTime() + ".txt");
        startWithInit("[]", SERVER_MCP, env);

        assertThatThrownBy(() -> worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go"))))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageContaining("aimbase-server=missing");
    }

    @Test
    @DisplayName("IT-01-002 1,2 연결되면_대기설정을_넘기고_답을_낸다")
    void cr152_turn_runs_when_the_server_is_connected() throws IOException {
        Path env = tempDir.resolve("env-" + System.nanoTime() + ".txt");
        startWithInit("[{\"name\":\"aimbase-server\",\"status\":\"connected\"}]", SERVER_MCP, env);

        LLMResponse resp = worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        assertThat(resp.textContent()).isEqualTo("done");
        // CR-185: 도구 호출 상한도 같이 넘겨 승인 대기 중에 CLI 가 호출을 먼저 끊지 않게 한다.
        assertThat(Files.readString(env).trim()).isEqualTo("false 15000 300000");
    }

    @Test
    @DisplayName("IT-01-002 3 넘기는_서버가_없으면_CLI_값을_바꾸지_않는다")
    void cr152_without_mcp_servers_the_cli_keeps_its_defaults() throws IOException {
        Path env = tempDir.resolve("env-" + System.nanoTime() + ".txt");
        startWithInit("[]", null, env);

        LLMResponse resp = worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        assertThat(resp.textContent()).isEqualTo("done");
        // 워커는 손대지 않으므로 시험을 돌리는 프로세스의 값이 그대로 넘어간다.
        assertThat(Files.readString(env).trim()).isEqualTo(
                inherited(ClaudeCliWorker.ENV_MCP_NONBLOCKING) + " " + inherited(ClaudeCliWorker.ENV_MCP_CONNECT_TIMEOUT_MS)
                        + " " + inherited(ClaudeCliWorker.ENV_MCP_TOOL_TIMEOUT_MS));
    }

    private static String inherited(String name) {
        String v = System.getenv(name);
        return v == null || v.isEmpty() ? "unset" : v;
    }

    @Test
    @DisplayName("IT-01-003 3 NATIVE_스킬지정은_스킬통로만_본다")
    void cr152_native_mode_with_pins_waits_for_the_skill_route_only() throws IOException {
        Path env = tempDir.resolve("env-" + System.nanoTime() + ".txt");
        worker = new ClaudeCliWorker(initStub("[{\"name\":\"aimbase-skills\",\"status\":\"pending\"}]", env).toString(),
                null, null, false, null, Duration.ofSeconds(10), SERVER_MCP);
        worker.setToolMode(ClaudeCliCommandBuilder.ToolMode.NATIVE);
        worker.setSkillSet(PINS);
        worker.start();

        assertThatThrownBy(() -> worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go"))))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageContaining("aimbase-skills=pending")
                .hasMessageNotContaining("aimbase-server");
    }

    @Test
    @DisplayName("IT-01-010 7 시작_기록은_MCP_설정의_머리글과_환경변수_값을_가린다")
    void cr154_start_log_redacts_mcp_header_and_env_values() {
        String mcp = """
                {"mcpServers":{"aimbase-server":{"type":"http","url":"http://h:8181/mcp",
                "headers":{"Authorization":"ApiKey plat-secret-1","X-Aimbase-Agent-Id":"a1"}},
                "tool":{"command":"npx","env":{"TOKEN":"secret-2"}}}}""";

        List<String> logged = ClaudeCliWorker.redactForLog(List.of("claude", "--mcp-config", mcp, "--model", "m"));

        assertThat(logged.get(2)).doesNotContain("plat-secret-1", "secret-2", "a1")
                .contains("http://h:8181/mcp", "[REDACTED]");
        assertThat(logged).containsSubsequence("claude", "--mcp-config").endsWith("--model", "m");
        assertThat(ClaudeCliWorker.redactForLog(List.of("--mcp-config", "not json")))
                .containsExactly("--mcp-config", "[REDACTED]");
    }

    @Test
    @DisplayName("CR-222 시작_기록은_지시문_글을_남기지_않고_글자_수만_남긴다")
    void cr222_start_log_keeps_only_prompt_length() {
        String prompt = "conn = pymysql.connect(user='ro', password='db-secret-3')";
        String append = "rule with token-4";

        List<String> logged = ClaudeCliWorker.redactForLog(List.of(
                "claude", "--system-prompt", prompt, "--append-system-prompt", append, "--model", "m"));

        assertThat(String.join(" ", logged)).doesNotContain("db-secret-3", "token-4", "pymysql");
        assertThat(logged).containsExactly("claude", "--system-prompt", "(" + prompt.length() + " chars)",
                "--append-system-prompt", "(" + append.length() + " chars)", "--model", "m");
    }

    @Test
    @DisplayName("IT-01-013 1 출력_읽기_둘은_가상_스레드가_아닌_데몬_스레드다")
    void cr163_output_readers_do_not_take_virtual_thread_carriers() throws IOException {
        worker = new ClaudeCliWorker(
                binary.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        // getAllStackTraces 에는 가상 스레드가 나오지 않으므로, 두 읽기가 여기 보이면 플랫폼 스레드다.
        List<Thread> readers = Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.getName().equals("cli-worker-stdout-" + worker.pid())
                        || t.getName().equals("cli-worker-stderr-" + worker.pid()))
                .toList();

        assertThat(readers).hasSize(2).allMatch(t -> !t.isVirtual() && t.isDaemon());
    }

    /** CR-175 TC-CHT-015: 생각 신호는 값이 바뀔 때만 질문 줄보다 먼저 나가고, 같은 프로세스가 이어 답한다. */
    @Test
    @DisplayName("IT-09-011 6 생각을_켜고_끌_때_작업자를_다시_띄우지_않고_한도_신호만_보낸다")
    void thinking_control_is_written_before_question_only_when_changed() throws IOException {
        Path stdinDump = tempDir.resolve("stdin-think-" + System.nanoTime() + ".txt");
        worker = new ClaudeCliWorker(thinkingStub(stdinDump, "success").toString(), null, null, false, null,
                Duration.ofSeconds(10));
        worker.start();
        long pid = worker.pid();

        worker.turnStream(question("q1"), true, d -> {}, null, t -> {}, false);
        worker.turnStream(question("q2"), false, d -> {}, null, t -> {}, false);
        worker.turnStream(question("q3"), false, d -> {}, null, t -> {}, true);
        worker.turnStream(question("q4"), false, d -> {}, null, t -> {}, null);

        List<String> lines = Files.readAllLines(stdinDump);
        assertThat(lines).hasSize(6);
        assertThat(lines.get(0)).contains("set_max_thinking_tokens").contains("\"max_thinking_tokens\":0");
        assertThat(lines.get(1)).contains("q1");
        assertThat(lines.get(2)).contains("q2");
        assertThat(lines.get(3)).contains("set_max_thinking_tokens").contains("\"max_thinking_tokens\":null");
        assertThat(lines.get(4)).contains("q3");
        assertThat(lines.get(5)).contains("q4");
        assertThat(worker.isAlive()).isTrue();
        assertThat(worker.pid()).isEqualTo(pid);
    }

    /** CR-175 TC-CHT-015: CLI 가 생각 신호를 거절하면 그 턴은 실패다. */
    @Test
    void rejected_thinking_control_fails_the_turn() throws IOException {
        Path stdinDump = tempDir.resolve("stdin-think-" + System.nanoTime() + ".txt");
        worker = new ClaudeCliWorker(thinkingStub(stdinDump, "error").toString(), null, null, false, null,
                Duration.ofSeconds(10));
        worker.start();

        assertThatThrownBy(() -> worker.turnStream(question("q1"), true, d -> {}, null, t -> {}, false))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessageContaining("thinking control rejected");
    }

    /** CR-175 TC-CHT-016: 생각 블록은 생각 소비자로만 가고 답 글에 섞이지 않는다. */
    @Test
    void thinking_block_goes_to_thinking_consumer_only() throws IOException {
        Path stdinDump = tempDir.resolve("stdin-think-" + System.nanoTime() + ".txt");
        worker = new ClaudeCliWorker(thinkingStub(stdinDump, "success").toString(), null, null, false, null,
                Duration.ofSeconds(10));
        worker.start();
        List<String> deltas = new java.util.ArrayList<>();
        List<String> thoughts = new java.util.ArrayList<>();

        LLMResponse resp = worker.turnStream(question("q1"), true, deltas::add, null, thoughts::add, null);

        assertThat(thoughts).containsExactly("think-text");
        assertThat(deltas).containsExactly("answer-text");
        assertThat(resp.textContent()).isEqualTo("answer-text");
    }

    /**
     * CR-175: 조각으로 받은 생각과 답은 받는 대로 넘기고, 블록이 끝난 뒤 통째로 다시 오는 같은 글은 넘기지 않는다.
     * 하위 에이전트 조각은 받지 않고, 조각 없이 온 메시지는 지금처럼 통째로 넘긴다.
     */
    @Test
    void partial_chunks_are_forwarded_as_they_arrive_without_repeating_the_full_block() throws IOException {
        Path stub = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-partial"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"stream_event","event":{"type":"message_start","message":{"id":"msg_A","content":[]}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"th1"}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"th2"}},"parent_tool_use_id":null}'
                  echo '{"type":"assistant","message":{"id":"msg_A","role":"assistant","content":[{"type":"thinking","thinking":"th1th2"}]},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"ab"}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"SUB"}},"parent_tool_use_id":"toolu_1"}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"cd"}},"parent_tool_use_id":null}'
                  echo '{"type":"assistant","message":{"id":"msg_A","role":"assistant","content":[{"type":"text","text":"abcd"}]},"parent_tool_use_id":null}'
                  echo '{"type":"assistant","message":{"id":"msg_B","role":"assistant","content":[{"type":"text","text":"ef"}]},"parent_tool_use_id":null}'
                  echo '{"type":"result","subtype":"success","result":"abcdef","session_id":"sess-partial","usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """);
        worker = new ClaudeCliWorker(stub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();
        List<String> deltas = new java.util.ArrayList<>();
        List<String> thoughts = new java.util.ArrayList<>();

        LLMResponse resp = worker.turnStream(question("q1"), true, deltas::add, null, thoughts::add, null);

        assertThat(thoughts).containsExactly("th1", "th2");
        // CR-230: 다른 메시지의 글 블록은 빈 줄로 나눈다(TC-CHT-207)
        assertThat(deltas).containsExactly("ab", "cd", "\n\nef");
        assertThat(resp.textContent()).isEqualTo("abcd\n\nef");
    }

    /** CR-230 TC-CHT-207: 도구 앞에 쓴 짧은 말과 도구 뒤 답이 한 문단으로 붙지 않게 새 글 블록 첫 조각 앞에 빈 줄을 둔다. */
    @Test
    void a_new_text_block_after_a_tool_starts_a_new_paragraph() throws IOException {
        Path stub = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-blocks"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"stream_event","event":{"type":"message_start","message":{"id":"msg_A","content":[]}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"화면을 "}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"읽겠습니다."}},"parent_tool_use_id":null}'
                  echo '{"type":"assistant","message":{"id":"msg_A","role":"assistant","content":[{"type":"text","text":"화면을 읽겠습니다."}]},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_start","index":1,"content_block":{"type":"tool_use","id":"toolu_1","name":"mcp__aimbase-data__screen_read","input":{}}},"parent_tool_use_id":null}'
                  echo '{"type":"assistant","message":{"id":"msg_A","role":"assistant","content":[{"type":"tool_use","id":"toolu_1","name":"mcp__aimbase-data__screen_read","input":{}}]},"parent_tool_use_id":null}'
                  echo '{"type":"user","message":{"role":"user","content":[{"type":"tool_result","tool_use_id":"toolu_1","content":"{}"}]},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"message_start","message":{"id":"msg_B","content":[]}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"취소 요청 "}},"parent_tool_use_id":null}'
                  echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"단추는 위에 있습니다."}},"parent_tool_use_id":null}'
                  echo '{"type":"assistant","message":{"id":"msg_B","role":"assistant","content":[{"type":"text","text":"취소 요청 단추는 위에 있습니다."}]},"parent_tool_use_id":null}'
                  echo '{"type":"result","subtype":"success","result":"x","session_id":"sess-blocks","usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """);
        worker = new ClaudeCliWorker(stub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();
        List<String> deltas = new java.util.ArrayList<>();

        LLMResponse resp = worker.turnStream(question("q1"), true, deltas::add, null, null, null);

        assertThat(deltas).containsExactly("화면을 ", "읽겠습니다.", "\n\n취소 요청 ", "단추는 위에 있습니다.");
        assertThat(resp.textContent()).isEqualTo("화면을 읽겠습니다.\n\n취소 요청 단추는 위에 있습니다.");
    }

    /** CR-230 TC-CHT-207: 이미 줄바꿈으로 끝났으면 모자란 만큼만, 빈 줄이면 그대로, 첫 블록은 아무것도 붙이지 않는다. */
    @Test
    void join_text_block_adds_only_the_missing_newlines() {
        assertThat(ClaudeCliWorker.joinTextBlock("", "b")).isEqualTo("b");
        assertThat(ClaudeCliWorker.joinTextBlock("a", "b")).isEqualTo("\n\nb");
        assertThat(ClaudeCliWorker.joinTextBlock("a\n", "b")).isEqualTo("\nb");
        assertThat(ClaudeCliWorker.joinTextBlock("a\n\n", "b")).isEqualTo("b");
        assertThat(ClaudeCliWorker.joinTextBlock("a", "\nb")).isEqualTo("\n\nb");
        assertThat(ClaudeCliWorker.joinTextBlock("a", "\n\nb")).isEqualTo("\n\nb");
    }

    /**
     * CR-175 TC-CHT-020: 답하는 중에 멈추면 CLI 에 멈춤 신호 한 줄을 쓰고, CLI 의 오류 끝을 오류로 올리지 않고
     * 받은 데까지로 끝낸다. 멈춤의 control_response 거절은 생각 거절로 보지 않는다. 작업자는 남아 다음 질문에 답한다.
     */
    @Test
    void interrupt_ends_the_turn_with_received_text_and_keeps_the_worker() throws IOException {
        Path stdinDump = tempDir.resolve("stdin-interrupt-" + System.nanoTime() + ".txt");
        Path stub = writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-int"}'
                N=0
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo "$line" >> '%s'
                  case "$line" in
                    *'"subtype":"interrupt"'*)
                      RID=$(echo "$line" | sed -E 's/.*"request_id":"([^"]+)".*/\\1/')
                      echo '{"type":"control_response","response":{"subtype":"error","request_id":"'"$RID"'","error":"x"}}'
                      echo '{"type":"result","subtype":"error_during_execution","is_error":true,"result":"Request interrupted","session_id":"sess-int","usage":{"input_tokens":1,"output_tokens":1}}' ;;
                    *)
                      N=$((N+1))
                      if [ "$N" = "1" ]; then
                        echo '{"type":"stream_event","event":{"type":"message_start","message":{"id":"msg_1","content":[]}},"parent_tool_use_id":null}'
                        echo '{"type":"stream_event","event":{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":"part"}},"parent_tool_use_id":null}'
                      else
                        echo '{"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"next"}]}}'
                        echo '{"type":"result","subtype":"success","result":"next","session_id":"sess-int","usage":{"input_tokens":1,"output_tokens":1}}'
                      fi ;;
                  esac
                done
                """.formatted(stdinDump.toString()));
        worker = new ClaudeCliWorker(stub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.start();

        assertThat(worker.interrupt()).isFalse();

        List<String> deltas = new java.util.ArrayList<>();
        LLMResponse stopped = worker.turnStream(question("q1"), true, d -> {
            deltas.add(d);
            assertThat(worker.interrupt()).isTrue();
        }, null, null, null);

        assertThat(deltas).containsExactly("part");
        assertThat(stopped.finishReason()).isEqualTo(LLMResponse.FinishReason.END);
        assertThat(stopped.textContent()).isEqualTo("part");
        assertThat(worker.interrupt()).isFalse();

        LLMResponse next = worker.turn(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q2"));
        assertThat(next.textContent()).isEqualTo("next");

        List<String> lines = Files.readAllLines(stdinDump);
        assertThat(lines).hasSize(3);
        assertThat(lines.get(0)).contains("\"type\":\"user\"").contains("q1");
        assertThat(lines.get(1)).contains("\"type\":\"control_request\"")
                .contains("\"request_id\":\"interrupt-").contains("\"subtype\":\"interrupt\"");
        assertThat(lines.get(2)).contains("\"type\":\"user\"").contains("q2");
    }

    private static List<UnifiedMessage> question(String text) {
        return List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, text));
    }

    /** 받은 줄을 모두 적고, 생각 신호에는 {@code controlResult} 로 답하고, 질문에는 생각 블록, 답 블록, 끝을 낸다. */
    /**
     * CR-175 TC-CHT-018: 새로 뜬 작업자(모델 바꾸기, 쉬던 작업자 정리 뒤)는 지난 대화를 받아도 user 줄을 하나만
     * 쓴다. 줄마다 쓰면 CLI 가 줄마다 답하고 이 턴은 가장 오래된 질문의 답을 돌려준다.
     */
    @Test
    @DisplayName("IT-09-023 4 새로_뜬_작업자는_지난_대화를_이번_질문_앞에_붙인_user_줄_하나로_받는다")
    void new_worker_gets_previous_conversation_in_one_line_ending_with_current_question() throws IOException {
        Path stdinDump = tempDir.resolve("stdin-history-" + System.nanoTime() + ".txt");
        worker = new ClaudeCliWorker(thinkingStub(stdinDump, "success").toString(), null, null, false, null,
                Duration.ofSeconds(10));
        worker.start();

        LLMResponse resp = worker.turnFirst(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, "screen-context"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q1"),
                UnifiedMessage.ofText(UnifiedMessage.Role.ASSISTANT, "a1"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q2"),
                UnifiedMessage.ofText(UnifiedMessage.Role.ASSISTANT, "a2"),
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q3")));

        List<String> lines = Files.readAllLines(stdinDump);
        assertThat(lines).hasSize(1);
        String text = (String) ((Map<?, ?>) new com.fasterxml.jackson.databind.ObjectMapper()
                .readValue(lines.get(0), Map.class).get("message")).get("content");
        assertThat(text).startsWith("screen-context\n\n<previous_conversation>\n");
        assertThat(text).containsSubsequence("<user>\nq1\n</user>", "<assistant>\na1\n</assistant>",
                "<user>\nq2\n</user>", "<assistant>\na2\n</assistant>", "</previous_conversation>");
        assertThat(text).endsWith("</previous_conversation>\n\nq3");
        assertThat(resp.textContent()).isEqualTo("answer-text");
    }

    /** CR-175 TC-CHT-018: 지난 도구 결과와 빈 답은 지난 대화에 넣지 않고, 지난 질문이 없으면 덩어리를 만들지 않는다. */
    @Test
    void previous_conversation_skips_tool_results_and_blank_messages() {
        assertThat(ClaudeCliWorker.previousConversation(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, "ctx")))).isEmpty();
        String text = ClaudeCliWorker.previousConversation(List.of(
                UnifiedMessage.ofText(UnifiedMessage.Role.USER, "q1"),
                UnifiedMessage.ofAssistantWithToolUse(List.of(
                        new ContentBlock.ToolUse("tu-1", "lookup", Map.of()))),
                UnifiedMessage.ofToolResults(List.of(new ContentBlock.ToolResult("tu-1", "tool-output"))),
                UnifiedMessage.ofText(UnifiedMessage.Role.ASSISTANT, "a1")));
        assertThat(text).isEqualTo("<previous_conversation>\n<user>\nq1\n</user>\n<assistant>\na1\n</assistant>\n"
                + "</previous_conversation>");
    }

    private Path thinkingStub(Path stdinDump, String controlResult) throws IOException {
        return writeStub("""
                #!/bin/bash
                echo '{"type":"system","subtype":"init","session_id":"sess-think"}'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo "$line" >> '%s'
                  case "$line" in
                    *'"control_request"'*)
                      echo '{"type":"control_response","response":{"subtype":"%s","request_id":"x","error":"unsupported"}}' ;;
                    *)
                      echo '{"type":"assistant","message":{"role":"assistant","content":[{"type":"thinking","thinking":"think-text","signature":"s"}]}}'
                      echo '{"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"answer-text"}]}}'
                      echo '{"type":"result","subtype":"success","result":"answer-text","session_id":"sess-think","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}' ;;
                  esac
                done
                """.formatted(stdinDump.toString(), controlResult));
    }

    private Path writeStub(String body) throws IOException {
        Path p = tempDir.resolve("claude-stub-" + System.nanoTime() + ".sh");
        Files.writeString(p, body);
        try {
            Files.setPosixFilePermissions(p, EnumSet.of(
                    PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE));
        } catch (UnsupportedOperationException ignored) {
            // Windows — 테스트 자체가 POSIX 가정이므로 skip 되더라도 무해
        }
        return p;
    }

    @SuppressWarnings("unused")
    private static Set<PosixFilePermission> exec() {
        return EnumSet.of(PosixFilePermission.OWNER_EXECUTE);
    }

    // CR-196 BIZ-283: 계정의 1년 토큰은 환경변수로만 CLI 에 간다.

    @Test
    @DisplayName("TC-TOK-004 앞서는 인증 다섯을 빼고 CLAUDE_CODE_OAUTH_TOKEN 을 넣는다")
    void cr196_oauth_token_replaces_overriding_auth() {
        Map<String, String> env = new java.util.HashMap<>(Map.of(
                "ANTHROPIC_AUTH_TOKEN", "a", "ANTHROPIC_API_KEY", "b", "CLAUDE_CODE_USE_BEDROCK", "1",
                "CLAUDE_CODE_USE_VERTEX", "1", "CLAUDE_CODE_USE_FOUNDRY", "1", "PATH", "/bin"));

        ClaudeCliWorker.applyOauthToken(env, ClaudeAccountTokenTest.TOKEN);

        assertThat(env).containsOnly(
                Map.entry("PATH", "/bin"), Map.entry("CLAUDE_CODE_OAUTH_TOKEN", ClaudeAccountTokenTest.TOKEN));

        Map<String, String> untouched = new java.util.HashMap<>(Map.of("ANTHROPIC_API_KEY", "b"));
        ClaudeCliWorker.applyOauthToken(untouched, null);
        assertThat(untouched).containsOnly(Map.entry("ANTHROPIC_API_KEY", "b"));
    }

    @Test
    @DisplayName("TC-TOK-004,005 CLI 는 토큰을 환경변수로 받고 명령 인자에는 없다")
    void cr196_cli_gets_token_by_env_not_args() throws IOException {
        Path dump = tempDir.resolve("auth-" + System.nanoTime() + ".txt");
        Path stub = writeStub("""
                #!/bin/bash
                { echo "env=${CLAUDE_CODE_OAUTH_TOKEN:-unset}"; echo "args=$*"; } > '%s'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"system","subtype":"init","session_id":"sess-tok"}'
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-tok","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(dump));
        worker = new ClaudeCliWorker(stub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.setOauthToken(ClaudeAccountTokenTest.TOKEN);
        worker.start();

        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        List<String> lines = Files.readAllLines(dump);
        assertThat(lines.get(0)).isEqualTo("env=" + ClaudeAccountTokenTest.TOKEN);
        assertThat(lines.get(1)).doesNotContain(ClaudeAccountTokenTest.TOKEN);
        assertThatThrownBy(() -> worker.setOauthToken("x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("TC-TOK-029 API 키 계정의 CLI 는 ANTHROPIC_API_KEY 만 받고 명령 인자에는 값이 없다")
    void cr237_cli_gets_api_key_by_env_not_args() throws IOException {
        Path dump = tempDir.resolve("auth-key-" + System.nanoTime() + ".txt");
        Path stub = writeStub("""
                #!/bin/bash
                { echo "key=${ANTHROPIC_API_KEY:-unset}"; echo "oauth=${CLAUDE_CODE_OAUTH_TOKEN:-unset}"; echo "args=$*"; } > '%s'
                while IFS= read -r line; do
                  if [ -z "$line" ]; then continue; fi
                  echo '{"type":"system","subtype":"init","session_id":"sess-key"}'
                  echo '{"type":"result","subtype":"success","result":"ok","session_id":"sess-key","total_cost_usd":0.0,"usage":{"input_tokens":1,"output_tokens":1}}'
                done
                """.formatted(dump));
        worker = new ClaudeCliWorker(stub.toString(), null, null, false, null, Duration.ofSeconds(10));
        worker.setAccountAuth(new ClaudeAccountAuth("ANTHROPIC_API_KEY", ClaudeAccountAuthTest.API_KEY));
        worker.start();

        worker.turnFirst(List.of(UnifiedMessage.ofText(UnifiedMessage.Role.USER, "go")));

        List<String> lines = Files.readAllLines(dump);
        assertThat(lines.get(0)).isEqualTo("key=" + ClaudeAccountAuthTest.API_KEY);
        assertThat(lines.get(1)).isEqualTo("oauth=unset");
        assertThat(lines.get(2)).doesNotContain(ClaudeAccountAuthTest.API_KEY);
        assertThatThrownBy(() -> worker.setAccountAuth(null)).isInstanceOf(IllegalStateException.class);
    }
}
