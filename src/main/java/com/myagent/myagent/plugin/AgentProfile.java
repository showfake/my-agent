package com.myagent.myagent.plugin;

public record AgentProfile(
        String id,
        String name,
        String description,
        String systemPrompt,
        String modelId) {
}
