package com.myagent.myagent.plugin;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.skill.repository.FileSystemSkillRepository;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

public class PluginManager {
    private static final Logger LOGGER = Logger.getLogger(PluginManager.class.getName());
    private static final String MANIFEST_FILE = "plugin.json";

    private final Path pluginsDirectory;
    private final PluginRegistry registry;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public PluginManager(Path pluginsDirectory, PluginRegistry registry) {
        this.pluginsDirectory = pluginsDirectory;
        this.registry = registry;
    }

    public void loadAll() {
        try {
            Files.createDirectories(pluginsDirectory);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create plugins directory " + pluginsDirectory, exception);
        }

        for (Path pluginDirectory : discoverPluginDirectories()) {
            load(pluginDirectory);
        }
        LOGGER.info(() -> "Plugins loaded: " + registry.loadedPlugins().size()
                + ", skipped: " + registry.loadIssues().size());
    }

    List<Path> discoverPluginDirectories() {
        List<Path> candidates = new ArrayList<>();
        try (Stream<Path> firstLevel = Files.list(pluginsDirectory)) {
            firstLevel
                    .filter(Files::isDirectory)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .forEach(path -> {
                        // 支持 plugins/foo/plugin.json，也支持 plugins/category/foo/plugin.json，便于按来源或类型分组。
                        if (Files.isRegularFile(path.resolve(MANIFEST_FILE))) {
                            candidates.add(path);
                        }
                        try (Stream<Path> secondLevel = Files.list(path)) {
                            secondLevel
                                    .filter(Files::isDirectory)
                                    .filter(child -> Files.isRegularFile(child.resolve(MANIFEST_FILE)))
                                    .forEach(candidates::add);
                        } catch (IOException exception) {
                            recordIssue(path, "Unable to scan plugin category: " + exception.getMessage());
                        }
                    });
        } catch (IOException exception) {
            recordIssue(pluginsDirectory, "Unable to scan plugins directory: " + exception.getMessage());
        }
        candidates.sort(Comparator.comparing(path -> pluginsDirectory.relativize(path).toString()));
        return candidates;
    }

    private void load(Path pluginDirectory) {
        try {
            PluginDescriptor descriptor = PluginDescriptor.read(pluginDirectory.resolve(MANIFEST_FILE), objectMapper);
            if (!descriptor.enabled()) {
                recordIssue(pluginDirectory, "Plugin disabled by manifest: " + descriptor.id());
                return;
            }
            // 先占用 ID 再注册能力，避免重复插件把工具组或模型工厂注册进全局 registry。
            if (!registry.reservePluginId(descriptor.id())) {
                recordIssue(pluginDirectory, "Duplicate plugin id skipped: " + descriptor.id());
                return;
            }

            DefaultPluginContext context = new DefaultPluginContext(descriptor, registry);
            registerManifestToolGroups(descriptor);
            registerManifestSkillRepository(pluginDirectory, descriptor, context);

            LoadedPlugin loadedPlugin = loadJavaPluginIfNeeded(pluginDirectory, descriptor, context);
            registry.addLoadedPlugin(loadedPlugin == null
                    ? new LoadedPlugin(descriptor, pluginDirectory, null, null)
                    : loadedPlugin);
            LOGGER.info(() -> "Loaded plugin " + descriptor.id() + " from " + pluginDirectory);
        } catch (Exception exception) {
            LOGGER.log(Level.WARNING, "Skipping plugin at " + pluginDirectory, exception);
            recordIssue(pluginDirectory, exception.getMessage());
        }
    }

    private void registerManifestToolGroups(PluginDescriptor descriptor) {
        for (String group : descriptor.agentScope().toolGroups()) {
            // manifest 声明的工具组先注册出来，Java 插件稍后可以把具体工具挂到这些组上。
            registry.registerToolGroup(group, group, descriptor.agentScope().defaultEnabled());
        }
    }

    private void registerManifestSkillRepository(
            Path pluginDirectory,
            PluginDescriptor descriptor,
            PluginContext context) {
        Path skillsDir = pluginDirectory.resolve(descriptor.agentScope().skillsDir()).normalize();
        if (!descriptor.agentScope().defaultEnabled() || !Files.isDirectory(skillsDir)) {
            return;
        }
        // 只有声明了 skill 能力或配置了技能目录的插件才进入 AgentScope 技能仓库，避免误扫普通资源目录。
        if (descriptor.hasCapability("skill")
                || PluginEntry.TYPE_SKILL.equals(descriptor.entry().type())
                || !descriptor.agentScope().skillsDir().isBlank()) {
            context.registerSkillRepository(new FileSystemSkillRepository(skillsDir));
        }
    }

    private LoadedPlugin loadJavaPluginIfNeeded(
            Path pluginDirectory,
            PluginDescriptor descriptor,
            PluginContext context) throws Exception {
        if (!PluginEntry.TYPE_JAVA.equals(descriptor.entry().type())) {
            return null;
        }
        // Java 插件运行在独立 URLClassLoader 中，插件依赖放 lib/，公共 API 仍由宿主 classloader 提供。
        URLClassLoader classLoader = createClassLoader(pluginDirectory);
        Class<?> pluginClass = Class.forName(descriptor.mainClass(), true, classLoader);
        if (!MyAgentPlugin.class.isAssignableFrom(pluginClass)) {
            throw new PluginValidationException("mainClass does not implement MyAgentPlugin: " + descriptor.mainClass());
        }
        Constructor<?> constructor = pluginClass.getDeclaredConstructor();
        constructor.setAccessible(true);
        MyAgentPlugin plugin = (MyAgentPlugin) constructor.newInstance();
        plugin.initialize(context);
        return new LoadedPlugin(descriptor, pluginDirectory, plugin, classLoader);
    }

    private URLClassLoader createClassLoader(Path pluginDirectory) throws IOException {
        List<URL> urls = new ArrayList<>();
        Path pluginJar = pluginDirectory.resolve("plugin.jar");
        if (!Files.isRegularFile(pluginJar)) {
            throw new PluginValidationException("Java plugin requires plugin.jar: " + pluginDirectory);
        }
        urls.add(pluginJar.toUri().toURL());

        Path libDirectory = pluginDirectory.resolve("lib");
        if (Files.isDirectory(libDirectory)) {
            try (Stream<Path> libraries = Files.list(libDirectory)) {
                libraries
                        .filter(path -> path.getFileName().toString().endsWith(".jar"))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .map(path -> {
                            try {
                                return path.toUri().toURL();
                            } catch (IOException exception) {
                                return null;
                            }
                        })
                        .filter(Objects::nonNull)
                        .forEach(urls::add);
            }
        }
        return new URLClassLoader(urls.toArray(URL[]::new), MyAgentPlugin.class.getClassLoader());
    }

    private void recordIssue(Path pluginDirectory, String message) {
        registry.addLoadIssue(new PluginLoadIssue(pluginDirectory, message == null ? "Unknown plugin load issue" : message));
    }
}
