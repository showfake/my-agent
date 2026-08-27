package com.myagent.myagent.ui;

import java.util.function.Supplier;

/**
 * 聊天消息数据项。气泡控件延迟创建，配合单消息 ListView 虚拟化，避免长会话一次性构建整棵场景图。
 */
public final class ChatMessageEntry {
    private final String roleClass;
    private final String author;
    private String text;
    private final boolean showThinkingInitially;
    private ChatMessageBubble bubble;
    // 流式更新作用于具体气泡；提交最终文本时也让这个轻量条目模型与持续挂载的
    // 转录视图保持同步。
    private boolean bubblePinned;
    // 只有当前会话新追加的消息才允许播放一次 IDE-style 淡入。历史消息在
    // 滚动中首次进入视口时必须立即显示，否则密集短消息会同时启动大量过渡动画。
    private final boolean animateEntrance;
    private boolean entranceFadeConsumed;

    public ChatMessageEntry(String roleClass, String author, String text, boolean showThinkingInitially) {
        this(roleClass, author, text, showThinkingInitially, false);
    }

    ChatMessageEntry(
            String roleClass,
            String author,
            String text,
            boolean showThinkingInitially,
            boolean animateEntrance) {
        this.roleClass = roleClass == null ? "" : roleClass;
        this.author = author == null ? "" : author;
        this.text = text == null ? "" : text;
        this.showThinkingInitially = showThinkingInitially;
        this.bubblePinned = showThinkingInitially;
        this.animateEntrance = animateEntrance;
    }

    public String roleClass() {
        return roleClass;
    }

    public String author() {
        return author;
    }

    public String text() {
        return text;
    }

    public boolean showThinkingInitially() {
        return showThinkingInitially;
    }

    public ChatMessageBubble bubble() {
        return bubble;
    }

    public ChatMessageBubble ensureBubble(Supplier<ChatMessageBubble> factory) {
        if (bubble == null) {
            bubble = factory.get();
        }
        return bubble;
    }

    public void attachBubble(ChatMessageBubble bubble) {
        this.bubble = bubble;
    }

    public void completeStreaming(String text) {
        this.text = text == null ? "" : text;
        bubblePinned = false;
    }

    /**
     * 丢弃屏幕外、可重建的场景图，同时保留一个仍处于流式渲染中的气泡。
     */
    public void releaseBubbleIfRecreatable() {
        if (bubble == null || bubblePinned || !bubble.isRecreatable()) {
            return;
        }
        bubble.dispose();
        bubble = null;
    }

    public void dispose() {
        if (bubble != null) {
            bubble.dispose();
            bubble = null;
        }
    }

    /**
     * 新追加消息首次显示时返回 {@code true}；历史消息和后续复用始终返回
     * {@code false}，避免用户滚动时触发视口内容动画。
     */
    public boolean consumeEntranceFade() {
        if (!animateEntrance || entranceFadeConsumed) {
            return false;
        }
        entranceFadeConsumed = true;
        return true;
    }

}
