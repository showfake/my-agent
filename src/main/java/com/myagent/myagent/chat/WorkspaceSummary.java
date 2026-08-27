package com.myagent.myagent.chat;

import java.time.Instant;

public record WorkspaceSummary(
        String id,
        String name,
        Instant createdAt,
        Instant updatedAt) {

    @Override
    public String toString() {
        return name;
    }
}
