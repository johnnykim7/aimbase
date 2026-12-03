package com.platform.runner.codexcli;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-210 TC-CODEX-001, TC-CODEX-002. */
class CodexCliCommandTest {

    private static final String SERVER_KEY = "srv-key-7f3a";
    private static final String WORK_DIR = "/data/workspace/run-1";

    private static CodexCliCommand.McpServer server(List<String> enabled) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Aimbase-Server-Key", SERVER_KEY);
        headers.put("X-Aimbase-Working-Directory", WORK_DIR);
        return new CodexCliCommand.McpServer("aimbase-server", "http://api:8280/mcp/sse", headers, enabled);
    }

    @Test
    void first_turn_command_runs_read_only_with_required_server_and_allow_list() {
        CodexCliCommand.Built built = CodexCliCommand.build("/usr/bin/codex", "gpt-6.1-sol", null, null,
                List.of(server(List.of("search_docs", "read_page"))), Duration.ofSeconds(30), Duration.ofSeconds(600), List.of());
        List<String> cmd = built.command();

        assertThat(cmd.subList(0, 5)).containsExactly(
                "/usr/bin/codex", "exec", "--json", "--ignore-user-config", "--skip-git-repo-check");
        assertThat(cmd).doesNotContain("resume");
        assertThat(String.join(" ", cmd))
                .contains("-m gpt-6.1-sol")
                .contains("--disable shell_tool")
                .contains("--disable unified_exec")
                .contains("-c sandbox_mode=\"read-only\"")
                .contains("-c web_search=\"disabled\"")
                .contains("-c mcp_servers.aimbase-server.url=\"http://api:8280/mcp/sse\"")
                .contains("-c mcp_servers.aimbase-server.required=true")
                .contains("-c mcp_servers.aimbase-server.default_tools_approval_mode=\"approve\"")
                .contains("-c mcp_servers.aimbase-server.enabled_tools=[\"search_docs\",\"read_page\"]")
                .contains("-c mcp_servers.aimbase-server.startup_timeout_sec=30")
                .contains("-c mcp_servers.aimbase-server.tool_timeout_sec=600")
                .contains("-c mcp_servers.aimbase-server.env_http_headers={\"X-Aimbase-Server-Key\"=\"AIMBASE_CODEX_MCP_0_0\","
                        + "\"X-Aimbase-Working-Directory\"=\"AIMBASE_CODEX_MCP_0_1\"}");
        // 작업 폴더는 명령 칸이 아니라 프로세스 폴더로 간다.
        assertThat(cmd).doesNotContain("-C", "-s", "--cd");
        assertThat(cmd.get(cmd.size() - 1)).isEqualTo("-");
        assertThat(built.env()).containsExactly(
                Map.entry("AIMBASE_CODEX_MCP_0_0", SERVER_KEY),
                Map.entry("AIMBASE_CODEX_MCP_0_1", WORK_DIR));
    }

    @Test
    void logged_command_carries_no_header_values() {
        CodexCliCommand.Built first = CodexCliCommand.build("codex", null, null, null,
                List.of(server(null)), null, null, List.of());
        CodexCliCommand.Built next = CodexCliCommand.build("codex", null, "th-1", null,
                List.of(server(null)), null, null, List.of());

        for (CodexCliCommand.Built built : List.of(first, next)) {
            assertThat(built.command()).noneMatch(arg -> arg.contains(SERVER_KEY) || arg.contains(WORK_DIR));
            assertThat(built.env()).containsValues(SERVER_KEY, WORK_DIR);
            assertThat(String.join(" ", built.command())).doesNotContain("enabled_tools").doesNotContain(" -m ");
        }
    }

    @Test
    void next_turn_resumes_thread_and_reads_question_from_stdin() {
        List<String> cmd = CodexCliCommand.build("codex", "gpt-6.1-sol", "th-1", List.of(), List.of(), null, null, List.of())
                .command();

        assertThat(cmd.subList(0, 3)).containsExactly("codex", "exec", "resume");
        assertThat(cmd.subList(cmd.size() - 2, cmd.size())).containsExactly("th-1", "-");
        assertThat(String.join(" ", cmd)).contains("-c sandbox_mode=\"read-only\"").doesNotContain("--disable");
    }

    /** CR-212 TC-CODEX-014: --image 는 값을 여럿 받으므로 대화 번호와 표준입력 앞, 다른 칸 앞에 둔다. */
    @Test
    void images_come_one_flag_each_before_other_options() {
        for (String thread : new String[] {null, "th-1"}) {
            List<String> cmd = CodexCliCommand.build("codex", null, thread, List.of(), List.of(server(null)),
                    null, null, List.of("/tmp/a.png", "/tmp/b.jpg")).command();
            int start = thread == null ? 2 : 3;

            assertThat(cmd.subList(start, start + 5))
                    .containsExactly("--image", "/tmp/a.png", "--image", "/tmp/b.jpg", "--json");
            assertThat(cmd.get(cmd.size() - 1)).isEqualTo("-");
        }
        assertThat(CodexCliCommand.build("codex", null, null, List.of(), List.of(), null, null, List.of())
                .command()).doesNotContain("--image");
    }

    @Test
    void toml_values_and_keys_are_quoted() {
        assertThat(CodexCliCommand.toml("a\"b\\c\nd")).isEqualTo("\"a\\\"b\\\\c\\nd\"");
        assertThat(CodexCliCommand.tomlKey("aimbase-server")).isEqualTo("aimbase-server");
        assertThat(CodexCliCommand.tomlKey("my.server")).isEqualTo("\"my.server\"");
    }
}
