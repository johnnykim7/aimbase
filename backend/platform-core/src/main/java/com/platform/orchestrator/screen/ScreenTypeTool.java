package com.platform.orchestrator.screen;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ScreenTypeTool extends ScreenTool {

    public ScreenTypeTool(ScreenActionRelay relay) {
        super(relay, ScreenTools.TYPE, ScreenActionRelay.TYPE, false);
    }

    @Override
    String description() {
        return "Fill an input or textarea on the user's screen by ref, replacing its value; an empty text clears it. "
                + "For a select (combobox), choose the option whose visible text equals text. Set submit=true to "
                + "press Enter after typing. Returns the screen state after.";
    }

    @Override
    Map<String, Object> properties() {
        return Map.of(
                "ref", ref("ref of the input, textarea or select from the latest screen state"),
                "text", Map.of("type", "string", "description", "value to enter, or the option text to choose"),
                "submit", Map.of("type", "boolean", "description", "true to press Enter after typing"));
    }

    @Override
    List<String> required() {
        return List.of("ref", "text");
    }
}
