package com.platform.runner.claudecli;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.runner.codexcli.CodexCliCommand;
import com.platform.runner.codexcli.CodexMcpServers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CR-217 TC-RUN-217-002, TC-RUN-217-003: 회사 요청의 도구 토큰을 MCP 설정에 넣는 규칙과 일꾼을 다시 띄우는 기준. */
@DisplayName("회사 도구 토큰 (CR-217, BIZ-324)")
class McpTenantTokenTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static final String CONFIG = """
            {"mcpServers":{
              "aimbase-server":{"type":"http","url":"http://aimbase-api:8280/mcp",
                "headers":{"Authorization":"ApiKey runner-key","X-Aimbase-Agent-Id":"agent-1"}},
              "playwright":{"type":"http","url":"http://playwright:9000/mcp",
                "headers":{"Authorization":"ApiKey other-key"}},
              "aimbase-local":{"command":"java","args":["-jar","a.jar"]}
            }}""";

    static String token(Instant exp) {
        String payload = "{\"tenant_id\":\"acme_co\",\"type\":\"runner_mcp\",\"exp\":" + exp.getEpochSecond() + "}";
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return enc.encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8)) + "."
                + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".sig";
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> headers(String config, String server) throws Exception {
        Map<String, Object> root = MAPPER.readValue(config, Map.class);
        Map<String, Object> servers = (Map<String, Object>) root.get("mcpServers");
        return (Map<String, Object>) ((Map<String, Object>) servers.get(server)).get("headers");
    }

    @Test
    @DisplayName("TC-RUN-217-002 토큰이 있으면 Aimbase 서버 항목은 Bearer 토큰이고 실행기 키와 등록 번호가 없다. 다른 항목은 그대로")
    void apply_replaces_server_auth_only() throws Exception {
        String t = token(Instant.now().plusSeconds(3600 * 24));
        String out = McpTenantToken.apply(CONFIG, t);

        Map<String, Object> server = headers(out, "aimbase-server");
        assertThat(server).containsEntry("Authorization", "Bearer " + t)
                .doesNotContainKey("X-Aimbase-Agent-Id");
        assertThat(out).doesNotContain("runner-key");
        assertThat(headers(out, "playwright")).containsEntry("Authorization", "ApiKey other-key");
    }

    @Test
    @DisplayName("TC-RUN-217-002 스킬, 계산 통로 항목도 Aimbase 서버 항목을 본떠 같은 토큰을 싣는다")
    void derived_entries_follow_server_entry() throws Exception {
        String t = token(Instant.now().plusSeconds(3600));
        String withHeaders = ClaudeCliWorker.injectServerHeaders(CONFIG, "/ws/run-1", null, "acme_co:s1");
        String applied = McpTenantToken.apply(withHeaders, t);
        String withData = ClaudeCliWorker.withDataEntry(applied, applied, "acme_co:s1", List.of("data_query"));

        assertThat(headers(withData, ClaudeCliWorker.DATA_SERVER_KEY)).containsEntry("Authorization", "Bearer " + t);
        assertThat(headers(withData, "aimbase-server")).containsEntry("X-Aimbase-Workspace-Path", "/ws/run-1");
        assertThat(withData).doesNotContain("runner-key");
    }

    @Test
    @DisplayName("TC-RUN-217-002 Codex 일꾼의 서버 항목도 같은 토큰이다")
    void codex_servers_use_token() {
        String t = token(Instant.now().plusSeconds(3600));
        List<CodexCliCommand.McpServer> servers = CodexMcpServers.from(CONFIG, null, null, "acme_co:s1",
                "acme_co:s1", List.of("data_query"), null, t);

        CodexCliCommand.McpServer server = servers.stream().filter(s -> s.key().equals("aimbase-server")).findFirst().orElseThrow();
        assertThat(server.headers()).containsEntry("Authorization", "Bearer " + t).doesNotContainKey("X-Aimbase-Agent-Id");
        CodexCliCommand.McpServer data = servers.stream().filter(s -> s.key().equals(ClaudeCliWorker.DATA_SERVER_KEY)).findFirst().orElseThrow();
        assertThat(data.headers()).containsEntry("Authorization", "Bearer " + t);
        CodexCliCommand.McpServer other = servers.stream().filter(s -> s.key().equals("playwright")).findFirst().orElseThrow();
        assertThat(other.headers()).containsEntry("Authorization", "ApiKey other-key");
    }

    @Test
    @DisplayName("토큰이 없으면 설정을 그대로 돌려준다(자기 테넌트 경로)")
    void no_token_keeps_config() {
        assertThat(McpTenantToken.apply(CONFIG, null)).isEqualTo(CONFIG);
        assertThat(McpTenantToken.apply(CONFIG, " ")).isEqualTo(CONFIG);
    }

    @Test
    @DisplayName("설정을 읽지 못하면 실행기 키가 실린 채로 띄우지 않고 실패한다")
    void unreadable_config_fails() {
        assertThatThrownBy(() -> McpTenantToken.apply("{not json", token(Instant.now().plusSeconds(60))))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("TC-RUN-217-003 토큰 기한이 한 시간보다 많이 남으면 새 토큰이 와도 일꾼을 그대로 쓴다")
    void reusable_when_far_from_expiry() {
        Instant now = Instant.now();
        String current = token(now.plusSeconds(3600 * 5));
        assertThat(McpTenantToken.reusable(current, token(now.plusSeconds(3600 * 24)), now)).isTrue();
        assertThat(McpTenantToken.reusable(current, current, now)).isTrue();
        assertThat(McpTenantToken.reusable(null, null, now)).isTrue();
    }

    @Test
    @DisplayName("TC-RUN-217-003 기한이 한 시간 안이거나 토큰을 싣는지가 바뀌면 다시 띄운다")
    void not_reusable_near_expiry_or_mode_change() {
        Instant now = Instant.now();
        assertThat(McpTenantToken.reusable(token(now.plusSeconds(1800)), token(now.plusSeconds(86400)), now)).isFalse();
        assertThat(McpTenantToken.reusable(null, token(now.plusSeconds(86400)), now)).isFalse();
        assertThat(McpTenantToken.reusable(token(now.plusSeconds(86400)), null, now)).isFalse();
        assertThat(McpTenantToken.reusable("broken", token(now.plusSeconds(86400)), now)).isFalse();
    }
}
