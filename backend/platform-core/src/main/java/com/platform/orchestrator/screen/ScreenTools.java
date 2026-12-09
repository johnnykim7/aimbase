package com.platform.orchestrator.screen;

import java.util.List;

/** CR-230 화면 조작 도구 이름. 화면 조작을 켠 위젯 대화에만 붙는다(3.3). */
public final class ScreenTools {

    public static final String READ = "screen_read";
    public static final String CLICK = "screen_click";
    public static final String TYPE = "screen_type";
    public static final String PRESS = "screen_press";
    public static final String HIGHLIGHT = "screen_highlight";

    public static final List<String> NAMES = List.of(READ, CLICK, TYPE, PRESS, HIGHLIGHT);

    /** 위젯이 누를 수 있는 키. 그 밖의 키는 위젯에 보내지 않는다. */
    public static final List<String> KEYS = List.of("Enter", "Escape", "Tab", "ArrowUp", "ArrowDown");

    private ScreenTools() {}
}
