package com.myagent.myagent.plugin;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginDescriptorTest {
    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void readsManifestWithDefaults() throws Exception {
        Path manifest = tempDir.resolve("plugin.json");
        Files.writeString(manifest, """
                {
                  "id": "abc-plugin",
                  "name": "ABC Plugin",
                  "version": "1.0.0",
                  "apiVersion": "1"
                }
                """);

        PluginDescriptor descriptor = PluginDescriptor.read(manifest, objectMapper);

        assertEquals("abc-plugin", descriptor.id());
        assertEquals(PluginEntry.TYPE_SKILL, descriptor.entry().type());
        assertEquals("skills", descriptor.agentScope().skillsDir());
        assertTrue(descriptor.agentScope().defaultEnabled());
        assertFalse(descriptor.permissions().shell());
        assertTrue(descriptor.enabled());
    }

    @Test
    void rejectsInvalidId() throws Exception {
        Path manifest = tempDir.resolve("plugin.json");
        Files.writeString(manifest, """
                {
                  "id": "Bad",
                  "name": "Bad",
                  "version": "1.0.0",
                  "apiVersion": "1"
                }
                """);

        assertThrows(PluginValidationException.class, () -> PluginDescriptor.read(manifest, objectMapper));
    }

    @Test
    void readsPermissionDefaultsAndExplicitValues() throws Exception {
        Path manifest = tempDir.resolve("plugin.json");
        Files.writeString(manifest, """
                {
                  "id": "net-plugin",
                  "name": "Network Plugin",
                  "version": "1.0.0",
                  "apiVersion": "1",
                  "permissions": {
                    "network": ["api.example.com"],
                    "filesystem": ["storage"],
                    "shell": true,
                    "mcp": true,
                    "ui": false
                  }
                }
                """);

        PluginDescriptor descriptor = PluginDescriptor.read(manifest, objectMapper);

        assertEquals("api.example.com", descriptor.permissions().network().getFirst());
        assertEquals("storage", descriptor.permissions().filesystem().getFirst());
        assertTrue(descriptor.permissions().shell());
        assertTrue(descriptor.permissions().mcp());
        assertFalse(descriptor.permissions().ui());
    }
}
