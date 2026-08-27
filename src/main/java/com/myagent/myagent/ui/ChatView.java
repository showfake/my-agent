package com.myagent.myagent.ui;

import com.myagent.myagent.i18n.I18n;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollBar;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

public final class ChatView extends VBox implements MessageViewRegistry {
    private static final Runnable NO_OP = () -> {
    };
    private static final Duration SCROLL_INTERVAL = Duration.millis(100);
    private static final double SELECTION_SCROLL_EDGE_ZONE = 72.0;

    private final Label title = new Label();
    private final ObservableList<ChatMessageEntry> messages = FXCollections.observableArrayList();
    private final ChatTranscriptView messagesScroll;
    // 只为外部持续更新的流式气泡保留 O(1) 反向定位，避免长对话每个 delta 扫描全部消息。
    private final Map<ChatMessageBubble, ChatMessageEntry> streamingEntries = new IdentityHashMap<>();
    private final ChatComposer composer = new ChatComposer();
    private final Button newConversationButton = new Button();
    private final AnimationTimer selectionAutoScrollTimer = new AnimationTimer() {
        @Override
        public void handle(long now) {
            applySelectionAutoScroll();
        }
    };
    // 复制按钮由每个 Markdown 气泡创建，tooltip 文案保存在视图层，语言切换后新气泡会使用新文案。
    private String codeCopyTooltip = "";
    private String thinkingText = "";
    private Runnable codeCopiedAction = NO_OP;
    private final PauseTransition scrollDelay = new PauseTransition(SCROLL_INTERVAL);
    private ScrollBar verticalScrollBar;
    private boolean scrollQueued = false;
    private boolean autoFollowBottom = true;
    private boolean applyingProgrammaticScroll = false;
    private boolean userScrollInteraction = false;
    private boolean userScrollRefreshQueued = false;
    private long lastScrollNanos = 0L;
    private double selectionDragSceneY = 0.0;
    private Runnable selectionRefreshAction = NO_OP;
    private boolean selectionAutoScrollActive = false;

    // 跨气泡选中协调状态：messageViews 按消息索引记录连续滚动面中的 MarkdownTextView，
    // activeSelectionFlows 跟踪已高亮选中的 flow，便于选区变化时精确复位。
    private final Map<Integer, MarkdownTextView> messageViews = new TreeMap<>();
    private final Set<SelectableTextFlow> activeSelectionFlows = new HashSet<>();
    private FlowRef selectionAnchor;
    private int selectionAnchorOffset;
    private boolean conversationSelectionDragging;
    private double lastSelectionSceneX;
    private double lastSelectionSceneY;

    public ChatView() {
        getStyleClass().add(StyleClasses.PAGE);
        messagesScroll = new ChatTranscriptView(
                messages,
                entry -> createBubble(
                        entry.roleClass(), entry.author(), entry.text(), entry.showThinkingInitially()),
                this);
        scrollDelay.setOnFinished(event -> {
            scrollQueued = false;
            applyScroll(false);
        });
        buildLayout();
    }

    public void setTexts(I18n i18n) {
        title.setText(i18n.text("chat.title"));
        composer.setTexts(i18n);
        newConversationButton.setText(i18n.text("chat.newConversation"));
        codeCopyTooltip = i18n.text("chat.copyCode");
        thinkingText = i18n.text("chat.thinking");
        if (messages.isEmpty()) {
            setStatus(i18n.text("chat.ready"));
        }
    }

    public void setOnSend(Runnable onSend) {
        composer.setOnSend(onSend);
    }

    public void setOnStop(Runnable onStop) {
        composer.setOnStop(onStop);
    }

    public void setOnNewConversation(Runnable onNewConversation) {
        newConversationButton.setOnAction(event -> onNewConversation.run());
    }

    public void setOnCodeCopied(Runnable codeCopiedAction) {
        this.codeCopiedAction = codeCopiedAction == null ? NO_OP : codeCopiedAction;
    }

    public String trimmedInputText() {
        return composer.trimmedInputText();
    }

    public void clearInput() {
        composer.clearInput();
    }

