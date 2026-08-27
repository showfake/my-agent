package com.myagent.myagent.llm.tools;

import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.config.JvmMemoryProfile;
import com.myagent.myagent.config.UiTheme;
import com.myagent.myagent.i18n.AppLanguage;
import com.myagent.myagent.settings.SettingsChangeProposal;
import com.myagent.myagent.settings.SettingsQuestion;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.ToolCallParam;
import io.agentscope.core.tool.Toolkit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsToolsTest {
    private final AppSettings settings = new AppSettings(
            "https://api.openai.com/v1",
            "sk-current",
            "gpt-current",
            AppLanguage.ZH_CN,
            UiTheme.SYSTEM,
            JvmMemoryProfile.UNLIMITED);

    @Test
    void registersAnnotatedToolsWithGeneratedSchemas() {
        Toolkit toolkit = toolkitWithProposalHandler(proposal -> {
        });

        AgentTool proposalTool = toolkit.getTool("propose_settings_change");
        AgentTool questionTool = toolkit.getTool("ask_settings_question");
        AgentTool inspectTool = toolkit.getTool("inspect_current_settings");

        assertNotNull(proposalTool);
        assertNotNull(questionTool);
        assertNotNull(inspectTool);
        assertTrue(proposalTool.getStrict());
        assertFalse(proposalTool.getParameters().isEmpty());
        assertTrue(questionTool.getStrict());
        assertFalse(questionTool.getParameters().isEmpty());
        assertTrue(inspectTool.getStrict());
    }

    @Test
    void proposalToolCreatesReviewOnlyProposal() {
        AtomicReference<SettingsChangeProposal> captured = new AtomicReference<>();
        Toolkit toolkit = toolkitWithProposalHandler(captured::set);

        ToolResultBlock result = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "summary", "Switch theme",
                "changes", List.of(Map.of(
                        "settingKey", "THEME",
                        "proposedValue", "DARK"))))).block();

        assertTrue(toolText(result).contains("设置变更提案已显示"));
        assertEquals("Switch theme", captured.get().summary());
        assertEquals(UiTheme.SYSTEM, settings.theme());
        assertEquals(UiTheme.DARK, captured.get().applyTo(settings).theme());
    }

    @Test
    void proposalToolAcceptsNaturalJvmMemoryAliases() {
        assertJvmMemoryAlias("低内存", JvmMemoryProfile.SMALL);
        assertJvmMemoryAlias("256M", JvmMemoryProfile.SMALL);
        assertJvmMemoryAlias("标准", JvmMemoryProfile.MEDIUM);
        assertJvmMemoryAlias("均衡", JvmMemoryProfile.MEDIUM);
        assertJvmMemoryAlias("standard", JvmMemoryProfile.MEDIUM);
        assertJvmMemoryAlias("512M", JvmMemoryProfile.MEDIUM);
        assertJvmMemoryAlias("高性能", JvmMemoryProfile.LARGE);
        assertJvmMemoryAlias("1G", JvmMemoryProfile.LARGE);
        assertJvmMemoryAlias("最大", JvmMemoryProfile.UNLIMITED);
    }

    @Test
    void proposalToolAcceptsTokenLimits() {
        AtomicReference<SettingsChangeProposal> captured = new AtomicReference<>();
        Toolkit toolkit = toolkitWithProposalHandler(captured::set);

        ToolResultBlock result = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "changes", List.of(
                        Map.of("settingKey", "MAX_CONTEXT_TOKENS", "proposedValue", "64,000"),
                        Map.of("settingKey", "MAX_OUTPUT_TOKENS", "proposedValue", "2048"))))).block();

        assertTrue(toolText(result).contains("设置变更提案已显示"));
        AppSettings updated = captured.get().applyTo(settings);
        assertEquals(64_000, updated.maxContextTokens());
        assertEquals(2_048, updated.maxOutputTokens());
    }

    @Test
    void proposalToolAcceptsUiFontFamilyName() {
        assertUiFontFamily("Custom Font");
        assertUiFontFamily("Another Font");
    }

    @Test
    void proposalToolAcceptsUiFontSizeWithoutConfusingItWithJvmMemory() {
        AtomicReference<SettingsChangeProposal> captured = new AtomicReference<>();
        Toolkit toolkit = toolkitWithProposalHandler(captured::set);

        ToolResultBlock result = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "changes", List.of(Map.of(
                        "settingKey", "UI_FONT_SIZE",
                        "proposedValue", "16"))))).block();

        assertTrue(toolText(result).contains("设置变更提案已显示"));
        AppSettings updated = captured.get().applyTo(settings);
        assertEquals(16, updated.uiFontSize());
        assertEquals(JvmMemoryProfile.UNLIMITED, updated.jvmMemoryProfile());
    }

    @Test
    void proposalToolRejectsUiFontSizeOutsideVisibleSettingsRange() {
        List<SettingsChangeProposal> captured = new ArrayList<>();
        AtomicReference<String> rejection = new AtomicReference<>();
        SettingsTools tools = new SettingsTools(
                settings,
                captured::add,
                ignored -> {
                },
                new com.myagent.myagent.llm.interaction.UiInteractionPublisher() {
                    @Override
                    public void publish(String toolName, Object interaction, Runnable delivery) {
                        delivery.run();
                    }

                    @Override
                    public void reject(String toolName, String reason) {
                        rejection.set(reason);
                    }
                });
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(tools);

        ToolResultBlock result = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "changes", List.of(Map.of(
                        "settingKey", "UI_FONT_SIZE",
                        "proposedValue", "24"))))).block();

        assertTrue(toolText(result).contains("Error:"));
        assertTrue(captured.isEmpty());
        assertTrue(rejection.get().contains("13-18"));
    }

    @Test
    void instructionsKeepFontSizeBoundToItsOwnSetting() {
        String instructions = SettingsTools.instructions();

        assertTrue(instructions.contains("字体大小"));
        assertTrue(instructions.contains("UI_FONT_SIZE"));
        assertTrue(instructions.contains("不能替换成 JVM_MEMORY_PROFILE"));
        assertTrue(instructions.contains("一句简短问句"));
        assertTrue(instructions.contains("80 个字符"));
    }

    @Test
    void proposalToolRejectsUnknownSettings() {
        List<SettingsChangeProposal> captured = new ArrayList<>();
        Toolkit toolkit = toolkitWithProposalHandler(captured::add);

        ToolResultBlock result = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "changes", List.of(Map.of(
                        "settingKey", "SHELL_COMMAND",
                        "proposedValue", "rm -rf"))))).block();

        assertTrue(toolText(result).contains("Error:"));
        assertTrue(captured.isEmpty());
    }

    @Test
    void questionToolCreatesQuestionCardModel() {
        AtomicReference<SettingsQuestion> captured = new AtomicReference<>();
        Toolkit toolkit = toolkitWithQuestionHandler(captured::set);

        toolkit.getTool("ask_settings_question").callAsync(param(Map.of(
                "prompt", "Which theme?",
                "options", List.of(
                        Map.of("id", "dark", "label", "Dark", "value", "DARK"),
                        Map.of("id", "light", "label", "Light", "value", "LIGHT")),
                "customInputAllowed", true,
                "customInputPrompt", "Describe it"))).block();

        assertEquals("Which theme?", captured.get().prompt());
        assertEquals(2, captured.get().options().size());
        assertTrue(captured.get().customInputAllowed());
    }

    @Test
    void questionToolRejectsLongOrMultiSentencePrompt() {
        Toolkit toolkit = toolkitWithQuestionHandler(ignored -> {
        });

        ToolResultBlock longPrompt = toolkit.getTool("ask_settings_question").callAsync(param(Map.of(
                "prompt", "请告诉我你想修改哪一个设置，并说明修改原因、期望值以及是否需要同时调整其他相关配置项，谢谢。",
                "options", List.of(Map.of("id", "theme", "label", "主题", "value", "THEME")),
                "customInputAllowed", false))).block();
        assertTrue(toolText(longPrompt).contains("Error:"));

        Toolkit secondToolkit = toolkitWithQuestionHandler(ignored -> {
        });
        ToolResultBlock multiSentence = secondToolkit.getTool("ask_settings_question").callAsync(param(Map.of(
                "prompt", "你要修改主题吗？还要修改语言吗？",
                "options", List.of(Map.of("id", "theme", "label", "主题", "value", "THEME")),
                "customInputAllowed", false))).block();
        assertTrue(toolText(multiSentence).contains("Error:"));
    }

    @Test
    void inspectToolReturnsMaskedCurrentSettings() {
        Toolkit toolkit = toolkitWithProposalHandler(proposal -> {
        });

        ToolResultBlock result = toolkit.getTool("inspect_current_settings")
                .callAsync(param(Map.of()))
                .block();

        String text = toolText(result);
        assertTrue(text.contains("baseUrl: https://api.openai.com/v1"));
        assertTrue(text.contains("apiKey: ****rent"));
        assertTrue(text.contains("modelName: gpt-current"));
        assertTrue(text.contains("uiFont: " + AppSettings.DEFAULT_UI_FONT));
        assertTrue(text.contains("uiFontSize: " + AppSettings.DEFAULT_UI_FONT_SIZE));
        assertFalse(text.contains("sk-current"));
    }

    @Test
    void settingsToolsOnlyShowOneUiCardPerTurn() {
        AtomicInteger cardsShown = new AtomicInteger();
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new SettingsTools(settings, ignored -> cardsShown.incrementAndGet(),
                ignored -> cardsShown.incrementAndGet()));

        ToolResultBlock firstResult = toolkit.getTool("ask_settings_question").callAsync(param(Map.of(
                "prompt", "Which language?",
                "options", List.of(
                        Map.of("id", "zh", "label", "中文", "value", "ZH_CN"),
                        Map.of("id", "en", "label", "English", "value", "EN_US")),
                "customInputAllowed", false))).block();
        ToolResultBlock secondResult = toolkit.getTool("ask_settings_question").callAsync(param(Map.of(
                "prompt", "Which language?",
                "options", List.of(
                        Map.of("id", "zh", "label", "中文", "value", "ZH_CN"),
                        Map.of("id", "en", "label", "English", "value", "EN_US")),
                "customInputAllowed", false))).block();
        ToolResultBlock thirdResult = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "changes", List.of(Map.of(
                        "settingKey", "THEME",
                        "proposedValue", "DARK"))))).block();

        assertTrue(toolText(firstResult).contains("已显示"));
        assertTrue(toolText(secondResult).contains("已经向用户显示"));
        assertTrue(toolText(thirdResult).contains("已经向用户显示"));
        assertEquals(1, cardsShown.get());
    }

    private Toolkit toolkitWithProposalHandler(java.util.function.Consumer<SettingsChangeProposal> proposalHandler) {
        return toolkitWithProposalHandler(settings, proposalHandler);
    }

    private Toolkit toolkitWithProposalHandler(
            AppSettings sourceSettings,
            java.util.function.Consumer<SettingsChangeProposal> proposalHandler) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new SettingsTools(sourceSettings, proposalHandler, ignored -> {
        }));
        return toolkit;
    }

    private Toolkit toolkitWithQuestionHandler(java.util.function.Consumer<SettingsQuestion> questionHandler) {
        Toolkit toolkit = new Toolkit();
        toolkit.registerTool(new SettingsTools(settings, ignored -> {
        }, questionHandler));
        return toolkit;
    }

    private ToolCallParam param(Map<String, Object> input) {
        return ToolCallParam.builder().input(input).build();
    }

    private String toolText(ToolResultBlock result) {
        return result.getOutput().getFirst().toString();
    }

    private void assertJvmMemoryAlias(String proposedValue, JvmMemoryProfile expectedProfile) {
        AtomicReference<SettingsChangeProposal> captured = new AtomicReference<>();
        AppSettings sourceSettings = expectedProfile == JvmMemoryProfile.UNLIMITED
                ? new AppSettings(
                        settings.baseUrl(),
                        settings.apiKey(),
                        settings.modelName(),
                        settings.language(),
                        settings.theme(),
                        JvmMemoryProfile.SMALL)
                : settings;
        Toolkit toolkit = toolkitWithProposalHandler(sourceSettings, captured::set);

        ToolResultBlock result = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "changes", List.of(Map.of(
                        "settingKey", "JVM_MEMORY_PROFILE",
                        "proposedValue", proposedValue))))).block();

        assertTrue(toolText(result).contains("设置变更提案已显示"));
        assertEquals(expectedProfile, captured.get().applyTo(sourceSettings).jvmMemoryProfile());
    }

    private void assertUiFontFamily(String proposedValue) {
        AtomicReference<SettingsChangeProposal> captured = new AtomicReference<>();
        Toolkit toolkit = toolkitWithProposalHandler(settings, captured::set);

        ToolResultBlock result = toolkit.getTool("propose_settings_change").callAsync(param(Map.of(
                "changes", List.of(Map.of(
                        "settingKey", "UI_FONT",
                        "proposedValue", proposedValue))))).block();

        assertTrue(toolText(result).contains("设置变更提案已显示"));
        assertEquals(proposedValue, captured.get().applyTo(settings).uiFont());
    }
}
