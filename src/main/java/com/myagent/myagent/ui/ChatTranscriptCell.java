package com.myagent.myagent.ui;

import javafx.geometry.Insets;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ListCell;
import javafx.scene.input.ScrollEvent;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 原生 ListView 的单消息虚拟单元。昂贵的 Markdown 气泡只在 cell 绑定消息时存在，
 * cell 变空或重绑后立即从轻量消息条目中释放。
 */
final class ChatTranscriptCell extends ListCell<ChatMessageEntry> {
    private final Function<ChatMessageEntry, ChatMessageBubble> bubbleFactory;
    private final MessageViewRegistry viewRegistry;
    private final Consumer<ScrollEvent> detachedScrollRelay;

    private ChatMessageEntry entry;
    private ChatMessageBubble bubble;
    private ChatMessageRow row;
    private int registeredIndex = -1;

    ChatTranscriptCell(
            Function<ChatMessageEntry, ChatMessageBubble> bubbleFactory,
            MessageViewRegistry viewRegistry,
            Consumer<ScrollEvent> detachedScrollRelay) {
        this.bubbleFactory = bubbleFactory;
        this.viewRegistry = viewRegistry;
        this.detachedScrollRelay = detachedScrollRelay;
        getStyleClass().add(StyleClasses.MESSAGE_LIST_CELL);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        setPadding(Insets.EMPTY);
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);
        setFocusTraversable(false);
    }

    @Override
    protected void updateItem(ChatMessageEntry nextEntry, boolean empty) {
        unmount();
        super.updateItem(nextEntry, empty);
        if (empty || nextEntry == null) {
            return;
        }
        mount(nextEntry);
    }

    @Override
    public void updateIndex(int index) {
        unregisterView();
        super.updateIndex(index);
        if (row != null) {
            row.setFirst(index == 0);
        }
        registerView();
    }

    void dispose() {
        unmount();
    }

    @Override
    protected double computePrefWidth(double height) {
        // 原生 VirtualFlow 会用 cell 的首选宽度决定是否启用横向滚动。Markdown 中的
        // 长行不应把对话列表撑宽；返回 0 让 VirtualFlow 始终按实际视口宽度布置 cell。
        return 0.0;
    }

    private void mount(ChatMessageEntry nextEntry) {
        entry = nextEntry;
        ChatMessageBubble mountedBubble = nextEntry.ensureBubble(() -> bubbleFactory.apply(nextEntry));
        bubble = mountedBubble;

        // macOS 会继续把惯性事件发给手势开始时命中的 Markdown 子节点。ListCell 重绑后，
        // 旧气泡已经脱离 ListView；此转发器让该手势仍能回到稳定的原生 VirtualFlow。
        mountedBubble.setOnScroll(event -> {
            if (mountedBubble.getScene() == null) {
                detachedScrollRelay.accept(event);
            }
        });

        row = new ChatMessageRow(nextEntry, mountedBubble, getIndex() == 0);
        setGraphic(row);
        registerView();
    }

    private void unmount() {
        unregisterView();
        setGraphic(null);
        row = null;
        if (entry != null) {
            entry.releaseBubbleIfRecreatable();
        }
        bubble = null;
        entry = null;
    }

    private void registerView() {
        int index = getIndex();
        if (bubble == null || index < 0 || registeredIndex == index) {
            return;
        }
        registeredIndex = index;
        viewRegistry.register(index, bubble.getBody());
    }

    private void unregisterView() {
        if (registeredIndex < 0) {
            return;
        }
        viewRegistry.unregister(registeredIndex);
        registeredIndex = -1;
    }
}
