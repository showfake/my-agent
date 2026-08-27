package com.myagent.myagent.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatTranscriptViewTest {
    @BeforeAll
    static void startJavaFx() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
        } catch (IllegalStateException alreadyStarted) {
            latch.countDown();
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS));
    }

    @Test
    void nativeListViewKeepsMarkdownBubblesBoundedByViewportCells() throws InterruptedException {
        int[] counts = runOnFxThread(() -> {
            ObservableList<ChatMessageEntry> entries = FXCollections.observableArrayList();
            for (int index = 0; index < 500; index++) {
                entries.add(new ChatMessageEntry(
                        index % 2 == 0 ? "assistant" : "user",
                        "author",
                        "message " + index,
                        false));
            }
            MessageViewRegistry registry = new MessageViewRegistry() {
                @Override
                public void register(int messageIndex, MarkdownTextView view) {
                }

                @Override
                public void unregister(int messageIndex) {
                }
            };
            ChatTranscriptView transcript = new ChatTranscriptView(
                    entries,
                    entry -> new ChatMessageBubble(
                            entry.roleClass(), entry.author(), entry.text(), "Copy", () -> { }, () -> { }),
                    registry);
            StackPane root = new StackPane(transcript);
            new Scene(root, 900, 600);
            root.resize(900, 600);
            root.applyCss();
            root.layout();

            int atTop = activeBubbleCount(entries);
            transcript.scrollToBottom();
            root.layout();
            int atBottom = activeBubbleCount(entries);
            boolean firstReleased = entries.getFirst().bubble() == null;

            entries.forEach(ChatMessageEntry::dispose);
            return new int[]{atTop, atBottom, firstReleased ? 1 : 0};
        });

        assertTrue(counts[0] > 0 && counts[0] < 80);
        assertTrue(counts[1] > 0 && counts[1] < 80);
        assertEquals(1, counts[2], "完整跳转后顶部 Markdown 场景图应被释放");
    }

    @Test
    void nativeHorizontalScrollbarIsLockedAtTheLeftEdge() throws InterruptedException {
        double value = runOnFxThread(() -> {
            ObservableList<ChatMessageEntry> entries = FXCollections.observableArrayList(
                    new ChatMessageEntry("assistant", "author", "long message", false));
            ChatTranscriptView transcript = new ChatTranscriptView(
                    entries,
                    entry -> new ChatMessageBubble(
                            entry.roleClass(), entry.author(), entry.text(), "Copy", () -> { }, () -> { }),
                    new MessageViewRegistry() {
                        @Override
                        public void register(int messageIndex, MarkdownTextView view) {
                        }

                        @Override
                        public void unregister(int messageIndex) {
                        }
                    });
            StackPane root = new StackPane(transcript);
            new Scene(root, 900, 600);
            root.resize(900, 600);
            root.applyCss();
            root.layout();

            ScrollBar horizontal = transcript.horizontalScrollBar();
            assertTrue(horizontal != null);
            horizontal.setMax(1.0);
            horizontal.setValue(0.75);
            double lockedValue = horizontal.getValue();
            entries.forEach(ChatMessageEntry::dispose);
            return lockedValue;
        });

        assertEquals(0.0, value, 0.000_001);
    }

    @Test
    void transcriptUsesOnlyTheListViewsNativeVerticalScrollbar() throws InterruptedException {
        int verticalScrollBarCount = runOnFxThread(() -> {
            ObservableList<ChatMessageEntry> entries = FXCollections.observableArrayList(
                    new ChatMessageEntry("assistant", "author", "message".repeat(500), false));
            ChatTranscriptView transcript = new ChatTranscriptView(
                    entries,
                    entry -> new ChatMessageBubble(
                            entry.roleClass(), entry.author(), entry.text(), "Copy", () -> { }, () -> { }),
                    new MessageViewRegistry() {
                        @Override
                        public void register(int messageIndex, MarkdownTextView view) {
                        }

                        @Override
                        public void unregister(int messageIndex) {
                        }
                    });
            StackPane root = new StackPane(transcript);
            new Scene(root, 900, 300);
            root.resize(900, 300);
            root.applyCss();
            root.layout();

            Set<Node> verticalScrollBars = transcript.lookupAll(".scroll-bar:vertical");
            entries.forEach(ChatMessageEntry::dispose);
            return verticalScrollBars.size();
        });

        assertEquals(1, verticalScrollBarCount, "对话面只应保留 ListView/VirtualFlow 的原生纵向滚动条");
    }

    private static int activeBubbleCount(ObservableList<ChatMessageEntry> entries) {
        return (int) entries.stream().filter(entry -> entry.bubble() != null).count();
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
