package com.myagent.myagent.plugin;

import com.myagent.myagent.config.AppPaths;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ModelRegistry;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.tool.AgentTool;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.logging.Logger;

final class DefaultPluginContext implements PluginContext {
    private final PluginDescriptor descriptor;
    private final PluginRegistry registry;
    private final Path storageDir;
    private final Path workDir;
    private final Logger logger;

    DefaultPluginContext(PluginDescriptor descriptor, PluginRegistry registry) {
        this.descriptor = descriptor;
        this.registry = registry;
        this.storageDir = AppPaths.pluginStorageDirectory(descriptor.id());
        this.workDir = AppPaths.pluginWorkDirectory(descriptor.id());
        this.logger = Logger.getLogger("plugin." + descriptor.id());
        createDirectories();
    }

    @Override
    public void registerToolGroup(String id, String displayName, boolean activeByDefault) {
        registry.registerToolGroup(id, displayName, activeByDefault);
    }

    @Override
    public void registerTool(Object toolObject) {
        registry.registerTool(toolObject);
    }

    @Override
    public void registerAgentTool(AgentTool tool) {
        registry.registerAgentTool(tool);
    }

    @Override
    public void registerModelProvider(String modelId, Supplier<Model> factory) {
        ModelRegistry.registerFactory(modelId, ignored -> factory.get());
        registry.markModelExtension();
    }

    @Override
    public void registerSkillRepository(AgentSkillRepository repository) {
        registry.registerSkillRepository(repository);
    }

    @Override
    public void registerAgentProfile(AgentProfile profile) {
        registry.registerAgentProfile(profile);
    }

    @Override
    public void registerSettingsContributor(SettingsContributor contributor) {
        registry.registerSettingsContributor(contributor);
    }

    @Override
    public Path pluginStorageDir() {
        return storageDir;
    }

    @Override
    public Path pluginWorkDir() {
        return workDir;
    }

    @Override
    public Logger logger() {
        return logger;
    }

    @Override
    public PluginPermissions permissions() {
        return descriptor.permissions();
    }

    private void createDirectories() {
        try {
            Files.createDirectories(storageDir);
            Files.createDirectories(workDir);
        } catch (IOException exception) {
            throw new PluginValidationException("Unable to create storage directories for " + descriptor.id(), exception);
        }
    }
}
