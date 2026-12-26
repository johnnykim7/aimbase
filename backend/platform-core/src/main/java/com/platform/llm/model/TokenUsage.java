package com.platform.llm.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * LLM 호출 토큰 사용량.
 * Anthropic prompt cache 필드 + Extended Thinking 토큰 포함.
 */
public record TokenUsage(
        int inputTokens,
        int outputTokens,
        int cacheCreationInputTokens,   // 캐시 쓰기 (1.25x 과금)
        int cacheReadInputTokens,        // 캐시 읽기 (0.1x 과금)
        int thinkingInputTokens,         // CR-030: Extended Thinking 입력 토큰
        int thinkingOutputTokens         // CR-030: Extended Thinking 출력 토큰
) {

    /** 캐시 미사용 생성자 (하위 호환) */
    public TokenUsage(int inputTokens, int outputTokens) {
        this(inputTokens, outputTokens, 0, 0, 0, 0);
    }

    /** 캐시 포함, thinking 미사용 생성자 (하위 호환) */
    public TokenUsage(int inputTokens, int outputTokens,
                      int cacheCreationInputTokens, int cacheReadInputTokens) {
        this(inputTokens, outputTokens, cacheCreationInputTokens, cacheReadInputTokens, 0, 0);
    }

    public TokenUsage plus(TokenUsage other) {
        if (other == null) return this;
        return new TokenUsage(
                inputTokens + other.inputTokens,
                outputTokens + other.outputTokens,
                cacheCreationInputTokens + other.cacheCreationInputTokens,
                cacheReadInputTokens + other.cacheReadInputTokens,
                thinkingInputTokens + other.thinkingInputTokens,
                thinkingOutputTokens + other.thinkingOutputTokens);
    }

    /** 응답, 실행기 전달, 단계 결과가 함께 쓰는 항목(BIZ-400). 캐시 항목은 0 이면 싣지 않는다. */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("input_tokens", inputTokens);
        map.put("output_tokens", outputTokens);
        if (cacheCreationInputTokens > 0) map.put("cache_creation_input_tokens", cacheCreationInputTokens);
        if (cacheReadInputTokens > 0) map.put("cache_read_input_tokens", cacheReadInputTokens);
        return map;
    }

    /** 새 입력, 캐시 쓰기, 캐시 읽기를 더한 입력 토큰 합(BIZ-400) */
    public int totalInputTokens() {
        return inputTokens + cacheCreationInputTokens + cacheReadInputTokens;
    }

    public int total() {
        return inputTokens + outputTokens;
    }

    /** 실제 청구 대상 input 토큰 수 (캐시 읽기 제외) */
    public int billableInputTokens() {
        return inputTokens + cacheCreationInputTokens;
    }
}
