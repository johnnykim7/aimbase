package com.platform.llm.adapter;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-213 TC-LLM-213-002: 모델 이름으로 요청값 방식을 나눈다. */
class AnthropicRequestProfileTest {

    @ParameterizedTest
    @ValueSource(strings = {"claude-3-5-sonnet-20241022", "claude-3-7-sonnet-latest", "claude-opus-4-20250514",
            "claude-sonnet-4-20250514", "claude-sonnet-4-6", "claude-opus-4-6", "claude-haiku-4-5-20251001"})
    void older_models_keep_legacy_values(String modelId) {
        assertThat(AnthropicRequestProfile.of(modelId)).isEqualTo(AnthropicRequestProfile.LEGACY);
    }

    @ParameterizedTest
    @CsvSource({
            "claude-sonnet-5-5, ADAPTIVE_BETWEEN_TOOLS",
            "claude-opus-4-7, ADAPTIVE_LOW_EFFORT",
            "claude-opus-4-8, ADAPTIVE_LOW_EFFORT",
            "claude-sonnet-5, ADAPTIVE_LOW_EFFORT",
            "claude-opus-5-5, ADAPTIVE_LOW_EFFORT",
            "claude-haiku-5-5, ADAPTIVE_LOW_EFFORT",
            "claude-next-9, ADAPTIVE_LOW_EFFORT"
    })
    void newer_and_unknown_models_use_adaptive_values(String modelId, AnthropicRequestProfile expected) {
        assertThat(AnthropicRequestProfile.of(modelId)).isEqualTo(expected);
    }
}
