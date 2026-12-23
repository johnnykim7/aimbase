package com.platform.orchestrator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-257: 응답 형식을 정한 요청의 답에서 JSON 객체 구간을 읽는 규칙. */
class OrchestratorStructuredTextTest {

    @Test
    @DisplayName("앞에 설명이 붙은 답은 객체 구간만 읽는다")
    void readsObjectAfterPreamble() {
        assertThat(OrchestratorEngine.extractJsonFromText("자료를 확인하겠습니다.\n\n{\"raise\":true}"))
                .isEqualTo("{\"raise\":true}");
    }

    @Test
    @DisplayName("객체로 시작하는 답은 글 안에 중괄호가 있어도 그대로 둔다")
    void keepsPureJson() {
        String json = "{\"draft\":\"} \",\"item\":{\"id\":1}}";
        assertThat(OrchestratorEngine.extractJsonFromText(json)).isEqualTo(json);
    }

    @Test
    @DisplayName("펜스로 감싼 답은 안쪽만 읽고, 객체가 없는 답은 원문을 돌려준다")
    void fenceAndPlainText() {
        assertThat(OrchestratorEngine.extractJsonFromText("```json\n{\"a\":1}\n```")).isEqualTo("{\"a\":1}");
        assertThat(OrchestratorEngine.extractJsonFromText("답할 수 없습니다")).isEqualTo("답할 수 없습니다");
    }
}
