package com.myagent.myagent.ui;

/**
 * 由 ChatView 实现，供虚拟化的 ListCell 在气泡进入/离开可见区域时登记或注销其
 * MarkdownTextView，使跨气泡选中协调器能在任意时刻拿到按消息顺序排列的可见视图。
 */
interface MessageViewRegistry {
    void register(int messageIndex, MarkdownTextView view);

    void unregister(int messageIndex);
}
