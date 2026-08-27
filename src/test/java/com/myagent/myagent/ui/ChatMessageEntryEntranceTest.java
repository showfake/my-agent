package com.myagent.myagent.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatMessageEntryEntranceTest {
    @Test
    void liveEntryEntranceFadeRunsExactlyOnce() {
        ChatMessageEntry entry = new ChatMessageEntry("user", "name", "hi", false, true);

        assertTrue(entry.consumeEntranceFade());
        assertFalse(entry.consumeEntranceFade());
        assertFalse(entry.consumeEntranceFade());
    }

    @Test
    void storedHistoryNeverAnimatesWhenRevealedByScrolling() {
        ChatMessageEntry history = new ChatMessageEntry("assistant", "name", "stored reply", false);

        assertFalse(history.consumeEntranceFade());
        assertFalse(history.consumeEntranceFade());
    }
}
