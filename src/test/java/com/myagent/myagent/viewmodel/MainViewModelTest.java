package com.myagent.myagent.viewmodel;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.config.ConfigStore;
import com.myagent.myagent.config.JvmMemoryProfile;
import com.myagent.myagent.config.UiTheme;
import com.myagent.myagent.i18n.AppLanguage;
import com.myagent.myagent.llm.AgentRuntime;
import com.myagent.myagent.plugin.PluginRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MainViewModelTest {
    @TempDir
    Path tempDir;

    @Test
    void constructionSyncsDefaultLocaleWithInitialLanguage() {
        Locale original = Locale.getDefault();
        try {
            ConfigStore configStore = new ConfigStore(tempDir.resolve("settings.properties"));
            AppSettings settings = new AppSettings(
                    "https://api.openai.com/v1",
                    "",
                    "",
                    AppLanguage.EN_US,
                    UiTheme.SYSTEM,
                    JvmMemoryProfile.UNLIMITED,
                    AppSettings.DEFAULT_MAX_CONTEXT_TOKENS,
                    AppSettings.DEFAULT_MAX_OUTPUT_TOKENS);

            // ChatStore 在构造时传入（在窗口显示之前同步打开），
            // 因此视图模型在创建时即完全初始化。
            new MainViewModel(
                    configStore,
                    settings,
                    new ChatStore(tempDir.resolve("chat.db")),
                    new AgentRuntime(new PluginRegistry()));

            assertEquals(Locale.forLanguageTag("en-US"), Locale.getDefault());
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void saveSettingsUpdatesPersistentStateAndLanguage() {
        Locale original = Locale.getDefault();
        try {
            ConfigStore configStore = new ConfigStore(tempDir.resolve("settings.properties"));
            AppSettings initialSettings = new AppSettings(
                    "https://api.openai.com/v1",
                    "",
                    "",
                    AppLanguage.ZH_CN,
                    UiTheme.SYSTEM,
                    JvmMemoryProfile.UNLIMITED,
                    AppSettings.DEFAULT_MAX_CONTEXT_TOKENS,
                    AppSettings.DEFAULT_MAX_OUTPUT_TOKENS);
            MainViewModel viewModel = new MainViewModel(
                    configStore,
                    initialSettings,
                    new ChatStore(tempDir.resolve("chat.db")),
                    new AgentRuntime(new PluginRegistry()));

            AppSettings updatedSettings = new AppSettings(
                    "https://example.com/v1",
                    "key",
                    "model",
                    AppLanguage.EN_US,
                    UiTheme.DARK,
                    JvmMemoryProfile.LARGE,
                    64_000,
                    2_048);

            viewModel.saveSettings(updatedSettings);

            assertEquals(updatedSettings, viewModel.settings());
            assertEquals(updatedSettings, configStore.load());
            assertEquals("Settings", viewModel.i18n().text("nav.settings"));
            assertEquals(Locale.forLanguageTag("en-US"), Locale.getDefault());
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void chatStoreIsExposedFromViewModel() {
        ConfigStore configStore = new ConfigStore(tempDir.resolve("settings.properties"));
        AppSettings settings = new AppSettings(
                "https://api.openai.com/v1",
                "",
                "",
                AppLanguage.EN_US,
                UiTheme.SYSTEM,
                JvmMemoryProfile.UNLIMITED,
                AppSettings.DEFAULT_MAX_CONTEXT_TOKENS,
                AppSettings.DEFAULT_MAX_OUTPUT_TOKENS);
        ChatStore chatStore = new ChatStore(tempDir.resolve("chat.db"));
        MainViewModel viewModel = new MainViewModel(
                configStore,
                settings,
                chatStore,
                new AgentRuntime(new PluginRegistry()));

        // 构造时传入的 ChatStore 由视图模型原样暴露，未被修改。
        assertEquals(chatStore, viewModel.chatStore());
    }
}
