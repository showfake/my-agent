package com.myagent.myagent.chat;

import java.time.Instant;

public record WorkDirectorySummary(
        String id,
        String workspaceId,
        String name,
        String path,
        boolean pinned,
        boolean virtualDirectory,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt,
        int conversationCount,
        Instant activityAt) {
}
