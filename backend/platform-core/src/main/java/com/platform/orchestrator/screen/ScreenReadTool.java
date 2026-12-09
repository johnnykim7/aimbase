package com.platform.orchestrator.screen;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class ScreenReadTool extends ScreenTool {

    public ScreenReadTool(ScreenActionRelay relay) {
        super(relay, ScreenTools.READ, ScreenActionRelay.READ, true);
    }

    @Override
    String description() {
        return "Read the business screen the user has open next to this chat. Returns the url, title, open dialogs, "
                + "notices and the elements the user can operate (buttons, inputs, selects, tabs, links), each with a ref, "
                + "role, label and state. Notices are status and alert messages the app showed since the last screen "
                + "state, such as a 'saved' toast that has already disappeared, plus the ones still shown. "
                + "Call this first, then act on elements by ref. Refs can change when the "
                + "screen changes, so always use refs from the latest screen state; every screen tool returns one.";
    }

    @Override
    Map<String, Object> properties() {
        return Map.of();
    }

    @Override
    List<String> required() {
        return List.of();
    }
}
