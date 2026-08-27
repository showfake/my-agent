package com.myagent.myagent.ui;

import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatMessageEntryTest {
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
    void consumeEntranceFadeStaysFalseAfterBubbleReleasedAndRecreated() throws InterruptedException {
        // 气泡可以随虚拟 cell 释放后重建，但入场状态要跟着 entry 走，
        // 这样下次再显示时不会再触发一次 0 -> 1 渐变，避免滚动卡顿。
        ChatMessageEntry entry = new ChatMessageEntry("assistant", "name", "reply", false, true);
        ChatMessageBubble[] bubbles = new ChatMessageBubble[2];
        bubbles[0] = runOnFxThread(() -> new ChatMessageBubble(
                "assistant", "name", "reply", "Copy", "Thinking", false,
                () -> {
                }, () -> {
                }));
        entry.attachBubble(bubbles[0]);

        assertTrue(entry.consumeEntranceFade());

        // 模拟"流式完成 -> 滚走 -> 释放气泡"路径，bubble 应被清空。
        entry.completeStreaming("reply final");
        entry.releaseBubbleIfRecreatable();
        assertNull(entry.bubble(), "流式完成后可以让虚拟 cell 释放气泡");

        // 模拟"再次显示"：由 cell 通过 ensureBubble 重新构造气泡实例。
        bubbles[1] = runOnFxThread(() -> new ChatMessageBubble(
                "assistant", "name", "reply final", "Copy", "Thinking", false,
                () -> {
                }, () -> {
                }));
        ChatMessageBubble resolved = entry.ensureBubble(() -> bubbles[1]);
        assertSame(bubbles[1], resolved);

        assertFalse(entry.consumeEntranceFade(), "气泡被释放重建后依然不应再次触发入场淡入");
    }

    @Test
    void consumeEntranceFadeIsIndependentAcrossEntries() {
        // 入场淡入是 entry 级别的标记：不同 entry 各自独立消费一次，
        // 不能因为 A 已经播过，B 就跟着被跳过。
        ChatMessageEntry first = new ChatMessageEntry("user", "u", "u-msg", false, true);
        ChatMessageEntry second = new ChatMessageEntry("assistant", "a", "a-msg", false, true);

        assertTrue(first.consumeEntranceFade());
        assertTrue(second.consumeEntranceFade(), "每个 entry 都能拿到首次入场淡入");
        assertFalse(first.consumeEntranceFade());
        assertFalse(second.consumeEntranceFade());
    }

    @Test
    void streamingEntryAttachesBubbleBeforeCellRenders() throws InterruptedException {
        // 流式助手消息会在 entry 还没渲染到 cell 时就先把 bubble 挂上来，
        // 入场淡入的语义必须建立在 entry 上，不能改用 bubble 实例做标记。
        ChatMessageBubble bubble = runOnFxThread(() -> new ChatMessageBubble(
                "assistant", "a", "delta", "Copy", "Thinking", false,
                () -> {
                }, () -> {
                }, null, true));
        ChatMessageEntry streaming = new ChatMessageEntry("assistant", "a", "delta", true, true);
        streaming.attachBubble(bubble);

        ChatMessageBubble resolved = streaming.bubble();
        assertNotNull(resolved);
        assertSame(bubble, resolved);
        assertTrue(streaming.consumeEntranceFade(), "流式 entry 也允许首次入场淡入");
        assertFalse(streaming.consumeEntranceFade(), "流式 entry 后续复用不再二次入场");
    }

    @Test
    void nativeListCellRebindReleasesBubbleAndSelectionRegistration() throws InterruptedException {
        AtomicInteger registrations = new AtomicInteger();
        AtomicInteger unregistrations = new AtomicInteger();
        MessageViewRegistry registry = new MessageViewRegistry() {
            @Override
            public void register(int messageIndex, MarkdownTextView view) {
                registrations.incrementAndGet();
            }

            @Override
            public void unregister(int messageIndex) {
                unregistrations.incrementAndGet();
            }
        };
        ChatMessageEntry entry = new ChatMessageEntry("assistant", "a", "reply", false);
        ChatTranscriptCell cell = runOnFxThread(() -> new ChatTranscriptCell(
                item -> new ChatMessageBubble(
                        item.roleClass(), item.author(), item.text(), "Copy", () -> { }, () -> { }),
                registry,
                event -> { }));

        runOnFxThread(() -> {
            cell.updateIndex(7);
            cell.updateItem(entry, false);
            return null;
        });
        assertEquals(1, registrations.get());
        assertNotNull(entry.bubble());
        assertTrue(runOnFxThread(() -> entry.bubble().getOnScroll() != null),
                "气泡需保留脱离复用 cell 后的惯性事件转发器");

        runOnFxThread(() -> {
            cell.updateItem(null, true);
            return null;
        });
        assertEquals(1, unregistrations.get());
        assertNull(entry.bubble(), "离开原生 ListView 复用窗口后应释放可重建的 Markdown 气泡");
        assertNull(cell.getGraphic());

        runOnFxThread(() -> {
            cell.dispose();
            return null;
        });
        assertNull(cell.getGraphic(), "最终销毁时应彻底释放复用单元节点");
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
        RuntimeException thrown = error.get();
        if (thrown != null) {
            throw thrown;
        }
        return value.get();
    }

    @FunctionalInterface
    private interface FxSupplier<T> {
        T get();
    }
}
