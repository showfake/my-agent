package com.myagent.myagent.plugin;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginManagerTest {
    @TempDir
    Path tempDir;

    @Test
    void discoversPluginDirectoriesInDeterministicOrder() throws Exception {
        writeSkillPlugin(tempDir.resolve("community").resolve("zeta"), "zeta-tool", true);
        writeSkillPlugin(tempDir.resolve("builtin"), "builtin-tool", true);
        writeSkillPlugin(tempDir.resolve("community").resolve("alpha"), "alpha-tool", true);

        PluginManager manager = new PluginManager(tempDir, new PluginRegistry());

        List<String> relative = manager.discoverPluginDirectories().stream()
                .map(path -> tempDir.relativize(path).toString().replace('\\', '/'))
                .toList();

        assertEquals(List.of("builtin", "community/alpha", "community/zeta"), relative);
    }

    @Test
    void loadsSkillOnlyPlugin() throws Exception {
        writeSkillPlugin(tempDir.resolve("community").resolve("hello-skill"), "hello-skill", true);
        try (PluginRegistry registry = new PluginRegistry()) {

            new PluginManager(tempDir, registry).loadAll();

            assertEquals(1, registry.loadedPlugins().size());
            assertEquals(1, registry.skillRepositories().size());
            assertTrue(registry.hasAgentExtensions());
        }
    }

    @Test
    void skipsDuplicateIdsAndDisabledPlugins() throws Exception {
        writeSkillPlugin(tempDir.resolve("community").resolve("first"), "same-id", true);
        writeSkillPlugin(tempDir.resolve("community").resolve("second"), "same-id", true);
        writeSkillPlugin(tempDir.resolve("community").resolve("disabled"), "off-plugin", false);
        try (PluginRegistry registry = new PluginRegistry()) {

            new PluginManager(tempDir, registry).loadAll();

            assertEquals(1, registry.loadedPlugins().size());
            assertEquals(2, registry.loadIssues().size());
        }
    }

    @Test
    void loadsJavaPluginAndRegistersTool() throws Exception {
        Path pluginDir = tempDir.resolve("community").resolve("java-tool");
        Files.createDirectories(pluginDir);
        Files.writeString(pluginDir.resolve("plugin.json"), """
                {
                  "id": "java-tool",
                  "name": "Java Tool",
                  "version": "1.0.0",
                  "apiVersion": "1",
                  "mainClass": "com.example.JavaToolPlugin",
                  "entry": { "type": "java" },
                  "capabilities": ["tool"],
                  "permissions": {}
                }
                """);
        buildPluginJar(pluginDir);
        try (PluginRegistry registry = new PluginRegistry()) {

            new PluginManager(tempDir, registry).loadAll();

            assertEquals(1, registry.loadedPlugins().size());
            assertNotNull(registry.loadedPlugins().getFirst().instance());
            assertTrue(registry.toolkit().getToolNames().contains("hello_plugin_tool"));
            assertTrue(registry.hasAgentExtensions());
        }
    }

    private void writeSkillPlugin(Path pluginDir, String id, boolean enabled) throws IOException {
        Files.createDirectories(pluginDir.resolve("skills"));
        Files.writeString(pluginDir.resolve("plugin.json"), """
                {
                  "id": "%s",
                  "name": "%s",
                  "version": "1.0.0",
                  "apiVersion": "1",
                  "entry": { "type": "skill" },
                  "capabilities": ["skill"],
                  "enabled": %s
                }
                """.formatted(id, id, enabled));
        Files.writeString(pluginDir.resolve("skills").resolve("skill.md"), """
                ---
                name: %s
                description: Test skill.
                ---

                Test skill content.
                """.formatted(id));
    }

    private void buildPluginJar(Path pluginDir) throws Exception {
        Path srcDir = pluginDir.resolve("src");
        Path classesDir = pluginDir.resolve("classes");
        Path sourceFile = srcDir.resolve("com").resolve("example").resolve("JavaToolPlugin.java");
        Files.createDirectories(sourceFile.getParent());
        Files.createDirectories(classesDir);
        Files.writeString(sourceFile, """
                package com.example;

                import com.myagent.myagent.plugin.MyAgentPlugin;
                import com.myagent.myagent.plugin.PluginContext;
                import com.myagent.myagent.plugin.PluginDescriptor;
                import io.agentscope.core.tool.Tool;

                public class JavaToolPlugin implements MyAgentPlugin {
                    public PluginDescriptor descriptor() {
                        return null;
                    }

                    public void initialize(PluginContext context) {
                        context.registerTool(new Tools());
                    }

                    public static class Tools {
                        @Tool(name = "hello_plugin_tool", description = "Return hello from a plugin.")
                        public String hello() {
                            return "hello";
                        }
                    }
                }
                """);

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler);
        int exitCode = compiler.run(
                null,
                null,
                null,
                "-classpath",
                System.getProperty("java.class.path"),
                "-d",
                classesDir.toString(),
                sourceFile.toString());
        assertEquals(0, exitCode);

        Path jar = pluginDir.resolve("plugin.jar");
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar));
             var files = Files.walk(classesDir)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String entryName = classesDir.relativize(file).toString().replace('\\', '/');
                output.putNextEntry(new JarEntry(entryName));
                Files.copy(file, output);
                output.closeEntry();
            }
        }
    }
}
