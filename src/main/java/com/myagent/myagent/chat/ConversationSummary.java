package com.myagent.myagent.chat;

import java.time.Instant;

public record ConversationSummary(
        String id,
        String workspaceId,
        String workDirectoryId,
        String title,
        boolean titleGenerated,
        boolean pinned,
        Instant archivedAt,
        Instant createdAt,
        Instant updatedAt) {
}
