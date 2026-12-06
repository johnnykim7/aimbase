package com.platform.orchestrator.screen;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ScreenClickTool extends ScreenTool {

    public ScreenClickTool(ScreenActionRelay relay) {
        super(relay, ScreenTools.CLICK, ScreenActionRelay.CLICK, false);
    }

    @Override
    String description() {
        return "Click an element on the user's screen by ref and return the screen state after the click. "
                + "Set confirm=true before clicking anything that saves, submits, confirms, deletes, sends or cannot "
                + "be undone; the user is asked to approve first. Elements the app marks as needing approval are "
                + "confirmed with the user automatically. If the user rejects, do not reach the same result another way. "
                + "After saving or submitting, tell the user it succeeded only when the notices or the screen show it; "
                + "the app may answer a moment later, so if the returned state shows neither, call screen_read once more.";
    }

    @Override
    Map<String, Object> properties() {
        return Map.of(
                "ref", ref("ref of the element from the latest screen state"),
                "confirm", Map.of("type", "boolean",
                        "description", "true to ask the user before clicking. Use for irreversible actions"),
                "reason", Map.of("type", "string",
                        "description", "one short line shown to the user on the approval card, in the user's language"));
    }

    @Override
    List<String> required() {
        return List.of("ref");
    }
}
