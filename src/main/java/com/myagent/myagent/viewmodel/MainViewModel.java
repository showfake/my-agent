package com.myagent.myagent.viewmodel;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.config.ConfigStore;
import com.myagent.myagent.i18n.I18n;
import com.myagent.myagent.llm.AgentRuntime;

import java.util.Locale;
import java.util.Objects;
import java.util.logging.Logger;

public class MainViewModel {
    private static final Logger LOGGER = Logger.getLogger(MainViewModel.class.getName());

    private final ConfigStore configStore;
    private final ChatStore chatStore;
    private final AgentRuntime agentRuntime;
    private final I18n i18n;
    private AppSettings settings;

    public MainViewModel(
            ConfigStore configStore,
            AppSettings settings,
            ChatStore chatStore,
            AgentRuntime agentRuntime) {
        this.configStore = Objects.requireNonNull(configStore, "configStore");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.chatStore = Objects.requireNonNull(chatStore, "chatStore");
        this.agentRuntime = Objects.requireNonNull(agentRuntime, "agentRuntime");
        this.i18n = new I18n(settings.language());
        // 让 JVM 默认语言环境与应用内语言保持一致，使平台原生对话框
        // （DirectoryChooser、FileChooser 等）与 UI 使用相同的语言。
        Locale.setDefault(settings.language().locale());
    }

    public ConfigStore configStore() {
        return configStore;
    }

    public ChatStore chatStore() {
        return chatStore;
    }

    public AgentRuntime agentRuntime() {
        return agentRuntime;
    }

    public I18n i18n() {
        return i18n;
    }

    public AppSettings settings() {
        return settings;
    }

    public AppSettings saveSettings(AppSettings updatedSettings) {
        settings = Objects.requireNonNull(updatedSettings, "updatedSettings");
        configStore.save(settings);
        // I18n 归属于视图模型，以便所有视图在保存后观察同一语言状态。
        i18n.setLanguage(settings.language());
        // 原生对话框会读取默认语言环境，因此在用户在设置中切换语言时需保持同步。
        Locale.setDefault(settings.language().locale());
        LOGGER.info("Settings updated through MainViewModel");
        return settings;
    }
}
