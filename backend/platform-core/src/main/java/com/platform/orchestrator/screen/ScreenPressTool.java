package com.platform.orchestrator.screen;

import com.platform.tool.ToolContext;
import com.platform.tool.ValidationResult;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ScreenPressTool extends ScreenTool {

    public ScreenPressTool(ScreenActionRelay relay) {
        super(relay, ScreenTools.PRESS, ScreenActionRelay.PRESS, false);
    }

    @Override
    String description() {
        return "Press a key on an element of the user's screen by ref, or on the focused element when ref is omitted. "
                + "Use Escape to close a dialog. Returns the screen state after.";
    }

    @Override
    Map<String, Object> properties() {
        return Map.of(
                "key", Map.of("type", "string", "enum", ScreenTools.KEYS, "description", "key to press"),
                "ref", ref("ref of the element from the latest screen state; omit for the focused element"));
    }

    @Override
    List<String> required() {
        return List.of("key");
    }

    @Override
    public ValidationResult validateInput(Map<String, Object> input, ToolContext ctx) {
        ValidationResult base = super.validateInput(input, ctx);
        if (!base.valid()) return base;
        if (!ScreenTools.KEYS.contains(input.get("key"))) {
            return ValidationResult.fail("key 는 " + String.join(", ", ScreenTools.KEYS) + " 중 하나입니다");
        }
        return ValidationResult.OK;
    }
}
