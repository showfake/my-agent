package com.myagent.myagent.plugin;

import java.util.List;

public record AgentScopePluginConfig(
        String skillsDir,
        List<String> toolGroups,
        boolean defaultEnabled) {
    public AgentScopePluginConfig {
        skillsDir = skillsDir == null || skillsDir.isBlank() ? "skills" : skillsDir.trim();
        toolGroups = toolGroups == null ? List.of() : List.copyOf(toolGroups);
    }

    public static AgentScopePluginConfig defaults() {
        return new AgentScopePluginConfig("skills", List.of(), true);
    }
}
