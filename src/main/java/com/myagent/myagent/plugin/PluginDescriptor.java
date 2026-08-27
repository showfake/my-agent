package com.myagent.myagent.plugin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public record PluginDescriptor(
        String id,
        String name,
        String version,
        String apiVersion,
        String description,
        String mainClass,
        PluginEntry entry,
        List<String> capabilities,
        PluginPermissions permissions,
        AgentScopePluginConfig agentScope,
        boolean enabled) {
    private static final Pattern ID_PATTERN = Pattern.compile("[a-z][a-z0-9-]{2,63}");
    private static final String SUPPORTED_API_VERSION = "1";

    public PluginDescriptor {
        entry = entry == null ? PluginEntry.of(mainClass == null || mainClass.isBlank()
                ? PluginEntry.TYPE_SKILL : PluginEntry.TYPE_JAVA) : entry;
        capabilities = capabilities == null ? List.of() : List.copyOf(capabilities);
        permissions = permissions == null ? PluginPermissions.none() : permissions;
        agentScope = agentScope == null ? AgentScopePluginConfig.defaults() : agentScope;
    }

    public static PluginDescriptor read(Path manifestFile, ObjectMapper objectMapper) throws IOException {
        JsonNode root = objectMapper.readTree(manifestFile.toFile());
        PluginDescriptor descriptor = new PluginDescriptor(
                text(root, "id"),
                text(root, "name"),
                text(root, "version"),
                textOrDefault(root, "apiVersion", SUPPORTED_API_VERSION),
                textOrDefault(root, "description", ""),
                textOrDefault(root, "mainClass", ""),
                readEntry(root.get("entry")),
                readStringList(root.get("capabilities")),
                readPermissions(root.get("permissions")),
                readAgentScope(root.get("agentscope")),
                booleanOrDefault(root, "enabled", true));
        descriptor.validate();
        return descriptor;
    }

    public void validate() {
        require(id, "id");
        require(name, "name");
        require(version, "version");
        if (!ID_PATTERN.matcher(id).matches()) {
            throw new PluginValidationException("Plugin id must match " + ID_PATTERN.pattern() + ": " + id);
        }
        if (!SUPPORTED_API_VERSION.equals(apiVersion)) {
            throw new PluginValidationException("Unsupported plugin apiVersion " + apiVersion + " for " + id);
        }
        if (PluginEntry.TYPE_JAVA.equals(entry.type()) && (mainClass == null || mainClass.isBlank())) {
            throw new PluginValidationException("Java plugin requires mainClass: " + id);
        }
        if (!List.of(PluginEntry.TYPE_JAVA, PluginEntry.TYPE_SKILL, PluginEntry.TYPE_MCP).contains(entry.type())) {
            throw new PluginValidationException("Unsupported plugin entry type " + entry.type() + " for " + id);
        }
    }

    public boolean hasCapability(String capability) {
        return capabilities.stream().anyMatch(item -> item.equalsIgnoreCase(capability));
    }

    private static PluginEntry readEntry(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        return PluginEntry.of(textOrDefault(node, "type", PluginEntry.TYPE_SKILL));
    }

    private static PluginPermissions readPermissions(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return PluginPermissions.none();
        }
        return new PluginPermissions(
                readStringList(node.get("network")),
                readStringList(node.get("filesystem")),
                booleanOrDefault(node, "shell", false),
                booleanOrDefault(node, "mcp", false),
                booleanOrDefault(node, "ui", false));
    }

    private static AgentScopePluginConfig readAgentScope(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return AgentScopePluginConfig.defaults();
        }
        return new AgentScopePluginConfig(
                textOrDefault(node, "skillsDir", "skills"),
                readStringList(node.get("toolGroups")),
                booleanOrDefault(node, "defaultEnabled", true));
    }

    private static List<String> readStringList(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        if (node.isArray()) {
            for (JsonNode item : node) {
                if (item.isTextual() && !item.asText().isBlank()) {
                    values.add(item.asText().trim());
                }
            }
        } else if (node.isTextual() && !node.asText().isBlank()) {
            values.add(node.asText().trim());
        }
        return values;
    }

    private static String text(JsonNode node, String field) {
        String value = textOrDefault(node, field, "");
        require(value, field);
        return value;
    }

    private static String textOrDefault(JsonNode node, String field, String defaultValue) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isMissingNode() || value.isNull()) {
            return defaultValue;
        }
        return value.asText(defaultValue).trim();
    }

    private static boolean booleanOrDefault(JsonNode node, String field, boolean defaultValue) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isMissingNode() || value.isNull()) {
            return defaultValue;
        }
        return value.asBoolean(defaultValue);
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new PluginValidationException("Plugin manifest requires non-blank " + field);
        }
    }
}
