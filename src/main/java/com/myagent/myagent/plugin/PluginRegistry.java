package com.myagent.myagent.plugin;

import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Toolkit;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public class PluginRegistry implements AutoCloseable {
    private static final Logger LOGGER = Logger.getLogger(PluginRegistry.class.getName());

    private final Toolkit toolkit = new Toolkit();
    private final List<AgentSkillRepository> skillRepositories = new ArrayList<>();
    private final List<AgentProfile> agentProfiles = new ArrayList<>();
    private final List<SettingsContributor> settingsContributors = new ArrayList<>();
    private final List<LoadedPlugin> loadedPlugins = new ArrayList<>();
    private final List<PluginLoadIssue> loadIssues = new ArrayList<>();
    private final Set<String> pluginIds = new LinkedHashSet<>();
    private boolean hasToolExtensions;
    private boolean hasSkillExtensions;
    private boolean hasModelExtensions;

    public Toolkit toolkit() {
        return toolkit;
    }

    public List<AgentSkillRepository> skillRepositories() {
        return Collections.unmodifiableList(skillRepositories);
    }

    public List<AgentProfile> agentProfiles() {
        return Collections.unmodifiableList(agentProfiles);
    }

    public List<SettingsContributor> settingsContributors() {
        return Collections.unmodifiableList(settingsContributors);
    }

    public List<LoadedPlugin> loadedPlugins() {
        return Collections.unmodifiableList(loadedPlugins);
    }

    public List<PluginLoadIssue> loadIssues() {
        return Collections.unmodifiableList(loadIssues);
    }

    public boolean hasAgentExtensions() {
        return hasToolExtensions || hasSkillExtensions || !agentProfiles.isEmpty();
    }

    public boolean hasModelExtensions() {
        return hasModelExtensions;
    }

    boolean reservePluginId(String pluginId) {
        return pluginIds.add(pluginId);
    }

    void addLoadedPlugin(LoadedPlugin loadedPlugin) {
        loadedPlugins.add(loadedPlugin);
    }

    void addLoadIssue(PluginLoadIssue issue) {
        loadIssues.add(issue);
    }

    void registerToolGroup(String id, String displayName, boolean activeByDefault) {
        toolkit.createToolGroup(id, displayName, activeByDefault);
        hasToolExtensions = true;
    }

    void registerTool(Object toolObject) {
        toolkit.registerTool(toolObject);
        hasToolExtensions = true;
    }

    void registerAgentTool(AgentTool tool) {
        toolkit.registerAgentTool(tool);
        hasToolExtensions = true;
    }

    void registerSkillRepository(AgentSkillRepository repository) {
        skillRepositories.add(repository);
        hasSkillExtensions = true;
    }

    void registerAgentProfile(AgentProfile profile) {
        agentProfiles.add(profile);
    }

    void registerSettingsContributor(SettingsContributor contributor) {
        settingsContributors.add(contributor);
    }

    void markModelExtension() {
        hasModelExtensions = true;
    }

    @Override
    public void close() {
        for (LoadedPlugin plugin : loadedPlugins) {
            try {
                plugin.close();
            } catch (Exception exception) {
                LOGGER.log(Level.WARNING, "Unable to close plugin " + plugin.descriptor().id(), exception);
            }
        }
    }
}
