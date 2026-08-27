package com.myagent.myagent.ui;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.chat.WorkDirectorySummary;
import com.myagent.myagent.chat.WorkspaceSummary;

import java.util.ArrayList;
import java.util.List;

/**
 * 侧边栏使用的不可变层级快照。
 *
 * <p>存储层提供的是相互独立的查询结果，但侧边栏展示的是一棵完整的树。
 * 在这里集中维护父子关系，可以避免调用方协调多个并行 Map，并保证刷新时整体替换。</p>
 */
public record SidebarNavigation(
        List<WorkspaceItem> workspaces,
        List<ConversationSummary> recentConversations) {

    public SidebarNavigation {
        workspaces = List.copyOf(workspaces);
        recentConversations = List.copyOf(recentConversations);
    }

    public static SidebarNavigation load(ChatStore chatStore) {
        List<WorkspaceSummary> workspaces = chatStore.listWorkspaces();
        if (workspaces.isEmpty()) {
            chatStore.defaultWorkspace();
            workspaces = chatStore.listWorkspaces();
        }

        List<WorkspaceItem> items = new ArrayList<>(workspaces.size());
        for (WorkspaceSummary workspace : workspaces) {
            List<DirectoryItem> directories = new ArrayList<>();
            for (WorkDirectorySummary directory : chatStore.listWorkDirectories(workspace.id())) {
                directories.add(new DirectoryItem(directory, chatStore.listConversations(directory.id())));
            }
            items.add(new WorkspaceItem(
                    workspace,
                    directories,
                    chatStore.listConversationsByWorkspace(workspace.id())));
        }
        return new SidebarNavigation(items, chatStore.listRecentConversations());
    }

    public record WorkspaceItem(
            WorkspaceSummary workspace,
            List<DirectoryItem> directories,
            List<ConversationSummary> conversations) {
        public WorkspaceItem {
            directories = List.copyOf(directories);
            conversations = List.copyOf(conversations);
        }
    }

    public record DirectoryItem(
            WorkDirectorySummary directory,
            List<ConversationSummary> conversations) {
        public DirectoryItem {
            conversations = List.copyOf(conversations);
        }
    }
}
