package com.myagent.myagent.plugin;

import io.agentscope.core.model.Model;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.tool.AgentTool;

import java.nio.file.Path;
import java.util.function.Supplier;
import java.util.logging.Logger;

public interface PluginContext {
    void registerToolGroup(String id, String displayName, boolean activeByDefault);

    void registerTool(Object toolObject);

    void registerAgentTool(AgentTool tool);

    void registerModelProvider(String modelId, Supplier<Model> factory);

    void registerSkillRepository(AgentSkillRepository repository);

    void registerAgentProfile(AgentProfile profile);

    void registerSettingsContributor(SettingsContributor contributor);

    Path pluginStorageDir();

    Path pluginWorkDir();

    Logger logger();

    PluginPermissions permissions();
}
