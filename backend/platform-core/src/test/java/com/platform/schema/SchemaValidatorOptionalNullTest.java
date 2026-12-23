package com.platform.schema;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** CR-257: 선택 항목에 적힌 null 은 생략으로 읽고, 필수 항목 검사는 그대로 둔다. */
class SchemaValidatorOptionalNullTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final SchemaValidator validator = new SchemaValidator(MAPPER);

    private static final String SCHEMA = """
            {"type":"object","required":["raise","draft"],"properties":{
              "raise":{"type":"boolean"},
              "draft":{"type":"string"},
              "note":{"type":["string","null"]},
              "free":{},
              "instruction":{"type":"object","required":["title"],"properties":{
                "title":{"type":"string"},"dueAt":{"type":"string"}}},
              "items":{"type":"array","items":{"type":"object","properties":{"memo":{"type":"string"}}}}}}
            """;

    private static Map<String, Object> json(String text) throws Exception {
        return MAPPER.readValue(text, new TypeReference<>() {});
    }

    private Map<String, Object> omit(String data) throws Exception {
        return SchemaValidator.omitOptionalNulls(json(SCHEMA), json(data));
    }

    @Test
    @DisplayName("선택 항목의 null 은 빠지고 형식 검사를 통과한다")
    void omitsOptionalNull() throws Exception {
        String answer = "{\"raise\":true,\"draft\":\"답\",\"instruction\":null}";
        assertThat(validator.validate(json(SCHEMA), json(answer)).valid()).isFalse();
        Map<String, Object> data = omit(answer);
        assertThat(data).containsOnlyKeys("raise", "draft");
        assertThat(validator.validate(json(SCHEMA), data).valid()).isTrue();
    }

    @Test
    @DisplayName("객체와 배열 안의 선택 항목도 같은 규칙으로 읽는다")
    void omitsNestedNull() throws Exception {
        Map<String, Object> data = omit("{\"raise\":true,\"draft\":\"답\","
                + "\"instruction\":{\"title\":\"일\",\"dueAt\":null},\"items\":[{\"memo\":null}]}");
        assertThat(data.get("instruction")).isEqualTo(Map.of("title", "일"));
        assertThat(data.get("items")).isEqualTo(java.util.List.of(Map.of()));
        assertThat(validator.validate(json(SCHEMA), data).valid()).isTrue();
    }

    @Test
    @DisplayName("필수 항목의 null 은 남아 검사에서 걸린다")
    void keepsRequiredNull() throws Exception {
        assertThat(validator.validate(json(SCHEMA), omit("{\"raise\":true,\"draft\":null}")).valid()).isFalse();
        assertThat(validator.validate(json(SCHEMA),
                omit("{\"raise\":true,\"draft\":\"답\",\"instruction\":{\"title\":null}}")).valid()).isFalse();
    }

    @Test
    @DisplayName("null 을 받는 항목과 타입이 없는 항목, 스키마에 없는 항목은 그대로 둔다")
    void keepsAllowedNull() throws Exception {
        Map<String, Object> data = omit("{\"raise\":true,\"draft\":\"답\",\"note\":null,\"free\":null,\"extra\":null}");
        assertThat(data).containsKeys("note", "free", "extra");
    }
}
