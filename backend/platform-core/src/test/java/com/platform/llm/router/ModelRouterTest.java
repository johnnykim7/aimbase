package com.platform.llm.router;

import com.platform.config.PlatformSettingsService;
import com.platform.llm.ConnectionAdapterFactory;
import com.platform.llm.LLMAdapterRegistry;
import com.platform.llm.adapter.LLMAdapter;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.LLMRequest;
import com.platform.llm.model.UnifiedMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** TC-CHT-010(CR-175, CR-213), TC-LLM-213-001: 기본 모델과 예비 모델은 런타임 설정이다. */
@ExtendWith(MockitoExtension.class)
class ModelRouterTest {

    private static final String SETTING_MODEL = "anthropic/claude-opus-5-5";

    @Mock private LLMAdapterRegistry registry;
    @Mock private PlatformSettingsService platformSettings;
    @Mock private LLMAdapter adapter;

    private ModelRouter router;

    @BeforeEach
    void setUp() {
        router = new ModelRouter(registry, platformSettings);
        lenient().when(platformSettings.getString(eq(ConnectionAdapterFactory.DEFAULT_MODEL_SETTING_KEY), isNull()))
                .thenReturn(SETTING_MODEL);
    }

    @Test
    void auto_and_blank_resolve_to_setting_value() {
        assertThat(router.resolveModelId("auto")).isEqualTo(SETTING_MODEL);
        assertThat(router.resolveModelId("")).isEqualTo(SETTING_MODEL);
        assertThat(router.resolveModelId(null)).isEqualTo(SETTING_MODEL);
    }

    @Test
    void explicit_model_is_kept() {
        assertThat(router.resolveModelId("anthropic/claude-haiku-4-5")).isEqualTo("anthropic/claude-haiku-4-5");
    }

    @Test
    void auto_routes_to_adapter_of_setting_model() {
        when(platformSettings.getString(eq(ConnectionAdapterFactory.DEFAULT_MODEL_SETTING_KEY), isNull()))
                .thenReturn("openai/gpt-4o");
        when(registry.getAdapter("openai/gpt-4o")).thenReturn(adapter);
        LLMRequest request = new LLMRequest("auto",
                List.of(new UnifiedMessage(UnifiedMessage.Role.USER, List.of(new ContentBlock.Text("보고서 써 줘")))));

        assertThat(router.route(request)).isSameAs(adapter);
    }

    @Test
    void fallback_chain_is_default_then_setting_list() {
        when(platformSettings.getStringList(ModelRouter.FALLBACK_MODELS_SETTING_KEY, List.of()))
                .thenReturn(List.of("anthropic/claude-haiku-4-5-20251001", "openai/gpt-4o"));

        assertThat(router.getFallbackChain())
                .containsExactly(SETTING_MODEL, "anthropic/claude-haiku-4-5-20251001", "openai/gpt-4o");
    }

    @Test
    void empty_fallback_setting_leaves_default_only() {
        when(platformSettings.getStringList(ModelRouter.FALLBACK_MODELS_SETTING_KEY, List.of()))
                .thenReturn(List.of());

        assertThat(router.getFallbackChain()).containsExactly(SETTING_MODEL);
    }

    @Test
    void empty_setting_fails_loudly() {
        when(platformSettings.getString(eq(ConnectionAdapterFactory.DEFAULT_MODEL_SETTING_KEY), isNull()))
                .thenReturn(" ");

        assertThatThrownBy(() -> router.resolveModelId("auto"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(ConnectionAdapterFactory.DEFAULT_MODEL_SETTING_KEY);
    }
}
