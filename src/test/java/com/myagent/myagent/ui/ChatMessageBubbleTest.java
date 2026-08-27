package com.myagent.myagent.ui;

import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatMessageBubbleTest {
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
    void streamingTextRendersFirstChunkImmediatelyThenCoalescesBursts() throws InterruptedException {
        AtomicInteger renderCount = new AtomicInteger();
        ChatMessageBubble bubble = runOnFxThread(() -> new ChatMessageBubble(
                "assistant",
                "Assistant",
                "",
                "Copy code",
                () -> {
                },
                renderCount::incrementAndGet));

        runOnFxThread(() -> {
            bubble.setStreamingText("hello");
            bubble.setStreamingText("hello world");
            bubble.setStreamingText("hello world!");
            return null;
        });

        assertEquals(1, renderCount.get());

        waitForFxEvents(120);

        assertEquals(2, renderCount.get());
        assertEquals("hello world!", renderedText(bubble));
    }

    @Test
    void addingAttachmentNotifiesHostToRelayout() throws InterruptedException {
        AtomicInteger renderCount = new AtomicInteger();
        ChatMessageBubble bubble = runOnFxThread(() -> new ChatMessageBubble(
                "assistant",
                "Assistant",
                "",
                "Copy code",
                () -> {
                },
                renderCount::incrementAndGet));

        runOnFxThread(() -> {
            bubble.addAttachment(new Label("proposal"));
            return null;
        });

        assertEquals(1, renderCount.get());
    }

    @Test
    void structuredAttachmentIsIdempotentByActionId() throws InterruptedException {
        AtomicInteger renderCount = new AtomicInteger();
        ChatMessageBubble bubble = runOnFxThread(() -> new ChatMessageBubble(
                "assistant", "Assistant", "", "Copy code", () -> { }, renderCount::incrementAndGet));

        NodeResult result = runOnFxThread(() -> {
            Label first = new Label("proposal");
            Label duplicate = new Label("duplicate");
            javafx.scene.Node attached = bubble.addAttachment("ui_123", first);
            javafx.scene.Node deduplicated = bubble.addAttachment("ui_123", duplicate);
            javafx.scene.Node replayed = bubble.replayAttachment("ui_123");
            long occurrences = bubble.getChildren().stream().filter(node -> node == first).count();
            return new NodeResult(first, attached, deduplicated, replayed, occurrences);
        });

        assertSame(result.original(), result.attached());
        assertSame(result.original(), result.deduplicated());
        assertSame(result.original(), result.replayed());
        assertEquals(1, result.occurrences());
        assertEquals(2, renderCount.get());
        assertTrue(runOnFxThread(() -> bubble.hasAttachment("ui_123")));
    }

    @Test
    void thinkingIndicatorHidesWhenFirstResponseTextArrives() throws InterruptedException {
        ChatMessageBubble bubble = runOnFxThread(() -> new ChatMessageBubble(
                "assistant",
                "Assistant",
                "",
                "Copy code",
                "Thinking",
                true,
                () -> {
                },
                () -> {
                }));

        assertTrue(runOnFxThread(() -> ((ChatThinkingIndicator) bubble.getChildren().get(1)).isVisible()));

        assertFalse(runOnFxThread(() -> {
            bubble.setStreamingText("hello");
            return ((ChatThinkingIndicator) bubble.getChildren().get(1)).isVisible();
        }));
    }

    @Test
    void completedEntryReleasesRecreatableBubbleButPreservesAttachments() throws InterruptedException {
        ChatMessageBubble bubble = runOnFxThread(() -> new ChatMessageBubble(
                "assistant", "Assistant", "", "Copy", "Thinking", true,
                () -> { }, () -> { }));
        ChatMessageEntry entry = new ChatMessageEntry("assistant", "Assistant", "", true);
        entry.attachBubble(bubble);

        entry.releaseBubbleIfRecreatable();
        assertSame(bubble, entry.bubble());

        entry.completeStreaming("done");
        entry.releaseBubbleIfRecreatable();
        assertNull(entry.bubble());
        assertEquals("done", entry.text());

        ChatMessageBubble attachmentBubble = runOnFxThread(() -> new ChatMessageBubble(
                "assistant", "Assistant", "answer", "Copy", () -> { }, () -> { }));
        runOnFxThread(() -> {
            attachmentBubble.addAttachment(new Label("proposal"));
            return null;
        });
        ChatMessageEntry attachmentEntry = new ChatMessageEntry(
                "assistant", "Assistant", "answer", false);
        attachmentEntry.attachBubble(attachmentBubble);

        attachmentEntry.releaseBubbleIfRecreatable();
        assertSame(attachmentBubble, attachmentEntry.bubble());
    }

    private static String renderedText(ChatMessageBubble bubble) throws InterruptedException {
        return runOnFxThread(() -> {
            MarkdownTextView body = (MarkdownTextView) bubble.getChildren().get(1);
            SelectableTextFlow paragraph = (SelectableTextFlow) body.getChildren().getFirst();
            return paragraph.plainText();
        });
    }

    private static void waitForFxEvents(long millis) throws InterruptedException {
        Thread.sleep(millis);
        runOnFxThread(() -> null);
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

    private record NodeResult(
            javafx.scene.Node original,
            javafx.scene.Node attached,
            javafx.scene.Node deduplicated,
            javafx.scene.Node replayed,
            long occurrences) {
    }
}
