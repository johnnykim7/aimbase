package com.platform.llm.adapter;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * CR-213 BIZ-311: Claude 모델마다 받는 요청값이 달라 모델 이름으로 요청 방식을 나눈다.
 *
 * <p>4.6 까지의 모델은 온도, 생각 예산, 도구 강제를 받고, 그 뒤 모델은 셋 다 400 으로 거절하는 것이 있다.
 * 새 모델이 나올 때마다 코드를 고치지 않도록 더 늘지 않는 예전 모델 쪽을 센다.
 */
enum AnthropicRequestProfile {

    /** 온도, 생각 예산(budget_tokens), 도구 강제를 그대로 받는다. */
    LEGACY,
    /** 생각하기를 {@code between_tools} 로 끈다. 빈 값은 생각을 켜고 {@code disabled} 는 거절한다. */
    ADAPTIVE_BETWEEN_TOOLS,
    /** 생각하기를 끌 수 없는 모델이 섞여 있어 {@code effort: low} 로 줄인다. */
    ADAPTIVE_LOW_EFFORT;

    private static final Pattern LEGACY_MODEL = Pattern.compile(
            "claude-3.*|claude-(opus|sonnet|haiku)-4(-[0-6])?(-\\d{8})?");
    private static final String SONNET_5_5 = "claude-sonnet-5-5";

    /** @param modelId 공급자 접두어를 뗀 모델 이름 */
    static AnthropicRequestProfile of(String modelId) {
        if (LEGACY_MODEL.matcher(modelId).matches()) return LEGACY;
        return SONNET_5_5.equals(modelId) ? ADAPTIVE_BETWEEN_TOOLS : ADAPTIVE_LOW_EFFORT;
    }

    boolean legacy() {
        return this == LEGACY;
    }

    /** 요청 본문에 실을 생각하기 설정. 키는 본문 칸 이름이다. */
    Map<String, Object> thinkingBody(boolean thinkingOn) {
        if (thinkingOn) {
            return Map.of("thinking", Map.of("type", "adaptive", "display", "summarized"));
        }
        return this == ADAPTIVE_BETWEEN_TOOLS
                ? Map.of("thinking", Map.of("type", "between_tools"))
                : Map.of("output_config", Map.of("effort", "low"));
    }
}
