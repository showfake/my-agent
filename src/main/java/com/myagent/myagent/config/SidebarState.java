package com.myagent.myagent.config;

import java.util.Set;

/**
 * 侧边栏的用户界面状态，不属于聊天业务数据。
 */
public record SidebarState(
        boolean workspacePanelExpanded,
        Set<String> expandedProjectIds,
        boolean recentExpanded) {
    public SidebarState {
        expandedProjectIds = Set.copyOf(expandedProjectIds);
    }

    public static SidebarState defaults() {
        return new SidebarState(true, Set.of(), true);
    }
}
