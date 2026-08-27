package com.myagent.myagent.ui;

import javafx.animation.PauseTransition;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ChatMessageBubble extends VBox {
    /** 与控制器合并窗口保持一致，避免出现 30ms + 45ms 的双重可感知延迟。 */
    private static final Duration STREAM_RENDER_INTERVAL = Duration.millis(30);
    private static final long STREAM_RENDER_INTERVAL_NANOS = (long) (STREAM_RENDER_INTERVAL.toMillis() * 1_000_000L);
    private static final Runnable NO_OP = () -> {
    };

    private final MarkdownTextView body;
    private final boolean selectionManagedExternally;
    private final ChatThinkingIndicator thinkingIndicator;
    /**
     * 流式正文尾部的细光标。它独立于 Markdown 节点，避免每个 token 都重建一个
     * 文本节点；生成结束、停止或失败时统一隐藏，保持消息最终形态干净。
     */
    private final Label streamingCursor = new Label("▍");
    private final Timeline cursorPulse = new Timeline(
            new KeyFrame(Duration.ZERO, event -> streamingCursor.setOpacity(1.0)),
            new KeyFrame(Duration.millis(520), event -> streamingCursor.setOpacity(0.25)),
            new KeyFrame(Duration.millis(1040), event -> streamingCursor.setOpacity(1.0)));
    private final PauseTransition renderDelay = new PauseTransition(STREAM_RENDER_INTERVAL);
    private final Runnable renderedAction;
    /**
     * 结构化附件按 actionId 去重。模型文本不参与这里的判断；同一个 UI Action 即使因
     * JavaFX ACK 丢失而重放，也只会对应一个 Node 实例。
     */
    private final Map<String, Node> attachmentsByActionId = new LinkedHashMap<>();
    private String pendingText = "";
    private long lastStreamRenderNanos = 0L;
    private boolean renderQueued = false;
    private boolean recreatable = true;

    public ChatMessageBubble(
            String roleClass,
            String author,
            String text,
            String codeCopyTooltip,
            Runnable copiedAction,
            Runnable renderedAction) {
        this(roleClass, author, text, codeCopyTooltip, "", false, copiedAction, renderedAction);
    }

    public ChatMessageBubble(
            String roleClass,
            String author,
            String text,
            String codeCopyTooltip,
            String thinkingText,
            boolean showThinking,
            Runnable copiedAction,
            Runnable renderedAction) {
        this(roleClass, author, text, codeCopyTooltip, thinkingText, showThinking, copiedAction, renderedAction, null, false);
    }

    public ChatMessageBubble(
            String roleClass,
            String author,
            String text,
            String codeCopyTooltip,
            String thinkingText,
            boolean showThinking,
            Runnable copiedAction,
            Runnable renderedAction,
            MarkdownTextView.SelectionDragHandler selectionDragHandler) {
        this(roleClass, author, text, codeCopyTooltip, thinkingText, showThinking, copiedAction, renderedAction, selectionDragHandler, false);
    }

    public ChatMessageBubble(
            String roleClass,
            String author,
            String text,
            String codeCopyTooltip,
            String thinkingText,
            boolean showThinking,
            Runnable copiedAction,
            Runnable renderedAction,
            MarkdownTextView.SelectionDragHandler selectionDragHandler,
            boolean selectionManagedExternally) {
        this.renderedAction = renderedAction == null ? NO_OP : renderedAction;
        this.selectionManagedExternally = selectionManagedExternally;
        boolean userMessage = "user".equals(roleClass);
        // 气泡内部统一左对齐；用户消息靠右由外层 HBox 的 CENTER_RIGHT 控制
        setAlignment(Pos.TOP_LEFT);
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);

        Label authorLabel = new Label(author);
        authorLabel.getStyleClass().add(StyleClasses.MESSAGE_AUTHOR);
        // 用户消息不显示作者标签（气泡样式不需要"你"），助手消息正常显示
        if (userMessage) {
            authorLabel.setVisible(false);
            authorLabel.setManaged(false);
        } else {
            authorLabel.setMaxWidth(Double.MAX_VALUE);
            authorLabel.setAlignment(Pos.CENTER_LEFT);
        }

        body = new MarkdownTextView(text, codeCopyTooltip, copiedAction, selectionDragHandler, selectionManagedExternally);
        body.setMinWidth(0);
        body.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(body, Priority.NEVER);

        thinkingIndicator = showThinking ? new ChatThinkingIndicator(thinkingText) : null;
        streamingCursor.getStyleClass().add("streaming-cursor");
        streamingCursor.setManaged(false);
        streamingCursor.setVisible(false);
        cursorPulse.setCycleCount(Animation.INDEFINITE);
        pendingText = text;
        renderDelay.setOnFinished(event -> {
            renderQueued = false;
            renderPendingText();
        });

        if (thinkingIndicator == null) {
            getChildren().addAll(authorLabel, body, streamingCursor);
        } else {
            getChildren().addAll(authorLabel, thinkingIndicator, body, streamingCursor);
        }
        getStyleClass().addAll("message-bubble", roleClass);
        setThinkingVisible(showThinking);
    }

    public void setText(String text) {
        pendingText = text;
        renderDelay.stop();
        renderQueued = false;
        setThinkingVisible(false);
        setStreamingCursorVisible(false);
        renderFinalText();
    }

    public void setStreamingText(String text) {
        pendingText = text;
        if (text != null && !text.isEmpty()) {
            setThinkingVisible(false);
            setCache(false);
        }
        setStreamingCursorVisible(true);
        long now = System.nanoTime();
        if (lastStreamRenderNanos == 0L || now - lastStreamRenderNanos >= STREAM_RENDER_INTERVAL_NANOS) {
            renderDelay.stop();
            renderQueued = false;
            renderPendingText();
            return;
        }
        if (!renderQueued) {
            // 流式 token 往往比 JavaFX 重建 Markdown 节点更快；这里合并刷新，保护 UI 线程不卡顿。
            // 只排一个近期开刷任务，既避免无限积压，也保证持续输出时气泡仍然在推进。
            long remainingNanos = STREAM_RENDER_INTERVAL_NANOS - (now - lastStreamRenderNanos);
            renderDelay.setDuration(Duration.millis(Math.max(1.0, remainingNanos / 1_000_000.0)));
            renderQueued = true;
            renderDelay.playFromStart();
        }
    }

    public void addAttachment(Node attachment) {
        attachNode(attachment);
    }

    public Node addAttachment(String actionId, Node attachment) {
        String normalizedActionId = requireActionId(actionId);
        Node existing = attachmentsByActionId.get(normalizedActionId);
        if (existing != null) {
            return existing;
        }
        attachmentsByActionId.put(normalizedActionId, attachment);
        attachNode(attachment);
        return attachment;
    }

    public Node replayAttachment(String actionId) {
        Node attachment = attachmentsByActionId.get(requireActionId(actionId));
        if (attachment == null) {
            return null;
        }
        // remove + add 触发一次新的场景图挂载和布局，但复用原 Node，避免重试生成第二张卡片。
        getChildren().remove(attachment);
        attachNode(attachment);
        return attachment;
    }

    public boolean hasAttachment(String actionId) {
        return attachmentsByActionId.containsKey(requireActionId(actionId));
    }

    private void attachNode(Node attachment) {
        setThinkingVisible(false);
        setStreamingCursorVisible(false);
        setCache(false);
        // 附件是临时性的交互控件，不属于持久化的 Markdown。虚拟单元格回收时让该气泡保持
        // 存活，以免这些控件消失。
        recreatable = false;
        getChildren().add(attachment);
        // 工具卡片会在消息气泡已经创建后异步追加；追加后要重新滚到底部，避免新卡片只露出一截。
        renderedAction.run();
    }

    private String requireActionId(String actionId) {
        String normalized = actionId == null ? "" : actionId.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("actionId 不能为空");
        }
        return normalized;
    }

    public void dispose() {
        renderDelay.stop();
        cursorPulse.stop();
        if (thinkingIndicator != null) {
            thinkingIndicator.dispose();
        }
    }

    public MarkdownTextView getBody() {
        return body;
    }

    boolean isRecreatable() {
        return recreatable;
    }

    private void renderPendingText() {
        boolean rendered = body.setStreamingText(pendingText);
        lastStreamRenderNanos = System.nanoTime();
        if (rendered) {
            renderedAction.run();
        }
    }

    private void renderFinalText() {
        boolean rendered = body.completeText(pendingText);
        lastStreamRenderNanos = System.nanoTime();
        if (rendered) {
            renderedAction.run();
        }
    }

    private void setThinkingVisible(boolean visible) {
        if (thinkingIndicator != null) {
            thinkingIndicator.setActive(visible);
        }
    }

    private void setStreamingCursorVisible(boolean visible) {
        streamingCursor.setManaged(visible);
        streamingCursor.setVisible(visible);
        if (visible) {
            cursorPulse.play();
        } else {
            cursorPulse.stop();
            streamingCursor.setOpacity(1.0);
        }
    }
}