    public void setSendDisabled(boolean disabled) {
        composer.setStreaming(disabled);
    }

    public ChatMessageBubble addMessage(String roleClass, String author, String text) {
        return addMessage(roleClass, author, text, false);
    }

    public ChatMessageBubble addStreamingAssistantMessage(String author) {
        return addMessage("assistant", author, "", true);
    }

    /** 批量载入历史时只创建轻量条目；实际 Markdown 节点由可见的原生 ListCell 延迟构建。 */
    public void addMessageEntries(List<ChatMessageEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return;
        }
        messages.addAll(entries);
        scrollToBottom(true);
    }

    private ChatMessageBubble addMessage(String roleClass, String author, String text, boolean showThinking) {
        // 只有新追加的一轮对话才会播放入场淡入。已存储的历史通过 addMessageEntries 构建，
        // 在用户浏览密集对话时必须保持无动画；否则大量被回收的单元格会在一次手势中重叠启动过渡动画。
        ChatMessageEntry entry = new ChatMessageEntry(roleClass, author, text, showThinking, true);
        ChatMessageBubble bubble = createBubble(
                entry.roleClass(), entry.author(), entry.text(), entry.showThinkingInitially());
        entry.attachBubble(bubble);
        if (showThinking) {
            streamingEntries.put(bubble, entry);
        }
        appendEntry(entry);
        scrollToBottom(true);
        return bubble;
    }

    private void appendEntry(ChatMessageEntry entry) {
        messages.add(entry);
    }

    public void updateMessage(ChatMessageBubble bubble, String text) {
        bubble.setStreamingText(text);
        relayoutBubble(bubble);
    }

    public void updateMessageNow(ChatMessageBubble bubble, String text) {
        bubble.setText(text);
        ChatMessageEntry entry = streamingEntries.remove(bubble);
        if (entry != null) {
            // 把最终流式文本同步回条目，使转录模型与其持续挂载的 Markdown 视图保持一致。
            entry.completeStreaming(text);
        }
        relayoutBubble(bubble);
    }

    public void clearMessages() {
        clearConversationSelection();
        for (ChatMessageEntry entry : messages) {
            entry.dispose();
        }
        messages.clear();
        streamingEntries.clear();
        messageViews.clear();
        autoFollowBottom = true;
    }

    public void setStatus(String text) {
        composer.setStatus(text);
    }

    public boolean hasMessages() {
        return !messages.isEmpty();
    }

    private void buildLayout() {
        HBox header = new HBox(12, title, createSpacer(), newConversationButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add(StyleClasses.PAGE_HEADER);

        messagesScroll.getStyleClass().add(StyleClasses.MESSAGE_LIST);
        messagesScroll.setFocusTraversable(false);
        setupConversationSelection();
        messagesScroll.sceneProperty().addListener((observable, oldScene, newScene) ->
                Platform.runLater(this::resumeBottomScrollAfterListReady));
        messagesScroll.heightProperty().addListener((observable, oldHeight, newHeight) -> {
            if (oldHeight.doubleValue() <= 0.0 && newHeight.doubleValue() > 0.0) {
                Platform.runLater(this::resumeBottomScrollAfterListReady);
            }
        });
        messagesScroll.addEventFilter(ScrollEvent.SCROLL, event -> {
            userScrollInteraction = true;
            queueUserScrollRefresh();
        });
        VBox.setVgrow(messagesScroll, Priority.ALWAYS);

        newConversationButton.getStyleClass().add(StyleClasses.TOOLBAR_BUTTON);
        newConversationButton.setGraphic(com.myagent.myagent.ui.icons.Icons.icon(
                com.myagent.myagent.ui.icons.Icons.PLUS, 16));

        getChildren().addAll(
                header,
                new LayoutDivider(Orientation.HORIZONTAL),
                messagesScroll,
                composer);
    }

    private ChatMessageBubble createBubble(
            String roleClass,
            String author,
            String text,
            boolean showThinking) {
        return createBubble(roleClass, author, text, codeCopyTooltip, thinkingText, showThinking, codeCopiedAction, this::scrollToBottom);
    }

    private ChatMessageBubble createBubble(
            String roleClass,
            String author,
            String text,
            String codeCopyTooltip,
            String thinkingText,
            boolean showThinking,
            Runnable copiedAction,
            Runnable renderedAction) {
        return createBubble(
                roleClass,
                author,
                text,
                codeCopyTooltip,
                thinkingText,
                showThinking,
                copiedAction,
                renderedAction,
                selectionDragHandler());
    }

    private MarkdownTextView.SelectionDragHandler selectionDragHandler() {
        return new MarkdownTextView.SelectionDragHandler() {
            @Override
            public void onSelectionDrag(double sceneX, double sceneY, Runnable refreshSelection) {
                handleSelectionDrag(sceneX, sceneY, refreshSelection);
            }

            @Override
            public void onSelectionDragFinished() {
                finishSelectionDrag();
            }
        };
    }

    private ChatMessageBubble createBubble(
            String roleClass,
            String author,
            String text,
            String codeCopyTooltip,
            String thinkingText,
            boolean showThinking,
            Runnable copiedAction,
            Runnable renderedAction,
            MarkdownTextView.SelectionDragHandler selectionDragHandler) {
        return new ChatMessageBubble(
                roleClass,
                author,
                text,
                codeCopyTooltip,
                thinkingText,
                showThinking,
                copiedAction,
                renderedAction,
                selectionDragHandler,
                true);
    }

    private void relayoutBubble(ChatMessageBubble bubble) {
        if (!streamingEntries.containsKey(bubble) && bubble.getScene() == null) {
            return;
        }
        // 气泡自己会在实际完成 Markdown 渲染后请求贴底；这里只让当前虚拟单元重新测量，
        // 贴底是否继续由 autoFollowBottom 统一决定。
        bubble.requestLayout();
        messagesScroll.requestLayout();
    }

    private Region createSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private void scrollToBottom() {
        scrollToBottom(false);
    }

    private void scrollToBottom(boolean force) {
        if (force) {
            autoFollowBottom = true;
        }
        if (!force && !autoFollowBottom) {
            return;
        }
        long now = System.nanoTime();
        long intervalNanos = (long) (SCROLL_INTERVAL.toMillis() * 1_000_000L);
        if (!force && now - lastScrollNanos < intervalNanos) {
            if (!scrollQueued) {
                long remainingNanos = intervalNanos - (now - lastScrollNanos);
                scrollDelay.setDuration(Duration.millis(Math.max(1.0, remainingNanos / 1_000_000.0)));
                scrollQueued = true;
                scrollDelay.playFromStart();
            }
            return;
        }
        scrollDelay.stop();
        scrollQueued = false;
        applyScroll(force);
        lastScrollNanos = System.nanoTime();
    }

    private boolean shouldAutoScroll() {
        return messagesScroll.isAtBottom();
    }

    private void refreshAutoFollowAfterUserScroll() {
        autoFollowBottom = shouldAutoScroll();
        userScrollInteraction = false;
    }

    private void queueUserScrollRefresh() {
        if (userScrollRefreshQueued) {
            return;
        }
        userScrollRefreshQueued = true;
        Platform.runLater(() -> {
            userScrollRefreshQueued = false;
            refreshAutoFollowAfterUserScroll();
        });
    }

    private void handleSelectionDrag(double sceneX, double sceneY, Runnable refreshSelection) {
        selectionDragSceneY = sceneY;
        selectionRefreshAction = refreshSelection == null ? NO_OP : refreshSelection;
        autoFollowBottom = false;
        if (selectionAutoScrollDirection(sceneY, messagesScroll.localToScene(messagesScroll.getBoundsInLocal())) == 0.0) {
            selectionAutoScrollTimer.stop();
            selectionAutoScrollActive = false;
            return;
        }
        if (!selectionAutoScrollActive) {
            selectionAutoScrollActive = true;
            selectionAutoScrollTimer.start();
        }
    }

    private void finishSelectionDrag() {
        selectionAutoScrollTimer.stop();
        selectionAutoScrollActive = false;
        selectionRefreshAction = NO_OP;
    }

    private void applySelectionAutoScroll() {
        Bounds viewportBounds = messagesScroll.localToScene(messagesScroll.getBoundsInLocal());
        double direction = selectionAutoScrollDirection(selectionDragSceneY, viewportBounds);
        if (direction == 0.0) {
            finishSelectionDrag();
            return;
        }

        applyingProgrammaticScroll = true;
        try {
            messagesScroll.scrollOneUnit(direction);
        } finally {
            Platform.runLater(() -> applyingProgrammaticScroll = false);
        }
        // 原生 ListView 会在滚动条偏移后重新布局虚拟单元；在下一帧刷新，
        // 使选区端点跟随被按住鼠标位置下新露出的文本。
        Platform.runLater(selectionRefreshAction);
    }

    static double selectionAutoScrollDirection(double sceneY, Bounds viewportBounds) {
        if (viewportBounds == null) {
            return 0.0;
        }
        double topEdge = viewportBounds.getMinY() + SELECTION_SCROLL_EDGE_ZONE;
        double bottomEdge = viewportBounds.getMaxY() - SELECTION_SCROLL_EDGE_ZONE;
        if (sceneY < topEdge) {
            return -1.0;
        }
        return sceneY > bottomEdge ? 1.0 : 0.0;
    }

    private ScrollBar findVerticalScrollBar() {
        return messagesScroll.verticalScrollBar();
    }

    private void bindVerticalScrollBar() {
        ScrollBar bar = findVerticalScrollBar();
        if (bar == null || bar == verticalScrollBar) {
            return;
        }
        verticalScrollBar = bar;
        autoFollowBottom = autoFollowBottom || shouldAutoScroll();
        bar.setOnMousePressed(event -> userScrollInteraction = true);
        bar.setOnMouseReleased(event -> {
            autoFollowBottom = messagesScroll.isAtBottom();
            userScrollInteraction = false;
        });
        bar.valueProperty().addListener((observable, oldValue, newValue) -> {
            if (applyingProgrammaticScroll) {
                return;
            }
            if (userScrollInteraction) {
                autoFollowBottom = messagesScroll.isAtBottom();
                return;
            }
            // 非用户触发的虚拟列表重算只允许恢复贴底，不把流式内容增高误判为用户离开底部。
            if (messagesScroll.isAtBottom()) {
                autoFollowBottom = true;
            }
        });
    }

    private void resumeBottomScrollAfterListReady() {
        bindVerticalScrollBar();
        if (autoFollowBottom && !messages.isEmpty()) {
            scrollToBottom(true);
        }
    }

    private void applyScroll(boolean force) {
        if (force) {
            autoFollowBottom = true;
        }
        if (!force && !autoFollowBottom) {
            return;
        }
        if (messages.isEmpty()) {
            return;
        }
        if (messagesScroll.getScene() == null) {
            return;
        }
        bindVerticalScrollBar();
        applyingProgrammaticScroll = true;
        try {
            if (force) {
                messagesScroll.scrollToBottom();
            } else {
                // 流式 Markdown 高度变化时只修正 scrollbar value，不能再次 scrollTo(last)。
                messagesScroll.keepAtBottom();
            }
        } finally {
            Platform.runLater(() -> applyingProgrammaticScroll = false);
        }
    }

    // ---- 跨气泡选中协调 ---------------------------------------------------

    @Override
    public void register(int messageIndex, MarkdownTextView view) {
        messageViews.put(messageIndex, view);
    }

    @Override
    public void unregister(int messageIndex) {
        MarkdownTextView removed = messageViews.remove(messageIndex);
        if (removed != null) {
            for (SelectableTextFlow flow : removed.selectableTextFlows()) {
                flow.clearSelection();
                activeSelectionFlows.remove(flow);
            }
        }
    }

    /**
     * 在消息列表上安装跨气泡选中的鼠标与键盘处理。坐标统一用场景坐标，命中测试会遍历当前
     * 所有已挂载气泡的 flow，因此一次拖拽就能从一条消息连续选到另一条，突破单气泡限制。
     */
    private void setupConversationSelection() {
        messagesScroll.setFocusTraversable(true);
        messagesScroll.addEventFilter(MouseEvent.MOUSE_PRESSED, this::handleConversationSelectionPress);
        messagesScroll.addEventFilter(MouseEvent.MOUSE_DRAGGED, this::handleConversationSelectionDrag);
        messagesScroll.addEventFilter(MouseEvent.MOUSE_RELEASED, this::handleConversationSelectionRelease);
        messagesScroll.addEventHandler(KeyEvent.KEY_PRESSED, this::handleConversationSelectionKey);
        messagesScroll.focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            // 拖拽过程中可能短暂切走焦点，等释放后再清，避免把正在拖选的选区抹掉。
            if (!isFocused && !conversationSelectionDragging) {
                clearConversationSelection();
            }
        });
    }

    private void handleConversationSelectionPress(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || shouldIgnoreSelectionTarget(event)) {
            return;
        }
        HitResult hit = hitTestFlow(event.getSceneX(), event.getSceneY());
        if (hit == null) {
            clearConversationSelection();
            event.consume();
            return;
        }
        selectionAnchor = hit.ref;
        selectionAnchorOffset = hit.offset;
        conversationSelectionDragging = true;
        messagesScroll.requestFocus();
        applyConversationSelection(selectionAnchor, selectionAnchorOffset, selectionAnchor, selectionAnchorOffset);
        event.consume();
    }

    private void handleConversationSelectionDrag(MouseEvent event) {
        if (!conversationSelectionDragging || !event.isPrimaryButtonDown()) {
            return;
        }
        lastSelectionSceneX = event.getSceneX();
        lastSelectionSceneY = event.getSceneY();
        HitResult hit = hitTestFlow(lastSelectionSceneX, lastSelectionSceneY);
        if (hit != null) {
            applyConversationSelection(selectionAnchor, selectionAnchorOffset, hit.ref, hit.offset);
        }
        // 拖到视口边缘时让列表自动滚动，并在滚动后按最新鼠标位置重算选区端点。
        handleSelectionDrag(lastSelectionSceneX, lastSelectionSceneY, () -> {
            HitResult refreshed = hitTestFlow(lastSelectionSceneX, lastSelectionSceneY);
            if (refreshed != null) {
                applyConversationSelection(selectionAnchor, selectionAnchorOffset, refreshed.ref, refreshed.offset);
            }
        });
        event.consume();
    }

    private void handleConversationSelectionRelease(MouseEvent event) {
        if (!conversationSelectionDragging) {
            return;
        }
        conversationSelectionDragging = false;
        finishSelectionDrag();
        event.consume();
    }

    private void handleConversationSelectionKey(KeyEvent event) {
        if (event.isShortcutDown() && event.getCode() == KeyCode.C) {
            String text = selectedConversationText();
            if (!text.isEmpty()) {
                putClipboard(text);
                event.consume();
            }
        }
    }

    private boolean shouldIgnoreSelectionTarget(MouseEvent event) {
        Node node = event.getPickResult().getIntersectedNode();
        while (node != null) {
            // ScrollBar 的实际命中节点通常是 thumb、track 或 arrow，而不是
            // ScrollBar 本身。若只检查 event.getTarget()，点击滚动条会被
            // 对话选区过滤器当成空白区域处理，进而产生一次额外的滚动偏移。
            if (node instanceof ScrollBar) {
                return true;
            }
            if (node instanceof Button) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    private HitResult hitTestFlow(double sceneX, double sceneY) {
        for (FlowRef ref : orderedFlowRefs()) {
            Bounds bounds = ref.flow.localToScene(ref.flow.getBoundsInLocal());
            if (bounds.contains(sceneX, sceneY)) {
                int offset = ref.flow.insertionIndexAtScene(sceneX, sceneY);
                return new HitResult(ref, offset);
            }
        }
        return null;
    }

    private List<FlowRef> orderedFlowRefs() {
        List<FlowRef> refs = new ArrayList<>();
        for (Map.Entry<Integer, MarkdownTextView> entry : messageViews.entrySet()) {
            for (SelectableTextFlow flow : entry.getValue().selectableTextFlows()) {
                refs.add(new FlowRef(entry.getKey(), entry.getValue(), flow));
            }
        }
        return refs;
    }

    private void applyConversationSelection(FlowRef anchor, int anchorOffset, FlowRef current, int currentOffset) {
        List<FlowRef> refs = orderedFlowRefs();
        int anchorIndex = indexOfFlow(refs, anchor.flow);
        int currentIndex = indexOfFlow(refs, current.flow);
        if (anchorIndex < 0 || currentIndex < 0) {
            clearConversationSelection();
            return;
        }
        int start = Math.min(anchorIndex, currentIndex);
        int end = Math.max(anchorIndex, currentIndex);
        Set<SelectableTextFlow> nextSelected = new HashSet<>();
        for (int i = 0; i < refs.size(); i++) {
            SelectableTextFlow flow = refs.get(i).flow;
            if (i < start || i > end) {
                flow.clearSelection();
                continue;
            }
            if (anchorIndex == currentIndex) {
                flow.selectRange(Math.min(anchorOffset, currentOffset), Math.max(anchorOffset, currentOffset));
            } else if (i == anchorIndex) {
                if (anchorIndex < currentIndex) {
                    flow.selectRange(anchorOffset, flow.textLength());
                } else {
                    flow.selectRange(0, anchorOffset);
                }
            } else if (i == currentIndex) {
                if (anchorIndex < currentIndex) {
                    flow.selectRange(0, currentOffset);
                } else {
                    flow.selectRange(currentOffset, flow.textLength());
                }
            } else {
                flow.selectRange(0, flow.textLength());
            }
            if (flow.hasSelection()) {
                nextSelected.add(flow);
            }
        }
        for (SelectableTextFlow flow : activeSelectionFlows) {
            if (!nextSelected.contains(flow)) {
                flow.clearSelection();
            }
        }
        activeSelectionFlows.clear();
        activeSelectionFlows.addAll(nextSelected);
    }

    private int indexOfFlow(List<FlowRef> refs, SelectableTextFlow flow) {
        for (int i = 0; i < refs.size(); i++) {
            if (refs.get(i).flow == flow) {
                return i;
            }
        }
        return -1;
    }

    private void clearConversationSelection() {
        for (MarkdownTextView view : messageViews.values()) {
            for (SelectableTextFlow flow : view.selectableTextFlows()) {
                flow.clearSelection();
            }
        }
        activeSelectionFlows.clear();
        selectionAnchor = null;
        conversationSelectionDragging = false;
    }

    /**
     * 按消息顺序拼接选中的文本：同一消息内的 flow 用换行连接，不同消息之间用空行分隔，
     * 与单消息内跨段落的复制格式保持一致。
     */
    private String selectedConversationText() {
        StringBuilder result = new StringBuilder();
        StringBuilder currentMessage = null;
        int currentMessageIndex = -1;
        for (FlowRef ref : orderedFlowRefs()) {
            SelectableTextFlow flow = ref.flow;
            if (!flow.hasSelection()) {
                continue;
            }
            if (ref.messageIndex != currentMessageIndex) {
                if (currentMessage != null) {
                    if (result.length() > 0) {
                        result.append("\n\n");
                    }
                    result.append(currentMessage);
                }
                currentMessage = new StringBuilder();
                currentMessageIndex = ref.messageIndex;
            }
            if (currentMessage.length() > 0) {
                currentMessage.append("\n");
            }
            currentMessage.append(flow.selectedText());
        }
        if (currentMessage != null) {
            if (result.length() > 0) {
                result.append("\n\n");
            }
            result.append(currentMessage);
        }
        return result.toString();
    }

    private void putClipboard(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static final class FlowRef {
        final int messageIndex;
        final MarkdownTextView view;
        final SelectableTextFlow flow;

        FlowRef(int messageIndex, MarkdownTextView view, SelectableTextFlow flow) {
            this.messageIndex = messageIndex;
            this.view = view;
            this.flow = flow;
        }
    }

    private static final class HitResult {
        final FlowRef ref;
        final int offset;

        HitResult(FlowRef ref, int offset) {
            this.ref = ref;
            this.offset = offset;
        }
    }
}
