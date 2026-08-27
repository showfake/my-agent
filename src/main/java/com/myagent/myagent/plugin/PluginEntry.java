package com.myagent.myagent.plugin;

public record PluginEntry(String type) {
    public static final String TYPE_JAVA = "java";
    public static final String TYPE_SKILL = "skill";
    public static final String TYPE_MCP = "mcp";

    public static PluginEntry of(String type) {
        String normalized = type == null || type.isBlank() ? TYPE_SKILL : type.trim().toLowerCase();
        return new PluginEntry(normalized);
    }
}
