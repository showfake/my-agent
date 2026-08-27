package com.myagent.myagent.llm.tools;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecentConversationDeletionToolsTest {
    @TempDir
    Path tempDir;

    @Test
    void createsBatchProposalWithoutDeletingBeforeConfirmation() {
        ChatStore store = new ChatStore(tempDir.resolve("chat.db"));
        ConversationSummary first = store.createConversation("First");
        ConversationSummary second = store.createConversation("Second");
        AtomicReference<RecentConversationDeletionProposal> captured = new AtomicReference<>();
        RecentConversationDeletionTools tools = new RecentConversationDeletionTools(store, captured::set);

        tools.deleteRecentConversations(List.of(first.id(), second.id()), "清理旧对话");

        assertEquals(List.of(first.id(), second.id()), captured.get().conversations().stream()
                .map(ConversationSummary::id).toList());
        assertTrue(store.findConversation(first.id()).isPresent());
        assertTrue(store.findConversation(second.id()).isPresent());
    }
}
