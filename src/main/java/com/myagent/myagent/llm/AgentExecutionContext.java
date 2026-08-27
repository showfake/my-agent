package com.myagent.myagent.llm;

import java.nio.file.Path;

/**
 * 一次聊天调用绑定的项目上下文。
 *
 * <p>项目根决定 Harness 文件工具唯一允许修改的位置；工作目录 ID 用于隔离 Harness
 * 元数据；会话 ID 则用于中断和事件归属。三者都由宿主 UI 提供，不能由模型控制。
 */
public record AgentExecutionContext(
        Path projectRoot,
        String workDirectoryId,
        String conversationId) {

    public AgentExecutionContext {
        projectRoot = projectRoot == null ? null : projectRoot.toAbsolutePath().normalize();
        workDirectoryId = normalize(workDirectoryId);
        conversationId = normalize(conversationId);
    }

    public boolean hasProject() {
        return projectRoot != null && workDirectoryId != null && conversationId != null;
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
