package com.myagent.myagent.ui;

import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;

import java.util.function.Function;

/**
 * 基于 JavaFX 原生 ListView 的单消息虚拟对话面。ListViewSkin 内部使用 VirtualFlow，
 * 只创建视口附近的 ListCell，同时由 JavaFX 直接处理平台触控板像素和惯性事件。
 */
final class ChatTranscriptView extends StackPane {
    private static final double BOTTOM_VALUE_EPSILON = 1.0e-6;

    private final ObservableList<ChatMessageEntry> messages;
    private final ListView<ChatMessageEntry> listView;
    private ScrollBar lockedHorizontalScrollBar;
    private boolean bottomCorrectionQueued;

    ChatTranscriptView(
            ObservableList<ChatMessageEntry> messages,
            Function<ChatMessageEntry, ChatMessageBubble> bubbleFactory,
            MessageViewRegistry viewRegistry) {
        this.messages = messages;
        listView = new ListView<>(messages);
        listView.setCellFactory(ignored -> new ChatTranscriptCell(
                bubbleFactory,
                viewRegistry,
                this::relayDetachedScroll));
        listView.getStyleClass().add(StyleClasses.MESSAGE_LIST);
        listView.setMinWidth(0);
        listView.setMaxWidth(Double.MAX_VALUE);
        listView.setMinHeight(0);
        listView.setMaxHeight(Double.MAX_VALUE);
        listView.setFocusTraversable(false);
        listView.skinProperty().addListener((observable, oldSkin, newSkin) -> lockHorizontalScroll());
        listView.sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene != null) {
                Platform.runLater(this::lockHorizontalScroll);
            }
        });
        getStyleClass().add(StyleClasses.MESSAGES_SCROLL);
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);
        setMinHeight(0);
        setMaxHeight(Double.MAX_VALUE);
        getChildren().add(listView);
    }

    /**
     * 强制把虚拟列表定位到最后一条消息。只用于新增消息/初次载入；流式增量不要
     * 反复调用 ListView.scrollTo，因为 VirtualFlow 会重建可见 cell 并产生首尾跳动。
     */
    void scrollToBottom() {
        if (messages.isEmpty()) {
            return;
        }
        listView.scrollTo(messages.size() - 1);
        correctBottomAfterLayout();
    }

    /**
     * 在消息高度变化后保持用户原本的贴底状态，不重新定位 VirtualFlow 的 cell。
     * 延迟到下一帧是为了读取 Markdown 重排后的最新 scrollbar max 值。
     */
    void keepAtBottom() {
        correctBottomAfterLayout();
    }

    private void correctBottomAfterLayout() {
        ScrollBar bar = verticalScrollBar();
        if (bar != null) {
            bar.setValue(bar.getMax());
        }
        if (bottomCorrectionQueued) {
            return;
        }
        bottomCorrectionQueued = true;
        Platform.runLater(() -> {
            bottomCorrectionQueued = false;
            ScrollBar current = verticalScrollBar();
            if (current != null) {
                current.setValue(current.getMax());
            }
        });
    }

    /** 跨消息拖选复用原生滚动条的单位步进，不自行估算内容高度或滚动比例。 */
    void scrollOneUnit(double direction) {
        ScrollBar bar = verticalScrollBar();
        if (bar == null || !bar.isVisible()) {
            return;
        }
        if (direction < 0.0) {
            bar.decrement();
        } else if (direction > 0.0) {
            bar.increment();
        }
    }

    boolean isAtBottom() {
        ScrollBar bar = verticalScrollBar();
        if (bar == null || !bar.isVisible()) {
            return true;
        }
        return bar.getValue() >= bar.getMax() - BOTTOM_VALUE_EPSILON;
    }

    ScrollBar verticalScrollBar() {
        return (ScrollBar) listView.lookup(".scroll-bar:vertical");
    }

    ScrollBar horizontalScrollBar() {
        return (ScrollBar) listView.lookup(".scroll-bar:horizontal");
    }

    private void lockHorizontalScroll() {
        ScrollBar bar = horizontalScrollBar();
        if (bar == null || bar == lockedHorizontalScrollBar) {
            return;
        }
        lockedHorizontalScrollBar = bar;
        bar.setMouseTransparent(true);
        bar.setFocusTraversable(false);
        bar.valueProperty().addListener((observable, oldValue, newValue) -> resetHorizontalPosition(bar));
        resetHorizontalPosition(bar);
    }

    private static void resetHorizontalPosition(ScrollBar bar) {
        // 隐藏滚动条并不会禁用原生 VirtualFlow 对触控板 deltaX 的处理；将其位置锁定
        // 在最左侧，既阻止横向漂移，也不会消费同一个事件中的纵向惯性增量。
        if (bar.getValue() != bar.getMin()) {
            bar.setValue(bar.getMin());
        }
    }

    private void relayDetachedScroll(ScrollEvent event) {
        Node virtualFlow = listView.lookup(".virtual-flow");
        if (virtualFlow == null) {
            return;
        }
        virtualFlow.fireEvent(event);
        event.consume();
    }
}
