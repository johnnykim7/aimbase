package com.platform.orchestrator.stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-260 TC-CHT-249, 250, 251: 답 글 조각에서 첫 JSON 객체의 글만 고른다(BIZ-391). */
class JsonObjectTextTest {

    private static final Map<String, Object> SCHEMA = Map.of("type", "object",
            "properties", Map.of("speech", Map.of("type", "string"), "말", Map.of("type", "string")));

    private static String byCharacter(JsonObjectText text, String answer) {
        StringBuilder sent = new StringBuilder();
        for (char c : answer.toCharArray()) sent.append(text.accept(String.valueOf(c)));
        assertThat(sent.toString()).isEqualTo(text.text());
        return sent.toString();
    }

    @Test
    @DisplayName("TC-CHT-249 글자 하나씩 나뉜 객체를 이으면 원래 객체와 같다")
    void characterByCharacter() {
        String object = "{\n  \"speech\" : \"중괄호 } 와 { 따옴표 \\\" 와 \\\\\", \"extra\": {\"a\": [{}, 1]}}";
        JsonObjectText text = new JsonObjectText(SCHEMA);

        assertThat(byCharacter(text, object)).isEqualTo(object);
        assertThat(text.complete()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-249 칸 이름이 확인되면 값이 끝나기 전에 보낸다")
    void sendsBeforeObjectEnds() {
        JsonObjectText text = new JsonObjectText(SCHEMA);

        assertThat(text.accept("{\"speech\"")).isEmpty();
        assertThat(text.accept(": \"안녕")).isEqualTo("{\"speech\": \"안녕");
        assertThat(text.accept("하세요")).isEqualTo("하세요");
        assertThat(text.complete()).isFalse();
    }

    @Test
    @DisplayName("TC-CHT-249 유니코드 이스케이프로 적은 칸 이름도 알아본다")
    void escapedName() {
        String object = "{\"\\ub9d0\": \"네\"}";
        assertThat(byCharacter(new JsonObjectText(SCHEMA), object)).isEqualTo(object);
    }

    @Test
    @DisplayName("TC-CHT-250 스키마에 properties 가 없으면 첫 중괄호부터 답이다")
    void withoutProperties() {
        JsonObjectText text = new JsonObjectText(Map.of("type", "object"));

        assertThat(byCharacter(text, "답: {} 끝")).isEqualTo("{}");
        assertThat(text.complete()).isTrue();
    }

    @Test
    @DisplayName("TC-CHT-251 앞 설명, 설명 속 중괄호, 코드 블록 표시, 뒤 글과 둘째 객체를 뺀다")
    void onlyFirstObject() {
        String answer = "설정 {a} 와 {\"other\": 1} 과 {{ 를 봤습니다.\n```json\n{\"speech\": \"네\"}\n```\n"
                + "{\"speech\": \"둘째\"}";

        assertThat(byCharacter(new JsonObjectText(SCHEMA), answer)).isEqualTo("{\"speech\": \"네\"}");
        assertThat(new JsonObjectText(SCHEMA).accept(answer)).isEqualTo("{\"speech\": \"네\"}");
    }

    @Test
    @DisplayName("TC-CHT-251 답이 아닌 중괄호 바로 뒤의 객체도 찾는다")
    void objectInsideRejectedBrace() {
        assertThat(byCharacter(new JsonObjectText(SCHEMA), "{ {\"speech\": \"네\"}")).isEqualTo("{\"speech\": \"네\"}");
    }

    @Test
    @DisplayName("TC-CHT-252 객체가 없으면 시작하지 않는다")
    void noObject() {
        JsonObjectText text = new JsonObjectText(SCHEMA);
        assertThat(byCharacter(text, "답할 수 없습니다 {\"speech\"")).isEmpty();
        assertThat(text.started()).isFalse();
    }
}
