package com.platform.runner.codexcli;

import com.platform.runner.claudecli.ClaudeCliWorker;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Codex 일꾼 LLM_CALL 은 회사 시스템 조회 범위를 연 단계만 통로 항목 하나를 붙인다 (CR-215 TC-CDB-013)")
class CodexMcpServersDataOnlyTest {

    private static final String CONFIG = """
            {"mcpServers":{"aimbase-server":{"type":"http","url":"http://api:8280/mcp",
             "headers":{"Authorization":"Bearer k"}},
             "other":{"type":"http","url":"http://other/mcp"}}}
            """;

    @Test
    void stepWithScopeGetsOnlyTheDataChannel() {
        List<CodexCliCommand.McpServer> servers =
                CodexMcpServers.dataOnly(CONFIG, "run-1", "run-1", List.of("company_db_query"));

        assertThat(servers).hasSize(1);
        CodexCliCommand.McpServer data = servers.get(0);
        assertThat(data.key()).isEqualTo(ClaudeCliWorker.DATA_SERVER_KEY);
        assertThat(data.url()).isEqualTo("http://api:8280/mcp-data");
        assertThat(data.enabledTools()).containsExactly("company_db_query");
        assertThat(data.headers()).containsEntry("X-Aimbase-Session-Id", "run-1")
                .containsEntry("X-Aimbase-Channel-Tools", "company_db_query")
                .containsEntry("Authorization", "Bearer k");
    }

    @Test
    void stepWithoutScopeGetsNoServer() {
        assertThat(CodexMcpServers.dataOnly(CONFIG, "run-1", null, null)).isEmpty();
        assertThat(CodexMcpServers.dataOnly(CONFIG, "run-1", " ", List.of("company_db_query"))).isEmpty();
    }
}
