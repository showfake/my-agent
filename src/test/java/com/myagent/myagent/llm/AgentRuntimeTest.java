package com.myagent.myagent.llm;

import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.config.JvmMemoryProfile;
import com.myagent.myagent.config.UiTheme;
import com.myagent.myagent.i18n.AppLanguage;
import com.myagent.myagent.plugin.PluginRegistry;
import com.myagent.myagent.plugin.PluginManager;
import io.agentscope.core.message.AssistantMessage;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.subagent.SubAgentTool;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.IsolationScope;
import io.agentscope.harness.agent.filesystem.AbstractFilesystem;
import io.agentscope.harness.agent.filesystem.spec.LocalFilesystemSpec;
import io.agentscope.harness.agent.memory.compaction.ConversationCompactor;
import io.agentscope.harness.agent.workspace.LocalFsMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import reactor.core.publisher.Flux;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgentRuntimeTest {
    @TempDir
    Path tempDir;

    @Test
    void emptyRegistryUsesDirectModelPipeline() {
        AgentRuntime runtime = new AgentRuntime(new PluginRegistry());

        assertFalse(runtime.usesPluginPipeline());
    }

    @Test
    void generationOptionsUseConfiguredOutputLimit() {
        AgentRuntime runtime = new AgentRuntime(new PluginRegistry());
        AppSettings settings = new AppSettings(
                "https://api.openai.com/v1",
                "sk-test",
                "gpt-test",
                AppLanguage.EN_US,
                UiTheme.LIGHT,
                JvmMemoryProfile.MEDIUM,
                32_000,
                1_024);

        assertEquals(1_024, runtime.buildGenerateOptions(settings).getMaxTokens());
    }

    @Test
    void compactionReadsConfiguredContextLimitAndKeepsRecentMessages() {
        AgentRuntime runtime = new AgentRuntime(new PluginRegistry());
        AppSettings settings = new AppSettings(
                "https://api.openai.com/v1",
                "sk-test",
                "gpt-test",
                AppLanguage.EN_US,
                UiTheme.LIGHT,
                JvmMemoryProfile.MEDIUM,
                100,
                20);
        Model summaryModel = new FixedResponseModel("## SESSION INTENT\nKeep helping with the current task.");
        List<Msg> messages = List.of(
                new UserMessage("A".repeat(180)),
                new AssistantMessage("B".repeat(100)),
                new UserMessage("latest user request"));

        List<Msg> compacted = runtime.compactConversation(settings, summaryModel, messages).block();

        assertEquals(2, compacted.size());
        assertEquals(ConversationCompactor.SUMMARY_MSG_NAME, compacted.getFirst().getName());
        assertEquals("latest user request", compacted.getLast().getTextContent());
    }

    @Test
    void compactionFailureKeepsOriginalConversation() {
        AgentRuntime runtime = new AgentRuntime(new PluginRegistry());
        AppSettings settings = new AppSettings(
                "https://api.openai.com/v1", "sk-test", "gpt-test",
                AppLanguage.EN_US, UiTheme.LIGHT, JvmMemoryProfile.MEDIUM, 100, 20);
        List<Msg> messages = List.of(
                new UserMessage("A".repeat(180)),
                new AssistantMessage("B".repeat(100)),
                new UserMessage("latest user request"));

        List<Msg> result = runtime.compactConversation(settings, new FailingModel(), messages).block();

        assertEquals(messages, result);
    }

    @Test
    void loadedSkillPluginEnablesPluginPipeline() throws Exception {
        Path pluginDir = tempDir.resolve("community").resolve("skill-plugin");
        Files.createDirectories(pluginDir.resolve("skills"));
        Files.writeString(pluginDir.resolve("plugin.json"), """
                {
                  "id": "skill-plugin",
                  "name": "Skill Plugin",
                  "version": "1.0.0",
                  "apiVersion": "1",
                  "entry": { "type": "skill" },
                  "capabilities": ["skill"]
                }
                """);
        Files.writeString(pluginDir.resolve("skills").resolve("skill.md"), """
                ---
                name: skill-plugin
                description: Test skill.
                ---

                Test skill.
                """);
        PluginRegistry registry = new PluginRegistry();
        new PluginManager(tempDir, registry).loadAll();

        AgentRuntime runtime = new AgentRuntime(registry);

        assertTrue(runtime.usesPluginPipeline());
    }

    @Test
    void harnessRuntimeRegistersFileToolsButNotShellOrBackgroundSubagents() throws Exception {
        Path project = Files.createDirectories(tempDir.resolve("project"));
        Path workspace = Files.createDirectories(tempDir.resolve("workspace"));
        AbstractFilesystem filesystem = guardedFilesystem(project, workspace);
        AgentRuntime runtime = new AgentRuntime(new PluginRegistry());
        AppSettings settings = settings();

        try (HarnessAgent agent = runtime.buildHarnessAgent(
                new FixedResponseModel("ok"),
                new Toolkit(),
                filesystem,
                workspace,
                project,
                false,
                runtime.buildGenerateOptions(settings),
                settings.maxContextTokens())) {
            assertTrue(agent.getToolkit().getToolNames().containsAll(List.of(
                    "read_file", "write_file", "edit_file", "grep_files", "glob_files", "list_files")));
            assertFalse(agent.getToolkit().getToolNames().contains("execute"));
            assertFalse(agent.getToolkit().getToolNames().contains("agent_spawn"));
            assertFalse(agent.getToolkit().getToolNames().contains("task_output"));
        }
    }

    @Test
    void interactionIntentClassifierUsesRecentConversationContext() {
        AgentRuntime runtime = new AgentRuntime(new PluginRegistry());
        List<Msg> classifierMessages = runtime.buildInteractionIntentMessages(List.of(
                new UserMessage("修改设置"),
                new AssistantMessage("请告诉我您想修改哪个设置。"),
                new UserMessage("主题有吗？")));

        assertEquals(2, classifierMessages.size());
        assertEquals(MsgRole.SYSTEM, classifierMessages.getFirst().getRole());
        assertEquals(MsgRole.USER, classifierMessages.getLast().getRole());
        assertTrue(classifierMessages.getLast().getTextContent().contains("修改设置"));
        assertTrue(classifierMessages.getLast().getTextContent().contains("主题有吗？"));
        assertTrue(classifierMessages.getFirst().getTextContent().contains("RECENT_CONVERSATION_DELETE"));
    }

    @Test
    void reviewAgentToolExposesStableSchemaAndNoBackgroundInterface() throws Exception {
        Path project = Files.createDirectories(tempDir.resolve("review-project"));
        Path workspace = Files.createDirectories(tempDir.resolve("review-workspace"));
        AgentRuntime runtime = new AgentRuntime(new PluginRegistry());

        SubAgentTool tool = runtime.buildReviewAgentTool(
                new FixedResponseModel("reviewed"), guardedFilesystem(project, workspace), settings());

        assertEquals("review_code", tool.getName());
        assertTrue(tool.getParameters().toString().contains("message"));
        assertTrue(tool.getParameters().toString().contains("session_id"));
    }

    private AbstractFilesystem guardedFilesystem(Path project, Path workspace) {
        LocalFilesystemSpec spec = new LocalFilesystemSpec()
                .project(project)
                .projectWritable(true)
                .mode(LocalFsMode.ROOTED)
                .isolationScope(IsolationScope.AGENT)
                .inheritEnv(false);
        return new ScopedProjectFilesystem(
                spec.toFilesystem(workspace, IsolationScope.AGENT.toNamespaceFactory()),
                project,
                workspace);
    }

    private AppSettings settings() {
        return new AppSettings(
                "https://api.openai.com/v1", "sk-test", "gpt-test",
                AppLanguage.EN_US, UiTheme.LIGHT, JvmMemoryProfile.MEDIUM, 32_000, 1_024);
    }

    private record FixedResponseModel(String response) implements Model {
        @Override
        public Flux<ChatResponse> stream(
                List<Msg> messages,
                List<ToolSchema> tools,
                GenerateOptions options) {
            return Flux.just(ChatResponse.builder()
                    .id("summary")
                    .content(List.of(TextBlock.builder().text(response).build()))
                    .build());
        }

        @Override
        public String getModelName() {
            return "summary-test";
        }
    }

    private static final class FailingModel implements Model {
        @Override
        public Flux<ChatResponse> stream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            return Flux.error(new IllegalStateException("summary unavailable"));
        }

        @Override
        public String getModelName() {
            return "failing-summary-test";
        }
    }
}
