package com.platform.llm.adapter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.llm.model.ContentBlock;
import com.platform.llm.model.UnifiedMessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * CR-113, CR-260: 답을 JSON 객체 하나로 받기 위해 마지막 질문 끝에 붙이는 지시.
 * CLI 실행기 연결은 {@link ClaudeCliRunnerClient} 가 요청 본문에 붙이고, 스트림에서 스키마를 읽지 않는
 * 그 밖의 연결은 오케스트레이터가 메시지에 붙인다.
 */
public final class SchemaDirective {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SchemaDirective() {}

    static String of(Map<String, Object> responseSchema) {
        String schemaJson;
        try {
            schemaJson = MAPPER.writeValueAsString(responseSchema);
        } catch (JsonProcessingException e) {
            schemaJson = String.valueOf(responseSchema);
        }
        return "\n\n---\nYou MUST respond with ONLY a single valid JSON object that conforms to"
                + " the following JSON Schema. Output raw JSON only \u2014 no markdown code fences, no preamble,"
                + " no explanation, no text before or after the JSON.\nJSON Schema:\n" + schemaJson;
    }

    /** 마지막 질문 끝에 지시를 붙인 사본을 돌려준다. 원래 메시지는 바꾸지 않는다. */
    public static List<UnifiedMessage> appendToLastUser(List<UnifiedMessage> messages, Map<String, Object> responseSchema) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            UnifiedMessage message = messages.get(i);
            if (message.role() != UnifiedMessage.Role.USER) continue;
            List<ContentBlock> content = new ArrayList<>(message.content());
            append(content, of(responseSchema));
            List<UnifiedMessage> out = new ArrayList<>(messages);
            out.set(i, new UnifiedMessage(message.role(), content, message.turnScoped()));
            return out;
        }
        return messages;
    }

    /** 글 블록 하나만 읽는 연결도 있어 마지막 글 블록에 이어 붙인다. */
    private static void append(List<ContentBlock> content, String directive) {
        for (int i = content.size() - 1; i >= 0; i--) {
            if (content.get(i) instanceof ContentBlock.Text t) {
                content.set(i, new ContentBlock.Text((t.text() != null ? t.text() : "") + directive));
                return;
            }
        }
        content.add(new ContentBlock.Text(directive));
    }
}
