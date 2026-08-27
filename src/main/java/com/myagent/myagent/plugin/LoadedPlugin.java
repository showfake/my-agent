package com.myagent.myagent.plugin;

import java.net.URLClassLoader;
import java.nio.file.Path;

public record LoadedPlugin(
        PluginDescriptor descriptor,
        Path pluginDirectory,
        MyAgentPlugin instance,
        URLClassLoader classLoader) implements AutoCloseable {
    @Override
    public void close() {
        if (instance != null) {
            instance.close();
        }
        if (classLoader != null) {
            try {
                classLoader.close();
            } catch (Exception ignored) {
                // 插件卸载失败不应阻塞应用退出，详细失败已无法可靠恢复。
            }
        }
    }
}
