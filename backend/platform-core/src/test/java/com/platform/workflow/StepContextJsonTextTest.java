package com.platform.workflow;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * CR-214 틀 변수의 객체 값(BIZ-315). T3-5 TC-VARJSON-001, 002.
 */
class StepContextJsonTextTest {

    private static Map<String, Object> caseData() {
        Map<String, Object> court = new LinkedHashMap<>();
        court.put("dept", "민사1부");
        court.put("caseNumber", "");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("court", court);
        data.put("parties", List.of("김갑", "이을"));
        data.put("amount", 1500000);
        data.put("urgent", true);
        return data;
    }

    private static StepContext context() {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("case", caseData());
        input.put("labels", List.of("가", "나"));
        input.put("title", "내용증명");
        input.put("count", 3);
        input.put("ratio", 2.5);
        input.put("urgent", false);
        Map<String, Object> gen = new LinkedHashMap<>();
        gen.put("structured_data", Map.of("html", "<p>본문</p>"));
        return new StepContext("run-1", "wf-1", "sess-1", input, Map.of("gen", gen));
    }

    @Test
    @DisplayName("TC-VARJSON-001 객체와 목록은 JSON 한 줄, 한글 그대로, 나머지 값은 그대로다")
    void objectsAreJson() {
        StepContext ctx = context();

        assertThat(ctx.resolve("사건자료: {{input.case}}")).isEqualTo(
                "사건자료: {\"court\":{\"dept\":\"민사1부\",\"caseNumber\":\"\"},\"parties\":[\"김갑\",\"이을\"],"
                        + "\"amount\":1500000,\"urgent\":true}");
        assertThat(ctx.resolve("{{input.labels}}")).isEqualTo("[\"가\",\"나\"]");
        assertThat(ctx.resolve("{{gen.structured_data}}")).isEqualTo("{\"html\":\"<p>본문</p>\"}");
        assertThat(ctx.resolve("{{input.title}}/{{input.count}}/{{input.ratio}}/{{input.urgent}}/{{input.none}}"))
                .isEqualTo("내용증명/3/2.5/false/");
        assertThat(ctx.resolve("{{input.case.court.dept}}")).isEqualTo("민사1부");

        StepContext loop = ctx.withLoopVars(Map.of("feedback", List.of(Map.of("rule", 3))));
        assertThat(loop.resolve("{{loop.feedback}}")).isEqualTo("[{\"rule\":3}]");
    }

    @Test
    @DisplayName("TC-VARJSON-002 단계 설정 치환도 JSON 이고, 참조 하나뿐인 값은 객체 그대로다")
    void resolveMapAndResolveObject() {
        StepContext ctx = context();
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("prompt", "라벨: {{input.labels}}");
        config.put("nested", Map.of("x", "{{input.labels}}"));

        Map<String, Object> resolved = ctx.resolveMap(config);

        assertThat(resolved.get("prompt")).isEqualTo("라벨: [\"가\",\"나\"]");
        assertThat(((Map<?, ?>) resolved.get("nested")).get("x")).isEqualTo("[\"가\",\"나\"]");
        assertThat(ctx.resolveObject("{{input.case}}")).isEqualTo(caseData());
    }
}
