package com.platform.orchestrator;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.llm.model.UnifiedMessage;
import com.platform.service.PromptTemplateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * CR-202 BIZ-305: 붙이는 앱이 대화 요청 screen_context 에 실은 화면 맥락을 이번 질문 앞 시스템 메시지로 바꾼다.
 *
 * <p>data 는 사용자가 쓰거나 옮겨 붙인 글이라 그 안의 문장이 지시로 읽히지 않게 울타리로 감싼 참고 자료 구획에 따로 둔다.
 * 나머지 칸은 붙이는 앱이 정한 화면 지시다. 위젯이 시스템 메시지로 보내던 자리(마지막 사용자 메시지 바로 앞)에 일반 시스템
 * 메시지로 넣어, 이번 질문 몫 표시와 대화 기록은 요청에 실려 온 시스템 메시지와 같게 흐른다.
 */
@Component
public class ScreenContextMessages {

    private static final Logger log = LoggerFactory.getLogger(ScreenContextMessages.class);

    static final String CONTEXT_TEMPLATE_KEY = "widget.screen-context";
    static final String DATA_TEMPLATE_KEY = "widget.screen-data";
    static final String DATA_FIELD = "data";

    private static final ObjectMapper JSON = new ObjectMapper();

    private final PromptTemplateService templates;

    public ScreenContextMessages(PromptTemplateService templates) {
        this.templates = templates;
    }

    /** 화면 맥락 구획을 넣은 새 목록. 넣을 것이 없거나 사용자 메시지가 없으면 받은 목록을 그대로 돌려준다. */
    public List<UnifiedMessage> attach(List<UnifiedMessage> messages, Map<String, Object> screenContext) {
        List<UnifiedMessage> blocks = blocks(screenContext);
        if (blocks.isEmpty()) return messages;
        int lastUser = -1;
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).role() == UnifiedMessage.Role.USER) {
                lastUser = i;
                break;
            }
        }
        if (lastUser < 0) return messages;
        List<UnifiedMessage> out = new ArrayList<>(messages);
        out.addAll(lastUser, blocks);
        return out;
    }

    List<UnifiedMessage> blocks(Map<String, Object> screenContext) {
        if (screenContext == null || screenContext.isEmpty()) return List.of();
        Map<String, Object> rest = new LinkedHashMap<>(screenContext);
        Object data = rest.remove(DATA_FIELD);
        List<UnifiedMessage> out = new ArrayList<>(2);
        if (!rest.isEmpty()) {
            String text = render(CONTEXT_TEMPLATE_KEY, "context", toJson(rest));
            if (text != null) out.add(UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, text));
        }
        if (!isEmpty(data)) {
            // < 를 JSON 이스케이프로 바꾸면 자료 안에 </screen_data> 가 있어도 울타리를 닫지 못한다. JSON 값으로는 같은 글이다
            String text = render(DATA_TEMPLATE_KEY, "data", toJson(data).replace("<", "\\u003c"));
            if (text != null) out.add(UnifiedMessage.ofText(UnifiedMessage.Role.SYSTEM, text));
        }
        return out;
    }

    private String render(String key, String variable, String value) {
        String text = templates.render(key, Map.of(variable, value));
        if (text == null || text.isBlank()) {
            log.error("Prompt template {} is missing in DB and prompts/; screen context block dropped", key);
            return null;
        }
        return text.strip();
    }

    private static boolean isEmpty(Object value) {
        if (value == null) return true;
        if (value instanceof CharSequence s) return s.toString().isBlank();
        if (value instanceof Map<?, ?> m) return m.isEmpty();
        if (value instanceof Collection<?> c) return c.isEmpty();
        return false;
    }

    private static String toJson(Object value) {
        try {
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(value);
        } catch (JsonProcessingException e) {
            // 요청 본문에서 읽은 Map, List, 글, 숫자라 다시 쓰지 못할 일은 없다
            throw new IllegalStateException("screen_context is not serializable", e);
        }
    }
}
