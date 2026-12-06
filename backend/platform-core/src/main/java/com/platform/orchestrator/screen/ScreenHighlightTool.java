package com.platform.orchestrator.screen;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ScreenHighlightTool extends ScreenTool {

    public ScreenHighlightTool(ScreenActionRelay relay) {
        super(relay, ScreenTools.HIGHLIGHT, ScreenActionRelay.HIGHLIGHT, true);
    }

    @Override
    String description() {
        return "Point at an element on the user's screen with an outline and a short message bubble, without operating it. "
                + "Use it to show the user where something is or what to do next, and when the user should do the "
                + "final step themselves. Returns shown.";
    }

    @Override
    Map<String, Object> properties() {
        return Map.of(
                "ref", ref("ref of the element from the latest screen state"),
                "message", Map.of("type", "string",
                        "description", "short guidance shown in the bubble, in the user's language"));
    }

    @Override
    List<String> required() {
        return List.of("ref", "message");
    }
}
