package com.myagent.myagent.llm.tools;

import io.agentscope.core.tool.Toolkit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectCheckToolsTest {
    @TempDir
    Path tempDir;

    @Test
    void buildsOnlyStructuredMavenAndGitCommands() throws Exception {
        Files.writeString(tempDir.resolve("pom.xml"), "<project/>\n");
        Files.createDirectory(tempDir.resolve(".git"));
        ProjectCheckTools tools = new ProjectCheckTools(tempDir);

        ProjectCheckTools.CommandSpec test = tools.buildCommand("maven_test", "AgentRuntimeTest");
        ProjectCheckTools.CommandSpec diff = tools.buildCommand("git_diff", "src/main/App.java");
        ProjectCheckTools.CommandSpec log = tools.buildCommand("git_log", "20");

        assertEquals("maven_test", test.action());
        assertTrue(test.command().contains("-Dtest=AgentRuntimeTest"));
        assertEquals("test", test.command().getLast());
        assertEquals("src/main/App.java", diff.command().getLast());
        assertTrue(diff.command().containsAll(
                java.util.List.of("core.fsmonitor=false", "--no-ext-diff", "--no-textconv")));
        assertTrue(log.command().contains("-20"));
    }

    @Test
    void exposesAllowedActionsAsSchemaEnum() throws Exception {
        Files.writeString(tempDir.resolve("pom.xml"), "<project/>\n");
        Files.createDirectory(tempDir.resolve(".git"));
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new ProjectCheckTools(tempDir));

        String schema = toolkit.getTool("run_project_check").getParameters().toString();

        assertTrue(schema.contains("maven_compile"), schema);
        assertTrue(schema.contains("maven_test"));
        assertTrue(schema.contains("maven_package"));
        assertTrue(schema.contains("git_status"));
        assertTrue(schema.contains("git_diff"));
        assertTrue(schema.contains("git_log"));
        assertTrue(schema.contains("git_show"));
    }

    @Test
    void rejectsCommandInjectionAndOutOfProjectTargets() throws Exception {
        Files.writeString(tempDir.resolve("pom.xml"), "<project/>\n");
        Files.createDirectory(tempDir.resolve(".git"));
        ProjectCheckTools tools = new ProjectCheckTools(tempDir);

        assertThrows(IllegalArgumentException.class,
                () -> tools.buildCommand("maven_test", "AgentRuntimeTest;rm"));
        assertThrows(IllegalArgumentException.class,
                () -> tools.buildCommand("git_diff", "../secret.txt"));
        assertThrows(IllegalArgumentException.class,
                () -> tools.buildCommand("git_show", "HEAD;whoami"));
        assertThrows(IllegalArgumentException.class,
                () -> tools.buildCommand("execute", "mvn test"));
    }

    @Test
    void rejectsActionsWhenRequiredProjectMetadataIsMissing() {
        ProjectCheckTools tools = new ProjectCheckTools(tempDir);

        assertThrows(IllegalArgumentException.class,
                () -> tools.buildCommand("maven_compile", ""));
        assertThrows(IllegalArgumentException.class,
                () -> tools.buildCommand("git_status", ""));
    }
}
