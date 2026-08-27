package com.myagent.myagent.ui.action;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiActionTest {
    @Test
    void tracksValidatedSentRenderedAndClickedLifecycle() {
        UiAction<String> action = UiAction.createForTest("ui_123", "call_88", "SHOW_OPTION_CARD", "payload");

        action.markValidated();
        action.markSent();
        action.markRendered();
        action.markClicked();

        assertEquals("ui_123", action.actionId());
        assertEquals("call_88", action.toolCallId());
        assertEquals(UiActionStatus.CLICKED, action.status());
        assertEquals(1, action.uiDeliveryAttempts());
    }

    @Test
    void reusesActionIdentityAcrossUiDeliveryRetries() {
        UiAction<String> action = UiAction.createForTest("ui_123", "call_88", "SHOW_OPTION_CARD", "payload");
        action.markValidated();
        action.markSent();

        assertTrue(action.canRetryUiDelivery(2));
        action.markSent();

        assertEquals("ui_123", action.actionId());
        assertEquals(2, action.uiDeliveryAttempts());
        assertFalse(action.canRetryUiDelivery(2));
    }

    @Test
    void rejectsRenderingBeforeActionWasSent() {
        UiAction<String> action = UiAction.createForTest("ui_123", "call_88", "SHOW_OPTION_CARD", "payload");
        action.markValidated();

        assertThrows(IllegalStateException.class, action::markRendered);
    }
}
