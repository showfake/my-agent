package com.myagent.myagent.ui;

interface ChatMessageBubbleFactory {
    ChatMessageBubble create(
            String roleClass,
            String author,
            String text,
            String codeCopyTooltip,
            String thinkingText,
            boolean showThinking,
            Runnable copiedAction,
            Runnable renderedAction,
            MarkdownTextView.SelectionDragHandler selectionDragHandler);
}
