package com.platform.llm.adapter;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CR-213 TC-LLM-213-005: 모델을 적지 않은 Bedrock 연결은 코드 기본값으로 돌지 않는다(BIZ-312). */
class BedrockAdapterTest {

    @Test
    void reads_model_id_then_model() {
        assertThat(new BedrockAdapter(Map.of("model_id", "anthropic.a", "model", "anthropic.b")).getSupportedModels())
                .containsExactly("anthropic.a");
        assertThat(new BedrockAdapter(Map.of("model", "anthropic.b")).getSupportedModels())
                .containsExactly("anthropic.b");
    }

    @Test
    void missing_model_is_rejected() {
        assertThatThrownBy(() -> new BedrockAdapter(Map.of("base_url", "http://localhost")))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getReason()).contains("model_id");
                });
    }
}
