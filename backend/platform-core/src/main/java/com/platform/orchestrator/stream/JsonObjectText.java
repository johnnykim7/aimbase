package com.platform.orchestrator.stream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.Set;

/**
 * CR-260 BIZ-391: 답 글 조각에서 첫 JSON 객체의 글만 고른다.
 *
 * <p>모델은 객체 앞뒤에 설명이나 코드 블록 표시를 붙이기도 하고, 설명 속에 중괄호를 쓰기도 한다. 그래서
 * 여는 중괄호 다음의 첫 칸 이름이 스키마에 있을 때만 답으로 본다. 확인되기 전의 글은 쥐고 있다가 확인되면 한 번에 준다.
 * 스키마에 {@code properties} 가 없으면 첫 중괄호부터 답이다.
 */
public final class JsonObjectText {

    private enum State { SEARCHING, BEFORE_NAME, IN_NAME, AFTER_NAME, IN_OBJECT, COMPLETE }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Set<?> names;
    private final StringBuilder candidate = new StringBuilder();
    private final StringBuilder object = new StringBuilder();
    private State state = State.SEARCHING;
    private int nameStart;
    private int depth;
    private boolean inString;
    private boolean escaped;

    public JsonObjectText(Map<String, Object> schema) {
        this.names = schema.get("properties") instanceof Map<?, ?> p ? p.keySet() : Set.of();
    }

    /** 조각을 넣고, 그 조각으로 새로 내보낼 객체 글을 돌려준다. 없으면 빈 글자. */
    public String accept(String text) {
        if (text == null || text.isEmpty()) return "";
        int before = object.length();
        for (int i = 0; i < text.length() && state != State.COMPLETE; i++) {
            read(text.charAt(i));
        }
        return object.substring(before);
    }

    public boolean started() {
        return !object.isEmpty();
    }

    public boolean complete() {
        return state == State.COMPLETE;
    }

    /** 지금까지 내보낸 객체 글. */
    public String text() {
        return object.toString();
    }

    private void read(char c) {
        switch (state) {
            case SEARCHING -> {
                if (c != '{') return;
                candidate.append(c);
                if (names.isEmpty()) confirm();
                else state = State.BEFORE_NAME;
            }
            case BEFORE_NAME -> {
                candidate.append(c);
                if (c == '"') {
                    nameStart = candidate.length();
                    state = State.IN_NAME;
                } else if (!Character.isWhitespace(c)) {
                    reject();
                }
            }
            case IN_NAME -> {
                candidate.append(c);
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') {
                    if (names.contains(name())) state = State.AFTER_NAME;
                    else reject();
                } else if (c == '\n') {
                    reject();
                }
            }
            case AFTER_NAME -> {
                candidate.append(c);
                if (c == ':') confirm();
                else if (!Character.isWhitespace(c)) reject();
            }
            case IN_OBJECT -> {
                object.append(c);
                if (inString) {
                    if (escaped) escaped = false;
                    else if (c == '\\') escaped = true;
                    else if (c == '"') inString = false;
                } else if (c == '"') {
                    inString = true;
                } else if (c == '{') {
                    depth++;
                } else if (c == '}' && --depth == 0) {
                    state = State.COMPLETE;
                }
            }
            case COMPLETE -> { }
        }
    }

    private void confirm() {
        object.append(candidate);
        candidate.setLength(0);
        depth = 1;
        state = State.IN_OBJECT;
    }

    /** 답이 아니었다. 쥐고 있던 글 안에 다른 중괄호가 있을 수 있어 첫 글자를 빼고 다시 읽는다. */
    private void reject() {
        String rest = candidate.substring(1);
        candidate.setLength(0);
        escaped = false;
        state = State.SEARCHING;
        for (int i = 0; i < rest.length(); i++) {
            read(rest.charAt(i));
        }
    }

    private String name() {
        String raw = candidate.substring(nameStart, candidate.length() - 1);
        if (raw.indexOf('\\') < 0) return raw;
        try {
            return MAPPER.readValue('"' + raw + '"', String.class);
        } catch (JsonProcessingException e) {
            return raw;
        }
    }
}
