package com.myagent.myagent.config;

import com.myagent.myagent.i18n.AppLanguage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public record ConfigStore(Path settingsFile) {
    private static final Logger LOGGER = Logger.getLogger(ConfigStore.class.getName());
    private static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";

    public ConfigStore() {
        this(AppPaths.settingsFile());
    }

    public AppSettings load() {
        Properties properties = loadProperties();
        // 配置文件缺失或字段缺失时逐项回退默认值，保证首次启动不需要额外初始化步骤。
        return new AppSettings(
                properties.getProperty("baseUrl", DEFAULT_BASE_URL),
                properties.getProperty("apiKey", ""),
                properties.getProperty("modelName", ""),
                AppLanguage.fromName(properties.getProperty("language", AppLanguage.ZH_CN.name())),
                UiTheme.fromName(properties.getProperty("theme", UiTheme.SYSTEM.name())),
                JvmMemoryProfile.fromName(properties.getProperty("jvmMemoryProfile", JvmMemoryProfile.UNLIMITED.name())),
                properties.getProperty("uiFont", AppSettings.DEFAULT_UI_FONT),
                intProperty(properties, "maxContextTokens", AppSettings.DEFAULT_MAX_CONTEXT_TOKENS),
                intProperty(properties, "maxOutputTokens", AppSettings.DEFAULT_MAX_OUTPUT_TOKENS),
                intProperty(properties, "uiFontSize", AppSettings.DEFAULT_UI_FONT_SIZE));
    }

    public void save(AppSettings settings) {
        // 保存设置时保留侧边栏等其他偏好，避免设置页操作覆盖展开状态。
        Properties properties = loadProperties();
        properties.setProperty("baseUrl", settings.baseUrl());
        properties.setProperty("apiKey", settings.apiKey());
        properties.setProperty("modelName", settings.modelName());
        properties.setProperty("language", settings.language().name());
        properties.setProperty("theme", settings.theme().name());
        properties.setProperty("jvmMemoryProfile", settings.jvmMemoryProfile().name());
        properties.setProperty("uiFont", settings.uiFont());
        properties.setProperty("maxContextTokens", Integer.toString(settings.maxContextTokens()));
        properties.setProperty("maxOutputTokens", Integer.toString(settings.maxOutputTokens()));
        properties.setProperty("uiFontSize", Integer.toString(settings.uiFontSize()));
        saveProperties(properties);
    }

    public SidebarState loadSidebarState() {
        Properties properties = loadProperties();
        String rawExpandedProjects = properties.getProperty("sidebar.expandedProjectIds", "");
        Set<String> expandedProjectIds = new LinkedHashSet<>();
        for (String id : rawExpandedProjects.split(",")) {
            if (!id.isBlank()) {
                expandedProjectIds.add(id.trim());
            }
        }
        return new SidebarState(
                booleanProperty(properties, "sidebar.workspacePanelExpanded", true),
                expandedProjectIds,
                booleanProperty(properties, "sidebar.recentExpanded", true));
    }

    public void saveSidebarState(SidebarState state) {
        Properties properties = loadProperties();
        properties.setProperty("sidebar.workspacePanelExpanded", Boolean.toString(state.workspacePanelExpanded()));
        properties.setProperty("sidebar.expandedProjectIds", String.join(",", state.expandedProjectIds()));
        properties.setProperty("sidebar.recentExpanded", Boolean.toString(state.recentExpanded()));
        saveProperties(properties);
    }

    private Properties loadProperties() {
        Properties properties = new Properties();
        if (!Files.isRegularFile(settingsFile)) {
            // 没有配置文件是正常的首次启动路径，直接返回空 Properties 让 load() 套默认值。
            return properties;
        }

        try (InputStream input = Files.newInputStream(settingsFile)) {
            properties.load(input);
        } catch (IOException exception) {
            LOGGER.log(Level.WARNING, "Unable to load settings from " + settingsFile, exception);
            // 读取失败不阻断应用启动，用户可以进入设置页重新保存生成新配置。
            return new Properties();
        }
        return properties;
    }

    private int intProperty(Properties properties, String key, int defaultValue) {
        String rawValue = properties.getProperty(key, "");
        try {
            int value = Integer.parseInt(rawValue.trim());
            return value > 0 ? value : defaultValue;
        } catch (NumberFormatException exception) {
            LOGGER.fine(() -> "Invalid integer setting " + key + "=" + rawValue + ", using default");
            return defaultValue;
        }
    }

    private boolean booleanProperty(Properties properties, String key, boolean defaultValue) {
        String rawValue = properties.getProperty(key);
        return rawValue == null ? defaultValue : Boolean.parseBoolean(rawValue.trim());
    }

    private void saveProperties(Properties properties) {
        try {
            Path parent = settingsFile.getParent();
            if (parent != null) {
                // settingsFile 可能位于用户配置目录下，保存前确保父目录已创建。
                Files.createDirectories(parent);
            }
            try (OutputStream output = Files.newOutputStream(settingsFile)) {
                properties.store(output, "My Agent settings");
            }
            LOGGER.info(() -> "Settings saved to " + settingsFile);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to save settings to " + settingsFile, exception);
        }
    }
}
