package com.platform.runner.claudecli;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClaudeCliAdapterConfigTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void emits_empty_mcpServers_when_nothing_configured() throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        JsonNode root = MAPPER.readTree(cfg.resolveMcpConfigJson());
        assertThat(root.has("mcpServers")).isTrue();
        assertThat(root.get("mcpServers").size()).isEqualTo(0);
    }

    @Test
    void emits_aimbase_legacy_key_when_only_local_jar() throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        cfg.setAimbaseAgentJar("/opt/aimbase/aimbase-agent.jar");

        JsonNode root = MAPPER.readTree(cfg.resolveMcpConfigJson());
        JsonNode servers = root.get("mcpServers");
        // 호환 모드: 기존 키 'aimbase' 유지
        assertThat(servers.has("aimbase")).isTrue();
        assertThat(servers.has("aimbase-local")).isFalse();
        assertThat(servers.has("aimbase-server")).isFalse();
        assertThat(servers.get("aimbase").get("command").asText()).isEqualTo("java");
    }

    @Test
    @DisplayName("IT-01-010 5 서버_노출이면_aimbase-server_에_키를_Authorization_ApiKey_머리글로만_싣는다")
    void emits_dual_keys_when_server_exposure_enabled() throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        cfg.setAimbaseAgentJar("/opt/aimbase/aimbase-agent.jar");
        cfg.setServerMcpBaseUrl("https://aimbase.example.com");
        cfg.setServerMcpApiKey("k-secret");
        cfg.setServerMcpAgentId("agent-uuid-1");

        JsonNode root = MAPPER.readTree(cfg.resolveMcpConfigJson());
        JsonNode servers = root.get("mcpServers");

        assertThat(servers.has("aimbase-local")).isTrue();
        assertThat(servers.has("aimbase-server")).isTrue();
        assertThat(servers.has("aimbase")).isFalse();

        JsonNode server = servers.get("aimbase-server");
        // CR-124: SSE → Streamable HTTP. SSE 는 2025-11-25 협상이 불가해 CLI 가 도구를 못 본다.
        assertThat(server.get("type").asText()).isEqualTo("http");
        assertThat(server.get("url").asText()).isEqualTo("https://aimbase.example.com/mcp");
        JsonNode headers = server.get("headers");
        // CR-154: CLI 접속 기록이 가리는 Authorization 머리글로만 키를 싣는다
        assertThat(headers.get("Authorization").asText()).isEqualTo("ApiKey k-secret");
        assertThat(headers.has("X-API-Key")).isFalse();
        assertThat(headers.get("X-Aimbase-Agent-Id").asText()).isEqualTo("agent-uuid-1");
    }

    @Test
    void server_exposure_only_emits_server_key() throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        cfg.setServerMcpBaseUrl("https://aimbase.example.com/");
        cfg.setServerMcpApiKey("k-secret");

        JsonNode root = MAPPER.readTree(cfg.resolveMcpConfigJson());
        JsonNode servers = root.get("mcpServers");

        assertThat(servers.has("aimbase-server")).isTrue();
        assertThat(servers.has("aimbase-local")).isFalse();
        assertThat(servers.has("aimbase")).isFalse();
        // 끝 슬래시 자동 정규화 (CR-124: Streamable 단일 엔드포인트)
        assertThat(servers.get("aimbase-server").get("url").asText())
                .isEqualTo("https://aimbase.example.com/mcp");
    }

    @Test
    void explicit_mcpConfigJson_takes_precedence() throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        String custom = "{\"mcpServers\":{\"custom\":{\"url\":\"http://x/y\"}}}";
        cfg.setMcpConfigJson(custom);
        cfg.setAimbaseAgentJar("/opt/x.jar"); // 무시되어야 함
        cfg.setServerMcpBaseUrl("https://ignored");

        assertThat(cfg.resolveMcpConfigJson()).isEqualTo(custom);
    }

    @Test
    void omits_headers_when_no_credentials() throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        cfg.setServerMcpBaseUrl("https://aimbase.example.com");

        JsonNode root = MAPPER.readTree(cfg.resolveMcpConfigJson());
        JsonNode server = root.get("mcpServers").get("aimbase-server");
        assertThat(server.has("headers")).isFalse();
    }

    @Test
    @DisplayName("TC-TOK-007 내장 공장도 토큰 없는 계정은 워커를 만들지 않는다")
    void cr196_worker_factory_requires_account_token(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        java.time.Clock clock = java.time.Clock.systemUTC();
        ClaudeCliWorkerPool.WorkerFactory factory = cfg.workerFactory(java.time.Duration.ofSeconds(5), null, clock);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> factory.create(null, null, false, dir.toString()))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage(ClaudeAccountToken.MISSING_PREFIX + dir);

        ClaudeAccountTokenTest.writeToken(dir, ClaudeAccountTokenTest.TOKEN, "2099-01-01T00:00:00+09:00");
        assertThat(factory.create(null, null, false, dir.toString())).isNotNull();
    }

    @Test
    @DisplayName("TC-TOK-030 내장 공장도 API 키 계정은 워커를 만들고, 토큰과 함께 있으면 conflict")
    void cr237_worker_factory_accepts_api_key_account(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        ClaudeCliAdapterConfig cfg = new ClaudeCliAdapterConfig();
        ClaudeCliWorkerPool.WorkerFactory factory =
                cfg.workerFactory(java.time.Duration.ofSeconds(5), null, java.time.Clock.systemUTC());

        ClaudeAccountAuthTest.writeApiKey(dir, ClaudeAccountAuthTest.API_KEY);
        assertThat(factory.create(null, null, false, dir.toString())).isNotNull();

        ClaudeAccountTokenTest.writeToken(dir, ClaudeAccountTokenTest.TOKEN, "2099-01-01T00:00:00+09:00");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> factory.create(null, null, false, dir.toString()))
                .isInstanceOf(ClaudeCliException.class)
                .hasMessage(ClaudeAccountAuth.CONFLICT_PREFIX + dir);
    }
}
