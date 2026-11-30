package com.platform.llm;

import com.platform.config.PlatformSettingsService;
import com.platform.domain.ConnectionEntity;
import com.platform.llm.adapter.ClaudeCliRunnerClient;
import com.platform.llm.adapter.CodexCliAdapter;
import com.platform.repository.ConnectionRepository;
import com.platform.service.AgentRegistryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** CR-210 TC-CODEX-011, TC-CODEX-013: Codex 연결 종류와 모델 필수. */
class CodexCliConnectionTest {

    private ConnectionRepository connectionRepository;
    private ConnectionAdapterFactory factory;

    @BeforeEach
    void setUp() {
        connectionRepository = mock(ConnectionRepository.class);
        PlatformSettingsService settings = mock(PlatformSettingsService.class);
        when(settings.getString(anyString(), anyString())).thenReturn("*");
        when(settings.getString(eq(ConnectionAdapterFactory.DEFAULT_MODEL_SETTING_KEY), isNull()))
                .thenReturn("anthropic/claude-opus-5-5");
        factory = new ConnectionAdapterFactory(connectionRepository, 16000,
                mock(com.platform.llm.thinking.AdaptiveThinkingPolicy.class), settings,
                mock(ClaudeCliRunnerClient.class), mock(AgentRegistryService.class));
    }

    private void stub(String id, String adapter, Map<String, Object> config) {
        ConnectionEntity e = new ConnectionEntity();
        e.setId(id);
        e.setName(id);
        e.setAdapter(adapter);
        e.setStatus("active");
        e.setConfig(new HashMap<>(config));
        when(connectionRepository.findById(id)).thenReturn(Optional.of(e));
    }

    @Test
    void codex_names_normalize_to_codex_cli() {
        for (String name : new String[] {"codex-cli", "codex", "CODEX-CLI", "Codex CLI"}) {
            assertThat(ConnectionAdapterFactory.normalizeAdapterType(name)).as(name).isEqualTo("codex-cli");
        }
        assertThat(ConnectionAdapterFactory.normalizeAdapterType("Claude CLI")).isEqualTo("anthropic-cli");
    }

    @Test
    void codex_connection_builds_without_api_key_and_counts_as_cli() {
        stub("cx-1", "Codex CLI", Map.of("model", "gpt-6.1-sol", "config_dir", "/home/appuser/.codex-accounts/a"));

        assertThat(factory.getAdapter("cx-1")).isInstanceOf(CodexCliAdapter.class);
        assertThat(factory.getAdapter("cx-1").getProvider()).isEqualTo("codex-cli");
        assertThat(factory.isCliConnection("cx-1")).isTrue();
        assertThat(factory.writesWorkspaceFiles("cx-1")).isFalse();
        assertThat(factory.defaultModel("cx-1")).isEqualTo("gpt-6.1-sol");
    }

    @Test
    void claude_cli_connection_still_writes_workspace_files() {
        stub("cl-1", "anthropic-cli", Map.of("model", "claude-sonnet-5-5"));

        assertThat(factory.isCliConnection("cl-1")).isTrue();
        assertThat(factory.writesWorkspaceFiles("cl-1")).isTrue();
    }

    @Test
    void codex_connection_without_model_is_refused() {
        stub("cx-2", "codex-cli", Map.of("config_dir", "/home/appuser/.codex-accounts/a"));

        assertThatThrownBy(() -> factory.getAdapter("cx-2"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Codex CLI connection 'cx-2' has no model configured");
        assertThatThrownBy(() -> factory.defaultModel("cx-2"))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("has no model configured");
        assertThat(factory.resolveModel("cx-2", "gpt-6.1-sol")).isEqualTo("gpt-6.1-sol");
    }
}
