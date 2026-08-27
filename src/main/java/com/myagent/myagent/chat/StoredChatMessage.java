package com.myagent.myagent.chat;

import java.time.Instant;

public record StoredChatMessage(
        long id,
        String conversationId,
        String role,
        String modelText,
        String visibleText,
        Instant createdAt) {
}
