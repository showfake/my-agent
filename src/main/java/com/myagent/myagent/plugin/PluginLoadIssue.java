package com.myagent.myagent.plugin;

import java.nio.file.Path;

public record PluginLoadIssue(Path pluginDirectory, String message) {
}
