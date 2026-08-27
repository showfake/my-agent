package com.myagent.myagent.app;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.config.AppPaths;
import com.myagent.myagent.config.ConfigStore;
import com.myagent.myagent.llm.AgentRuntime;
import com.myagent.myagent.plugin.PluginManager;
import com.myagent.myagent.plugin.PluginRegistry;
import com.myagent.myagent.viewmodel.MainViewModel;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

/** 应用级资源所有者，统一后台加载、Agent 与数据库的生命周期。 */
final class ApplicationRuntime implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(ApplicationRuntime.class.getName());
    private final PluginRegistry pluginRegistry = new PluginRegistry();
    private final PluginManager pluginManager = new PluginManager(AppPaths.pluginsDirectory(), pluginRegistry);
    private final ChatStore chatStore = new ChatStore();
    private final AgentRuntime agentRuntime = new AgentRuntime(pluginRegistry, this::awaitPluginsLoaded);
    private ExecutorService pluginLoadExecutor;
    private CompletableFuture<Void> pluginLoadFuture;

    MainViewModel createViewModel() {
        ConfigStore configStore = new ConfigStore();
        return new MainViewModel(configStore, configStore.load(), chatStore, agentRuntime);
    }

    void startBackgroundLoading() {
        pluginLoadFuture();
    }

    private synchronized CompletableFuture<Void> pluginLoadFuture() {
        if (pluginLoadFuture == null) {
            pluginLoadExecutor = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "my-agent-plugin-loader");
                thread.setDaemon(true);
                return thread;
            });
            pluginLoadFuture = CompletableFuture.runAsync(pluginManager::loadAll, pluginLoadExecutor);
        }
        return pluginLoadFuture;
    }

    private void awaitPluginsLoaded() {
        try {
            pluginLoadFuture().join();
        } catch (CompletionException exception) {
            LOGGER.warning(() -> "Plugin loading failed; continuing without plugins: " + exception.getMessage());
        }
    }

    @Override
    public void close() {
        awaitPluginsLoaded();
        pluginRegistry.close();
        if (pluginLoadExecutor != null) {
            pluginLoadExecutor.shutdownNow();
        }
        chatStore.close();
    }
}
