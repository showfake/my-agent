package com.myagent.myagent.ui;

import com.myagent.myagent.settings.SettingsQuestion;
import com.myagent.myagent.ui.action.UiAction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreamSessionTest {
    @Test
    void assistantTextIsOnlyChangedThroughSessionMethods() {
        StreamSession session = newSession();

        session.appendAssistantText("hello");
        session.appendAssistantText(" world");

        assertEquals("hello world", session.assistantText());
    }

    @Test
    void uiInteractionRetryCanOnlyStartOnce() {
        StreamSession session = newSession();

        assertTrue(session.tryBeginUiInteractionRetry());
        assertTrue(session.uiInteractionRetryAttempted());
        assertTrue(session.uiInteractionRetryInProgress());

        session.completeUiInteractionRetry();

        assertFalse(session.uiInteractionRetryInProgress());
        assertFalse(session.tryBeginUiInteractionRetry());
    }

    @Test
    void toolStateNeverDropsBelowZeroAndKeepsLatestCallId() {
        StreamSession session = newSession();

        assertEquals(0, session.toolFinished());
        session.toolStarted();
        session.toolStarted();
        assertEquals(1, session.toolFinished());
        assertEquals(0, session.toolFinished());
        assertEquals(0, session.toolFinished());

        session.rememberToolCall("settings", "call-1");
        session.rememberToolCall("settings", "call-2");
        assertEquals("call-2", session.toolCallIdFor("settings"));
    }

    @Test
    void pendingInteractionIsDerivedFromTheStoredAction() {
        StreamSession session = newSession();
        UiAction<SettingsQuestion> action = UiAction.create(
                "call-1",
                "SHOW_SETTINGS_QUESTION",
                new SettingsQuestion("prompt", List.of(), true, "custom"));

        assertFalse(session.hasPendingInteraction());

        session.rememberSettingsQuestion(action);

        assertTrue(session.hasPendingInteraction());
        assertSame(action, session.attachedSettingsQuestion());
    }

    private StreamSession newSession() {
        // 这些测试只验证独立会话状态，不启动 JavaFX 脉冲或真实模型流。
        return new StreamSession(
                null,
                "conversation-1",
                "hello",
                true,
                List.of(),
                null,
                ignored -> { },
                ignored -> { });
    }
}
