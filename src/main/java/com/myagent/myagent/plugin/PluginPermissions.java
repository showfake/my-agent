package com.myagent.myagent.plugin;

import java.util.List;

public record PluginPermissions(
        List<String> network,
        List<String> filesystem,
        boolean shell,
        boolean mcp,
        boolean ui) {
    public PluginPermissions {
        network = network == null ? List.of() : List.copyOf(network);
        filesystem = filesystem == null ? List.of() : List.copyOf(filesystem);
    }

    public static PluginPermissions none() {
        return new PluginPermissions(List.of(), List.of(), false, false, false);
    }
}
