package com.myagent.myagent.ui;

import com.myagent.myagent.i18n.AppLanguage;
import com.myagent.myagent.i18n.I18n;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatComposerTest {
    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(latch::countDown);
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void actionSwitchesFromDisabledSendToActiveStop() throws InterruptedException {
        AtomicInteger sends = new AtomicInteger();
        AtomicInteger stops = new AtomicInteger();
        ChatComposer composer = runOnFxThread(() -> {
            ChatComposer value = new ChatComposer();
            value.setTexts(new I18n(AppLanguage.EN_US));
            value.setOnSend(sends::incrementAndGet);
            value.setOnStop(stops::incrementAndGet);
            return value;
        });

        assertTrue(runOnFxThread(() -> actionButton(composer).isDisabled()));
        runOnFxThread(() -> {
            inputArea(composer).setText("Hello");
            actionButton(composer).fire();
            composer.setStreaming(true);
            actionButton(composer).fire();
            return null;
        });

        assertEquals(1, sends.get());
        assertEquals(1, stops.get());
        assertEquals("Stop", runOnFxThread(() -> actionButton(composer).getText()));
        assertFalse(runOnFxThread(() -> actionButton(composer).isDisabled()));
    }

    @Test
    void escapeStopsStreamingWithoutSubmittingAnotherMessage() throws InterruptedException {
        AtomicInteger sends = new AtomicInteger();
        AtomicInteger stops = new AtomicInteger();
        ChatComposer composer = runOnFxThread(() -> {
            ChatComposer value = new ChatComposer();
            value.setOnSend(sends::incrementAndGet);
            value.setOnStop(stops::incrementAndGet);
            inputArea(value).setText("follow-up");
            value.setStreaming(true);
            return value;
        });

        runOnFxThread(() -> {
            inputArea(composer).fireEvent(new KeyEvent(
                    KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                    false, false, false, false));
            return null;
        });

        assertEquals(0, sends.get());
        assertEquals(1, stops.get());
    }

    private static TextArea inputArea(ChatComposer composer) {
        VBox surface = (VBox) composer.getChildren().getFirst();
        return (TextArea) surface.getChildren().getFirst();
    }

    private static Button actionButton(ChatComposer composer) {
        VBox surface = (VBox) composer.getChildren().getFirst();
        HBox actions = (HBox) surface.getChildren().get(1);
        return (Button) actions.getChildren().getLast();
    }

    private static <T> T runOnFxThread(FxSupplier<T> action) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<RuntimeException> error = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                value.set(action.get());
            } catch (RuntimeException runtimeException) {
                error.set(runtimeException);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        if (error.get() != null) {
            throw error.get();
        }
        return value.get();
    }

    @FunctionalInterface
    private interface FxSupplier<T> {
        T get();
    }
}
