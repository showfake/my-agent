package com.myagent.myagent.settings;

import java.util.List;

public record SettingsQuestion(
        String prompt,
        List<SettingsOption> options,
        boolean customInputAllowed,
        String customInputPrompt) {
    public SettingsQuestion {
        options = options == null ? List.of() : List.copyOf(options);
        prompt = prompt == null ? "" : prompt.trim();
        customInputPrompt = customInputPrompt == null ? "" : customInputPrompt.trim();
    }
}
