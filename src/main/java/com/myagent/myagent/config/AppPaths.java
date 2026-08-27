package com.myagent.myagent.config;

import java.net.URI;
import java.nio.file.Path;

public final class AppPaths {
    private static final String APP_DIRECTORY_PROPERTY = "myagent.app.dir";
    private static final String SETTINGS_FILE_NAME = "my-agent.properties";
    private static final String RESOURCE_DIRECTORY_NAME = "resource";
    private static final String LOG_DIRECTORY_NAME = "logs";
    private static final String STORAGE_DIRECTORY_NAME = "storage";
    private static final String PLUGINS_DIRECTORY_NAME = "plugins";
    private static final String FONTS_DIRECTORY_NAME = "fonts";

    private AppPaths() {
    }

    public static Path appDirectory() {
        String configuredDirectory = System.getProperty(APP_DIRECTORY_PROPERTY);
        if (configuredDirectory != null && !configuredDirectory.isBlank()) {
            return Path.of(configuredDirectory).toAbsolutePath().normalize();
        }

        Path codePath = codeSourcePath();
        if (codePath != null && codePath.getFileName() != null
                && codePath.getFileName().toString().endsWith(".jar")) {
            return codePath.getParent();
        }
        return Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
    }

    public static Path settingsFile() {
        return appDirectory().resolve(SETTINGS_FILE_NAME);
    }

    public static Path resourceDirectory() {
        return appDirectory().resolve(RESOURCE_DIRECTORY_NAME);
    }

    public static Path logDirectory() {
        return resourceDirectory().resolve(LOG_DIRECTORY_NAME);
    }

    public static Path storageDirectory() {
        return appDirectory().resolve(STORAGE_DIRECTORY_NAME);
    }

    public static Path pluginsDirectory() {
        return appDirectory().resolve(PLUGINS_DIRECTORY_NAME);
    }

    public static Path fontsDirectory() {
        return appDirectory().resolve(FONTS_DIRECTORY_NAME);
    }

    public static Path pluginStorageDirectory(String pluginId) {
        return storageDirectory().resolve(PLUGINS_DIRECTORY_NAME).resolve(pluginId);
    }

    public static Path pluginWorkDirectory(String pluginId) {
        return pluginStorageDirectory(pluginId).resolve("work");
    }

    /** Harness 元数据按工作目录隔离，项目源码仍写入用户选中的真实项目目录。 */
    public static Path harnessWorkDirectory(String workDirectoryId) {
        String safeId = workDirectoryId == null
                ? "unknown"
                : workDirectoryId.replaceAll("[^A-Za-z0-9._-]", "_");
        return storageDirectory().resolve("harness").resolve(safeId);
    }

    private static Path codeSourcePath() {
        try {
            URI location = AppPaths.class.getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI();
            return Path.of(location).toAbsolutePath().normalize();
        } catch (Exception ignored) {
            return null;
        }
    }
}
