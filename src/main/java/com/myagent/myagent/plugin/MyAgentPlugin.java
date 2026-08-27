package com.myagent.myagent.plugin;

public interface MyAgentPlugin extends AutoCloseable {
    PluginDescriptor descriptor();

    void initialize(PluginContext context);

    @Override
    default void close() {
    }
}
