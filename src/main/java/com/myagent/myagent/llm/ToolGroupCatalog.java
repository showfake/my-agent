package com.myagent.myagent.llm;

import com.myagent.myagent.llm.tools.RecentConversationDeletionTools;
import com.myagent.myagent.llm.tools.SettingsTools;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import io.agentscope.core.tool.ToolGroup;
import io.agentscope.core.tool.ToolGroupScope;

/**
 * 内置聊天能力的集中目录；AgentScope 注册细节统一由 AgentRuntime 负责。
 */
public final class ToolGroupCatalog {
    private ToolGroupCatalog() {
    }

    public static Map<ToolGroup, List<Object>> forChat(
            SettingsTools settingsTools,
            RecentConversationDeletionTools deletionTools,
            boolean activateSettingsTools,
            boolean activateRecentConversationTools) {
        Map<ToolGroup, List<Object>> groups = new LinkedHashMap<>();
        groups.put(group("settings", SettingsTools.instructions(), activateSettingsTools,
                Set.of(
                        SettingsTools.PROPOSE_CHANGE_TOOL,
                        SettingsTools.ASK_QUESTION_TOOL,
                        SettingsTools.INSPECT_TOOL)),
                List.of(settingsTools));
        groups.put(group("recent-conversations", deletionTools.instructions(), activateRecentConversationTools,
                Set.of(
                        RecentConversationDeletionTools.LIST_TOOL,
                        RecentConversationDeletionTools.DELETE_TOOL)),
                List.of(deletionTools));
        return Map.copyOf(groups);
    }

    private static ToolGroup group(String name, String description, boolean active, Set<String> tools) {
        return ToolGroup.builder()
                .name(name)
                .description(description)
                .active(active)
                .scope(ToolGroupScope.META)
                .tools(tools)
                .build();
    }
}
