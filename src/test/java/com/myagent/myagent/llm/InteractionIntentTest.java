package com.myagent.myagent.llm;

import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InteractionIntentTest {
    @Test
    void parsesOnlyDeclaredStructuredIntent() throws IOException {
        assertEquals(InteractionIntent.SETTINGS_ACTION,
                InteractionIntent.fromJson("{\"intent\":\"SETTINGS_ACTION\"}"));
        assertEquals(InteractionIntent.SETTINGS_INSPECT,
                InteractionIntent.fromJson("{\"intent\":\"SETTINGS_INSPECT\"}"));
        assertEquals(InteractionIntent.RECENT_CONVERSATION_DELETE,
                InteractionIntent.fromJson("{\"intent\":\"RECENT_CONVERSATION_DELETE\"}"));
        assertEquals(InteractionIntent.NONE, InteractionIntent.fromJson("{\"intent\":\"NONE\"}"));
    }

    @Test
    void rejectsProseAndUnknownIntent() {
        assertThrows(IOException.class, () -> InteractionIntent.fromJson("请显示设置卡片"));
        assertThrows(IOException.class, () -> InteractionIntent.fromJson("{\"intent\":\"POPUP\"}"));
    }
}
