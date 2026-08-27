package com.myagent.myagent.settings;

import com.myagent.myagent.config.AppSettings;

import java.util.List;

public record SettingsChangeProposal(
        String summary,
        List<SettingChange> changes) {
    public SettingsChangeProposal {
        summary = summary == null ? "" : summary.trim();
        changes = changes == null ? List.of() : List.copyOf(changes);
    }

    public AppSettings applyTo(AppSettings settings) {
        AppSettings updated = settings;
        for (SettingChange change : changes) {
            updated = AllowedSetting.fromKey(change.settingKey()).apply(updated, change.proposedValue());
        }
        return updated;
    }
}
