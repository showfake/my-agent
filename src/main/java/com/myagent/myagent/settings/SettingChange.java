package com.myagent.myagent.settings;

public record SettingChange(
        String settingKey,
        String currentValue,
        String proposedValue,
        String displayCurrentValue,
        String displayProposedValue,
        boolean requiresRestart,
        boolean sensitive) {
}
