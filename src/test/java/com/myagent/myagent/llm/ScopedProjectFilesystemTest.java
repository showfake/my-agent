package com.myagent.myagent.llm;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.harness.agent.IsolationScope;
import io.agentscope.harness.agent.filesystem.AbstractFilesystem;
import io.agentscope.harness.agent.filesystem.spec.LocalFilesystemSpec;
import io.agentscope.harness.agent.tool.FilesystemTool;
import io.agentscope.harness.agent.workspace.LocalFsMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScopedProjectFilesystemTest {
    @TempDir
    Path tempDir;

    @Test
    void writesAndEditsRealProjectButKeepsMetadataInWorkspace() throws Exception {
        Path project = Files.createDirectories(tempDir.resolve("project"));
        Path workspace = Files.createDirectories(tempDir.resolve("workspace"));
        Files.writeString(project.resolve("Existing.java"), "class Existing {}\n");
        FilesystemTool tools = tools(project, workspace);

        String created = tools.writeFile(context(), "src/New.java", "class New {}\n");
        String edited = tools.editFile(
                context(), "Existing.java", "Existing", "Updated", false);
        String memory = tools.writeFile(context(), "MEMORY.md", "notes\n");

        assertTrue(created.startsWith("Written to"));
        assertTrue(Files.exists(project.resolve("src/New.java")));
        assertTrue(edited.startsWith("Edited"));
        assertTrue(Files.readString(project.resolve("Existing.java")).contains("Updated"));
        assertTrue(memory.startsWith("Written to"));
        assertTrue(Files.exists(workspace.resolve("MEMORY.md")));
        assertFalse(Files.exists(project.resolve("MEMORY.md")));
    }

    @Test
    void rejectsTraversalExternalAbsolutePathsAndSymlinks() throws Exception {
        Path project = Files.createDirectories(tempDir.resolve("project"));
        Path workspace = Files.createDirectories(tempDir.resolve("workspace"));
        Path outside = Files.writeString(tempDir.resolve("outside.txt"), "secret");
        Files.createSymbolicLink(project.resolve("escape.txt"), outside);
        FilesystemTool tools = tools(project, workspace);

        assertTrue(tools.readFile(context(), "../outside.txt", 0, 10).startsWith("Error:"));
        assertTrue(tools.readFile(context(), outside.toString(), 0, 10).startsWith("Error:"));
        assertTrue(tools.readFile(context(), "escape.txt", 0, 10).startsWith("Error:"));
        assertTrue(tools.writeFile(context(), "../created.txt", "bad").startsWith("Error:"));
        assertFalse(Files.exists(tempDir.resolve("created.txt")));
    }

    @Test
    void rejectsBinaryAndOversizedTextReads() throws Exception {
        Path project = Files.createDirectories(tempDir.resolve("project"));
        Path workspace = Files.createDirectories(tempDir.resolve("workspace"));
        Files.write(project.resolve("image.bin"), new byte[]{1, 0, 2, 3});
        byte[] lateInvalidUtf8 = new byte[16 * 1024];
        java.util.Arrays.fill(lateInvalidUtf8, (byte) 'a');
        lateInvalidUtf8[12 * 1024] = (byte) 0xC3;
        lateInvalidUtf8[12 * 1024 + 1] = (byte) 0x28;
        Files.write(project.resolve("late-invalid.txt"), lateInvalidUtf8);
        Files.writeString(project.resolve("large.txt"), "x".repeat(1024 * 1024 + 1));
        FilesystemTool tools = tools(project, workspace);

        assertTrue(tools.readFile(context(), "image.bin", 0, 10).startsWith("Error:"));
        assertTrue(tools.readFile(context(), "late-invalid.txt", 0, 10).startsWith("Error:"));
        assertTrue(tools.readFile(context(), "large.txt", 0, 10).startsWith("Error:"));
    }

    private FilesystemTool tools(Path project, Path workspace) {
        LocalFilesystemSpec spec = new LocalFilesystemSpec()
                .project(project)
                .projectWritable(true)
                .mode(LocalFsMode.ROOTED)
                .isolationScope(IsolationScope.AGENT)
                .inheritEnv(false);
        AbstractFilesystem filesystem = new ScopedProjectFilesystem(
                spec.toFilesystem(workspace, IsolationScope.AGENT.toNamespaceFactory()),
                project,
                workspace);
        return new FilesystemTool(filesystem);
    }

    private RuntimeContext context() {
        return RuntimeContext.builder().userId("desktop-user").sessionId("test").build();
    }
}
