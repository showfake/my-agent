package com.myagent.myagent.ui;

import javafx.geometry.Pos;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.text.Text;
import org.commonmark.ext.gfm.tables.TableBlock;
import org.commonmark.ext.gfm.tables.TableBody;
import org.commonmark.ext.gfm.tables.TableCell;
import org.commonmark.ext.gfm.tables.TableHead;
import org.commonmark.ext.gfm.tables.TableRow;
import org.commonmark.ext.gfm.tables.TablesExtension;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.ListItem;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.ThematicBreak;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.awt.Desktop;
import java.net.URI;
import java.util.regex.Pattern;

public final class MarkdownTextView extends VBox {
    private static final String BLOCK_SIGNATURE_KEY = "markdown-block-signature";
    private static final Runnable NO_OP = () -> {
    };
    private static final SelectionDragHandler NO_SELECTION_DRAG_HANDLER = new SelectionDragHandler() {
        @Override
        public void onSelectionDrag(double sceneX, double sceneY, Runnable refreshSelection) {
        }

        @Override
        public void onSelectionDragFinished() {
        }
    };
    private static final Pattern HEADING_LINE = Pattern.compile("^#{1,6} .+");
    private static final Pattern BULLET_LINE = Pattern.compile("^[-*+] .+");
    private static final Pattern ORDERED_LINE = Pattern.compile("^\\d+[.)] .+");
    private static final Pattern THEMATIC_BREAK_LINE = Pattern.compile("^(-{3,}|\\*{3,}|_{3,})$");
    private static final Pattern BLOCK_QUOTE_LINE = Pattern.compile("^> ?.+");
    /** CommonMark fences are line-oriented; matching only a raw ``` substring breaks on inline code. */
    private static final Pattern FENCE_LINE = Pattern.compile("^\\s*(`{3,}|~{3,}).*$" );
    private static final int VARIATION_SELECTOR_16 = 0xFE0F;
    private static final int ZERO_WIDTH_JOINER = 0x200D;
    private static final int COMBINING_ENCLOSING_KEYCAP = 0x20E3;

    private final String codeCopyTooltip;
    private final Runnable copiedAction;
    private final SelectionDragHandler selectionDragHandler;
    private final boolean selectionManagedExternally;
    private String renderedMarkdown = "";
    private String streamingFullText = "";
    private int committedLength = 0;
    private boolean streamingActive = false;
    private SelectableTextFlow tailFlow;
    private DocumentSelectionState documentSelection;
    private List<SelectableTextFlow> selectableTextFlowCache;

    public MarkdownTextView(String markdown, String codeCopyTooltip, Runnable copiedAction) {
        this(markdown, codeCopyTooltip, copiedAction, NO_SELECTION_DRAG_HANDLER);
    }

    public MarkdownTextView(
            String markdown,
            String codeCopyTooltip,
            Runnable copiedAction,
            SelectionDragHandler selectionDragHandler) {
        this(markdown, codeCopyTooltip, copiedAction, selectionDragHandler, false);
    }

    public MarkdownTextView(
            String markdown,
            String codeCopyTooltip,
            Runnable copiedAction,
            SelectionDragHandler selectionSource,
            boolean selectionManagedExternally) {
        this.codeCopyTooltip = codeCopyTooltip == null ? "" : codeCopyTooltip;
        this.copiedAction = copiedAction == null ? NO_OP : copiedAction;
        this.selectionDragHandler = selectionSource == null ? NO_SELECTION_DRAG_HANDLER : selectionSource;
        this.selectionManagedExternally = selectionManagedExternally;
        getStyleClass().add(StyleClasses.MARKDOWN_BODY);
        // 跨气泡选中时由 ChatView 统一协调，这里不让单个视图抢焦点，否则复制快捷键会落到别处。
        setFocusTraversable(!selectionManagedExternally);
        setFillWidth(true);
        setMinWidth(0);
        if (!selectionManagedExternally) {
            addDocumentSelectionHandlers();
        }
        setMarkdown(markdown);
    }

    public boolean setMarkdown(String markdown) {
        String source = normalize(markdown);
        if (source.equals(renderedMarkdown)) {
            return false;
        }
        if (streamingActive && source.equals(streamingFullText)) {
            finishStreamingInternal();
            renderedMarkdown = source;
            return true;
        }
        resetStreamingState();
        // 历史消息创建气泡时先批量预热 Emoji，避免每个图片节点分别遍历资源 ZIP。
        EmojiImageNode.preload(emojiSequences(source));
        renderedMarkdown = source;
        streamingFullText = source;
        committedLength = source.length();
        invalidateSelectableTextFlowCache();
        getChildren().clear();
        if (source.isEmpty()) {
            return true;
        }

        // Markdown 语法识别交给 CommonMark；这里只把已知 AST 节点映射成符合桌面主题的紧凑 JavaFX 控件。
        renderDocumentWithDiff(MarkdownBlockParser.parseBlocks(source), this);
        return true;
    }

    /**
     * 流式追加文本：已固化块不再重建，仅更新尾部 Text 节点；遇到段落/列表/代码块边界时增量提交 Markdown 块。
     */
    public boolean setStreamingText(String markdown) {
        String source = normalize(markdown);
        streamingActive = true;
        if (source.equals(streamingFullText)) {
            return false;
        }
        if (needsStreamingReset(source)) {
            resetStreamingLayout(source);
        }
        streamingFullText = source;
        advanceCommits(source);
        updateTail(source.substring(committedLength));
        return true;
    }

    /**
     * 流式结束：提交剩余尾部为 Markdown 块，避免整段 clear 重建造成结束闪屏。
     */
    public boolean completeText(String markdown) {
        String source = normalize(markdown);
        if (streamingActive) {
            if (!source.equals(streamingFullText)) {
                setStreamingText(source);
            }
            boolean changed = !source.equals(renderedMarkdown);
            finishStreamingInternal();
            renderedMarkdown = source;
            return changed;
        }
        return setMarkdown(source);
    }

    private void resetStreamingLayout(String source) {
        resetStreamingState();
        streamingActive = true;
        streamingFullText = source;
        committedLength = 0;
        invalidateSelectableTextFlowCache();
        getChildren().clear();
        advanceCommits(source);
        updateTail(source.substring(committedLength));
    }

    private boolean needsStreamingReset(String source) {
        if (!streamingActive && !getChildren().isEmpty() && tailFlow == null) {
            return true;
        }
        if (committedLength == 0) {
            return false;
        }
        if (source.length() < committedLength) {
            return true;
        }
        String committedPrefix = streamingFullText.substring(0, committedLength);
        return !source.startsWith(committedPrefix);
    }

    private void resetStreamingState() {
        streamingActive = false;
        streamingFullText = "";
        committedLength = 0;
        removeTail();
    }

    private void advanceCommits(String source) {
        removeTail();
        // 先推进到本次能稳定提交的最终边界，避免对每个中间 commit 点都整体重渲染。
        int finalEnd = committedLength;
        while (true) {
            int nextEnd = findNextCommitEnd(finalEnd, source);
            if (nextEnd <= finalEnd) {
                break;
            }
            finalEnd = nextEnd;
        }
        if (finalEnd > committedLength) {
            commitPrefix(source, finalEnd);
            committedLength = finalEnd;
        }
    }

    private void finishStreamingInternal() {
        removeTail();
        if (committedLength < streamingFullText.length()) {
            commitPrefix(streamingFullText, streamingFullText.length());
            committedLength = streamingFullText.length();
        }
        streamingActive = false;
    }

    private int findNextCommitEnd(int from, String text) {
        if (from >= text.length()) {
            return from;
        }
        int fenceEnd = findClosedFenceEnd(text, from);
        if (fenceEnd > from) {
            return fenceEnd;
        }
        int paragraphBreak = text.indexOf("\n\n", from);
        if (paragraphBreak >= 0) {
            int end = paragraphBreak + 2;
            if (!isInsideFencedCodeBlock(text, end)) {
                return end;
            }
        }
        int lineEnd = text.indexOf('\n', from);
        if (lineEnd > from) {
            String line = text.substring(from, lineEnd);
            if (isCompletableLine(line) && !isInsideFencedCodeBlock(text, lineEnd + 1)) {
                return lineEnd + 1;
            }
        }
        return from;
    }

    private boolean isInsideFencedCodeBlock(String text, int position) {
        int fences = 0;
        int lineStart = 0;
        while (lineStart < position) {
            int lineEnd = text.indexOf('\n', lineStart);
            if (lineEnd < 0 || lineEnd > position) {
                lineEnd = Math.min(position, text.length());
            }
            String line = text.substring(lineStart, lineEnd);
            if (FENCE_LINE.matcher(line).matches()) {
                fences++;
            }
            if (lineEnd >= position || lineEnd >= text.length()) {
                break;
            }
            lineStart = lineEnd + 1;
        }
        return fences % 2 == 1;
    }

    /** Returns the end offset of a complete fenced block starting at {@code from}, or {@code from}. */
    private int findClosedFenceEnd(String text, int from) {
        int lineEnd = text.indexOf('\n', from);
        int firstEnd = lineEnd < 0 ? text.length() : lineEnd;
        String opening = text.substring(from, firstEnd);
        java.util.regex.Matcher matcher = FENCE_LINE.matcher(opening);
        if (!matcher.matches()) {
            return from;
        }
        String marker = matcher.group(1);
        char fenceChar = marker.charAt(0);
        int minimumLength = marker.length();
        int cursor = firstEnd < text.length() ? firstEnd + 1 : firstEnd;
        while (cursor < text.length()) {
            int end = text.indexOf('\n', cursor);
            if (end < 0) {
                end = text.length();
            }
            String line = text.substring(cursor, end).stripLeading();
            int count = 0;
            while (count < line.length() && line.charAt(count) == fenceChar) {
                count++;
            }
            if (count >= minimumLength && line.substring(count).trim().isEmpty()) {
                return end < text.length() ? end + 1 : end;
            }
            cursor = end < text.length() ? end + 1 : end;
        }
        return from;
    }

    private boolean isCompletableLine(String line) {
        if (line.isEmpty()) {
            return false;
        }
        return HEADING_LINE.matcher(line).matches()
                || BULLET_LINE.matcher(line).matches()
                || ORDERED_LINE.matcher(line).matches()
                || THEMATIC_BREAK_LINE.matcher(line).matches()
                || BLOCK_QUOTE_LINE.matcher(line).matches();
    }

    /**
     * 以 source 的 [0, end] 完整前缀重新解析（而不是只解析某个被切出的子串），
     * 这样列表的缩进层级、有序列表的编号、代码块的开闭都能看到完整上下文，
     * 不会被切成片段后当成「新列表从头开始」。解析后整体重渲染已提交部分；
     * 流式期间内容仍在变化，整体重渲染比逐块增量更简单且不会漏渲染列表内新增项。
     */
    private void commitPrefix(String source, int end) {
        if (end <= 0) {
            return;
        }
        // OllamaFX 风格：先按完整前缀解析，再按 block signature 同步 children。
        // 未变化的 JavaFX Node 原地保留，避免流式期间整棵 Markdown 子树反复销毁/创建。
        String prefix = source.substring(0, end);
        renderDocumentWithDiff(MarkdownBlockParser.parseBlocks(prefix), this);
    }

    /**
     * 将 CommonMark 顶层 block 渲染到临时容器，再与当前 children 按签名做最小同步。
     * 临时容器只承载本轮候选节点；稳定节点会被复用，避免清空父容器导致 VirtualFlow
     * 重新测量整条消息和滚动位置抖动。
     */
    private void renderDocumentWithDiff(List<MarkdownBlock> blocks, Pane target) {
        List<Node> current = target.getChildren();
        List<Node> next = new ArrayList<>();
        for (MarkdownBlock block : blocks) {
            String signature = block.signature();
            if (block.singleVisualNode()
                    && next.size() < current.size()
                    && canReuseOrUpdate(current.get(next.size()), block)) {
                // 最常见的段落/标题/代码块路径：签名命中时完全不创建候选 Node。
                next.add(current.get(next.size()));
            } else {
                VBox candidate = new VBox();
                candidate.setFillWidth(true);
                renderMarkdownBlock(block, candidate);
                int before = candidate.getChildren().size();
                for (int i = 0; i < before; i++) {
                    Node created = candidate.getChildren().get(i);
                    created.getProperties().put(BLOCK_SIGNATURE_KEY, signature + ":" + i);
                    next.add(created);
                }
                candidate.getChildren().clear();
            }
        }
        while (current.size() > next.size()) {
            current.remove(current.size() - 1);
        }
        for (int i = 0; i < next.size(); i++) {
            if (i < current.size()) {
                if (current.get(i) != next.get(i)) {
                    current.set(i, next.get(i));
                }
            } else {
                current.add(next.get(i));
            }
        }
        invalidateSelectableTextFlowCache();
    }

    private boolean canReuseOrUpdate(Node existing, MarkdownBlock block) {
        String nextSignature = block.signature() + ":0";
        if (nextSignature.equals(existing.getProperties().get(BLOCK_SIGNATURE_KEY))) {
            return true;
        }
        if (block.kind() == MarkdownBlock.Kind.CODE && existing instanceof CodeBlockCard card) {
            card.updateCode(block.code(), block.language());
            existing.getProperties().put(BLOCK_SIGNATURE_KEY, nextSignature);
            return true;
        }
        return false;
    }

    private void renderMarkdownBlock(MarkdownBlock block, Pane target) {
        if (block.kind() == MarkdownBlock.Kind.CODE) {
            target.getChildren().add(new CodeBlockCard(
                    block.code(), block.language(), codeCopyTooltip, copiedAction, selectionManagedExternally));
            return;
        }
        renderBlock(block.astNode(), target, 0);
    }

    static boolean isSingleVisualBlockType(org.commonmark.node.Node node) {
        return node instanceof Paragraph
                || node instanceof Heading
                || node instanceof ThematicBreak
                || node instanceof FencedCodeBlock
                || node instanceof IndentedCodeBlock
                || node instanceof BlockQuote
                || node instanceof TableBlock
                || node instanceof HtmlBlock;
    }

    private void updateTail(String tail) {
        if (tail.isEmpty()) {
            removeTail();
            return;
        }
        if (tailFlow == null) {
            tailFlow = createSelectableTextFlow();
            tailFlow.getStyleClass().addAll("markdown-line", "markdown-paragraph", "markdown-stream-tail");
            tailFlow.setMinWidth(0);
            tailFlow.setMaxWidth(Double.MAX_VALUE);
            invalidateSelectableTextFlowCache();
            getChildren().add(tailFlow);
        }
        tailFlow.clearText();
        appendStreamingTail(tailFlow, tail);
    }

    private void removeTail() {
        if (tailFlow != null) {
            invalidateSelectableTextFlowCache();
            getChildren().remove(tailFlow);
            tailFlow = null;
        }
    }

    private String normalize(String markdown) {
        return markdown == null ? "" : markdown.replace("\r\n", "\n").replace('\r', '\n');
    }

    private void addDocumentSelectionHandlers() {
        documentSelection = new DocumentSelectionState();
        addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            SelectableTextFlow flow = selectableTextFlowAt(event);
            if (flow == null) {
                clearDocumentSelection();
                return;
            }
            requestFocus();
            int offset = flow.insertionIndexAtScene(event.getSceneX(), event.getSceneY());
            documentSelection.start(flow, offset);
            event.consume();
        });
        addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (!event.isPrimaryButtonDown() || !documentSelection.active()) {
                return;
            }
            updateDocumentSelectionAt(event.getSceneX(), event.getSceneY());
            selectionDragHandler.onSelectionDrag(
                    event.getSceneX(),
                    event.getSceneY(),
                    () -> updateDocumentSelectionAt(event.getSceneX(), event.getSceneY()));
            event.consume();
        });
        addEventFilter(MouseEvent.MOUSE_RELEASED, event -> finishDocumentSelectionDrag());
        focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (!isFocused) {
                selectionDragHandler.onSelectionDragFinished();
                clearDocumentSelection();
            }
        });
        setOnKeyPressed(event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.C && documentSelection.hasSelection()) {
                putClipboard(documentSelection.selectedText());
                event.consume();
            }
        });
    }

    public interface SelectionDragHandler {
        void onSelectionDrag(double sceneX, double sceneY, Runnable refreshSelection);

        void onSelectionDragFinished();
    }

    private void updateDocumentSelectionAt(double sceneX, double sceneY) {
        SelectableTextFlow flow = nearestSelectableTextFlowAt(sceneX, sceneY);
        if (flow != null) {
            documentSelection.extend(flow, flow.insertionIndexAtScene(sceneX, sceneY));
        }
    }

    private void finishDocumentSelectionDrag() {
        documentSelection.finish();
        selectionDragHandler.onSelectionDragFinished();
    }

    private SelectableTextFlow selectableTextFlowAt(MouseEvent event) {
        Node node = event.getPickResult().getIntersectedNode();
        while (node != null && node != this) {
            if (node instanceof SelectableTextFlow flow) {
                return isInsideTable(flow) ? null : flow;
            }
            node = node.getParent();
        }
        return null;
    }

    private SelectableTextFlow nearestSelectableTextFlowAt(double sceneX, double sceneY) {
        List<SelectableTextFlow> flows = selectableTextFlows();
        if (flows.isEmpty()) {
            return null;
        }
        SelectableTextFlow nearest = flows.getFirst();
        double nearestDistance = Double.MAX_VALUE;
        for (SelectableTextFlow flow : flows) {
            Bounds bounds = flow.localToScene(flow.getBoundsInLocal());
            if (bounds.contains(sceneX, sceneY)) {
                return flow;
            }
            double verticalDistance = sceneY < bounds.getMinY()
                    ? bounds.getMinY() - sceneY
                    : Math.max(0, sceneY - bounds.getMaxY());
            double horizontalDistance = sceneX < bounds.getMinX()
                    ? bounds.getMinX() - sceneX
                    : Math.max(0, sceneX - bounds.getMaxX());
            double distance = verticalDistance * verticalDistance + horizontalDistance * horizontalDistance;
            if (distance < nearestDistance) {
                nearest = flow;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    List<SelectableTextFlow> selectableTextFlows() {
        if (selectableTextFlowCache != null) {
            return selectableTextFlowCache;
        }
        List<SelectableTextFlow> flows = new ArrayList<>();
        collectSelectableTextFlows(this, flows);
        selectableTextFlowCache = List.copyOf(flows);
        return selectableTextFlowCache;
    }

    private void invalidateSelectableTextFlowCache() {
        selectableTextFlowCache = null;
    }

    private void collectSelectableTextFlows(Parent parent, List<SelectableTextFlow> flows) {
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof SelectableTextFlow flow) {
                if (!isInsideTable(flow)) {
                    flows.add(flow);
                }
            } else if (child instanceof Parent childParent) {
                collectSelectableTextFlows(childParent, flows);
            }
        }
    }

    private boolean isInsideTable(Node node) {
        Node current = node;
        while (current != null && current != this) {
            if (current.getStyleClass().contains("markdown-table")) {
                return true;
            }
            current = current.getParent();
        }
        return false;
    }

    private void clearDocumentSelection() {
        documentSelection.clear();
    }

    /**
     * 清空本视图内所有 flow 的选中高亮。跨气泡场景下由 ChatView 协调器调用，
     * 用于整段对话选区变化或失焦时统一复位。
     */
    void clearSelection() {
        documentSelection.clear();
        for (SelectableTextFlow flow : selectableTextFlows()) {
            flow.clearSelection();
        }
    }

    private SelectableTextFlow createSelectableTextFlow() {
        SelectableTextFlow flow = new SelectableTextFlow(selectionManagedExternally);
        flow.setMinWidth(0);
        flow.setMaxWidth(Double.MAX_VALUE);
        return flow;
    }

    void selectTextAcrossFlows(SelectableTextFlow anchor, int anchorOffset, SelectableTextFlow current, int currentOffset) {
        documentSelection.start(anchor, anchorOffset);
        documentSelection.extend(current, currentOffset);
        documentSelection.finish();
    }

    String selectedText() {
        return documentSelection.selectedText();
    }

    private void renderBlocks(org.commonmark.node.Node parent, Pane target, int listDepth) {
        org.commonmark.node.Node child = parent.getFirstChild();
        while (child != null) {
            renderBlock(child, target, listDepth);
            child = child.getNext();
        }
    }

    private void renderBlock(org.commonmark.node.Node node, Pane target, int listDepth) {
        if (node instanceof Paragraph) {
            addTextFlow(target, node, "markdown-paragraph");
        } else if (node instanceof Heading heading) {
            int level = Math.min(6, Math.max(1, heading.getLevel()));
            addTextFlow(target, heading, "markdown-heading-" + level);
        } else if (node instanceof ThematicBreak) {
            addHorizontalRule(target);
        } else if (node instanceof FencedCodeBlock codeBlock) {
            addCodeBlock(target, codeBlock.getLiteral(), codeBlock.getInfo());
        } else if (node instanceof IndentedCodeBlock codeBlock) {
            addCodeBlock(target, codeBlock.getLiteral(), "");
        } else if (node instanceof BulletList bulletList) {
            addBulletList(target, bulletList, listDepth);
        } else if (node instanceof OrderedList orderedList) {
            addOrderedList(target, orderedList, listDepth);
        } else if (node instanceof BlockQuote) {
            addBlockQuote(target, node, listDepth);
        } else if (node instanceof TableBlock tableBlock) {
            addTable(target, tableBlock);
        } else if (node instanceof HtmlBlock htmlBlock) {
            addTextFlow(target, htmlBlock.getLiteral(), "markdown-paragraph");
        } else {
            renderBlocks(node, target, listDepth);
        }
    }

    private void addTextFlow(Pane target, org.commonmark.node.Node node, String styleClass) {
        SelectableTextFlow flow = createSelectableTextFlow();
        flow.getStyleClass().addAll("markdown-line", styleClass);
        flow.setMinWidth(0);
        flow.setMaxWidth(Double.MAX_VALUE);
        appendInlineNodes(flow, node, List.of());
        target.getChildren().add(flow);
    }

    private void addTextFlow(Pane target, String text, String styleClass) {
        SelectableTextFlow flow = createSelectableTextFlow();
        flow.getStyleClass().addAll("markdown-line", styleClass);
        flow.setMinWidth(0);
        flow.setMaxWidth(Double.MAX_VALUE);
        appendText(flow, text, "markdown-text");
        target.getChildren().add(flow);
    }

    private void addHorizontalRule(Pane target) {
        Region line = new Region();
        line.getStyleClass().add(StyleClasses.MARKDOWN_HORIZONTAL_RULE_LINE);
        line.setMinWidth(0);
        line.setMaxWidth(Double.MAX_VALUE);

        StackPane rule = new StackPane(line);
        rule.getStyleClass().add(StyleClasses.MARKDOWN_HORIZONTAL_RULE);
        rule.setMinWidth(0);
        rule.setMaxWidth(Double.MAX_VALUE);
        target.getChildren().add(rule);
    }

    private void addBulletList(Pane target, BulletList list, int listDepth) {
        org.commonmark.node.Node child = list.getFirstChild();
        while (child != null) {
            if (child instanceof ListItem item) {
                // 所有无序列表统一使用实心圆盘标记，呈现干净、IDE 风格的外观，
                // 不论源文本使用的是 * 、 - 还是 +。选用 U+25CF（黑色圆）而非 U+2022（项目符号），
                // 是因为它在 Noto Sans SC 及其他 UI 字体下都能渲染成更饱满、更圆的点。
                addListItem(target, item, "\u25cf", listDepth);
            }
            child = child.getNext();
        }
    }

    private void addOrderedList(Pane target, OrderedList list, int listDepth) {
        int index = list.getMarkerStartNumber() == null ? 1 : list.getMarkerStartNumber();
        String delimiter = list.getMarkerDelimiter() == null ? "." : list.getMarkerDelimiter();
        org.commonmark.node.Node child = list.getFirstChild();
        while (child != null) {
            if (child instanceof ListItem item) {
                addListItem(target, item, index + delimiter, listDepth);
                index++;
            }
            child = child.getNext();
        }
    }

    private void addListItem(Pane target, ListItem item, String marker, int listDepth) {
        boolean isBullet = "●".equals(marker);
        Region markerNode;
        if (isBullet) {
            // 把 bullet 渲染成小的矢量圆，而不是文本字形。这样无论字体度量如何都能
            // 得到一致的 6px 圆点，并避免缩放字形带来的过大/结块外观。
            Circle dot = new Circle(2);
            dot.getStyleClass().add(StyleClasses.MARKDOWN_LIST_BULLET);
            dot.setSmooth(true);
            StackPane markerPane = new StackPane(dot);
            markerPane.setMinWidth(22 + listDepth * 14);
            markerPane.setAlignment(Pos.CENTER_RIGHT);
            markerNode = markerPane;
        } else {
            // 正文由 TextFlow 内的 Text 渲染，因此序号也使用 Text，避免 Label 与 Text
            // 在 CJK 字体下采用不同的控件基线度量，造成序号相对正文略微上浮。
            Text markerText = new Text(marker);
            markerText.getStyleClass().add(StyleClasses.MARKDOWN_LIST_MARKER);
            StackPane markerPane = new StackPane(markerText);
            markerPane.setMinWidth(22 + listDepth * 14);
            markerPane.setAlignment(Pos.BOTTOM_RIGHT);
            markerNode = markerPane;
        }
        // HBox 默认会把可缩放子节点拉伸到整行高度。列表项可能包含多个嵌套行，这种行为会让
        // marker 居中在整棵子树旁边，而不是第一行旁边。因此改为保留一个稳定的首行 marker 盒。
        VBox content = new VBox();
        content.getStyleClass().add(StyleClasses.MARKDOWN_LIST_CONTENT);
        content.setFillWidth(true);
        content.setMinWidth(0);
        HBox.setHgrow(content, Priority.ALWAYS);

        HBox row = new HBox(markerNode, content);
        row.getStyleClass().addAll("markdown-line", "markdown-list-item");
        // marker 必须与列表项的第一行内容顶部对齐。若使用 CENTER_LEFT，
        // 当列表项内包含嵌套列表（如 "Day 2" 标题 + 多个任务项）时，
        // marker 会漂浮在整个 content 高度的中间，看起来像孤立 bullet。
        row.setAlignment(Pos.TOP_LEFT);
        row.setFillHeight(false);
        row.setMinWidth(0);
        row.setMaxWidth(Double.MAX_VALUE);
        renderBlocks(item, content, listDepth + 1);
        // 列表项可能换成多行；不能绑定整个段落高度，否则序号会跑到多行文字的中间。
        // 绑定首个实际文字节点的布局高度，既能跟随字号/字体变化，也只覆盖第一行。
        bindMarkerHeightToFirstLine(markerNode, content);
        // LLM 有时会输出空列表项（如 "- \n"），CommonMark 会把它解析成没有内容的 ListItem；
        // 也可能给出一个只有空白文本的 ListItem。这两种情况渲染出来都是孤立的 bullet 点，
        // 对阅读没有帮助，直接过滤掉。
        if (isBlankListItemContent(content)) {
            return;
        }
        target.getChildren().add(row);
    }

    private void bindMarkerHeightToFirstLine(Region markerNode, VBox content) {
        if (content.getChildren().isEmpty()) {
            markerNode.setMinHeight(0);
            markerNode.setPrefHeight(0);
            markerNode.setMaxHeight(0);
            return;
        }
        javafx.scene.Node firstLine = firstTextNode(content);
        if (firstLine == null) {
            markerNode.setMinHeight(0);
            markerNode.setPrefHeight(0);
            markerNode.setMaxHeight(0);
            return;
        }
        markerNode.setMinHeight(0);
        markerNode.setMaxHeight(Double.MAX_VALUE);
        markerNode.prefHeightProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> firstLine.getLayoutBounds().getHeight(), firstLine.layoutBoundsProperty()));
    }

    private Node firstTextNode(Node node) {
        if (node instanceof SelectableTextFlow flow) {
            for (Node child : flow.textNodes()) {
                if (child instanceof Text text && !text.getText().isEmpty()) {
                    return text;
                }
            }
            return null;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Node text = firstTextNode(child);
                if (text != null) {
                    return text;
                }
            }
        }
        return null;
    }

    /**
     * 判断列表项的内容区是否没有实际可阅读文本。空列表项会被 CommonMark 解析为只包含
     * 空 paragraph 或空 code block 的 ListItem，渲染出来就是孤立的 marker 点。
     */
    private boolean isBlankListItemContent(VBox content) {
        for (javafx.scene.Node child : content.getChildren()) {
            if (child instanceof SelectableTextFlow flow) {
                String text = flow.plainText();
                if (text != null && !text.isBlank()) {
                    return false;
                }
            } else if (child instanceof Pane pane) {
                // 嵌套块（如引用、子列表）即使没文本也不算空。
                if (!pane.getChildren().isEmpty()) {
                    return false;
                }
            } else {
                // 其他非文本节点（如分隔线、代码块）视为有内容。
                return false;
            }
        }
        return true;
    }

    private void addBlockQuote(Pane target, org.commonmark.node.Node quote, int listDepth) {
        VBox block = new VBox();
        block.getStyleClass().add(StyleClasses.MARKDOWN_BLOCK_QUOTE);
        block.setFillWidth(true);
        block.setMinWidth(0);
        block.setMaxWidth(Double.MAX_VALUE);
        renderBlocks(quote, block, listDepth);
        target.getChildren().add(block);
    }

    private void addTable(Pane target, TableBlock tableBlock) {
        GridPane table = new GridPane();
        table.getStyleClass().add(StyleClasses.MARKDOWN_TABLE);
        table.setMinWidth(0);
        table.setMaxWidth(Double.MAX_VALUE);
        renderTableRows(tableBlock, table);
        applyEqualTableColumns(table);
        addTableSelectionHandlers(table);
        target.getChildren().add(table);
    }

    private void renderTableRows(TableBlock tableBlock, GridPane table) {
        int rowIndex = 0;
        org.commonmark.node.Node section = tableBlock.getFirstChild();
        while (section != null) {
            boolean headerSection = section instanceof TableHead;
            if (headerSection || section instanceof TableBody) {
                rowIndex = renderTableSection(section, table, rowIndex, headerSection);
            }
            section = section.getNext();
        }
    }

    private int renderTableSection(org.commonmark.node.Node section, GridPane table, int rowIndex, boolean headerSection) {
        org.commonmark.node.Node row = section.getFirstChild();
        while (row != null) {
            if (row instanceof TableRow tableRow) {
                addTableRow(table, tableRow, rowIndex, headerSection);
                rowIndex++;
            }
            row = row.getNext();
        }
        return rowIndex;
    }

    private void addTableRow(GridPane table, TableRow tableRow, int rowIndex, boolean headerRow) {
        org.commonmark.node.Node cell = tableRow.getFirstChild();
        int columnIndex = 0;
        while (cell != null) {
            if (cell instanceof TableCell tableCell) {
                StackPane cellPane = createTableCell(tableCell, headerRow);
                table.add(cellPane, columnIndex, rowIndex);
                GridPane.setHgrow(cellPane, Priority.ALWAYS);
                columnIndex++;
            }
            cell = cell.getNext();
        }
    }

    private StackPane createTableCell(TableCell tableCell, boolean headerRow) {
        SelectableTextFlow content = createSelectableTextFlow();
        content.getStyleClass().add(StyleClasses.MARKDOWN_TABLE_CELL_CONTENT);
        content.setMinWidth(0);
        content.setMaxWidth(Double.MAX_VALUE);
        appendInlineNodes(content, tableCell, List.of());

        StackPane cell = new StackPane(content);
        cell.getStyleClass().add(StyleClasses.MARKDOWN_TABLE_CELL);
        cell.getStyleClass().add(headerRow ? "markdown-table-header-cell" : "markdown-table-body-cell");
        cell.setMinWidth(0);
        cell.setMaxWidth(Double.MAX_VALUE);
        applyTableAlignment(cell, content, tableCell.getAlignment());
        return cell;
    }

    private void addTableSelectionHandlers(GridPane table) {
        final TableSelectionState selection = new TableSelectionState(table);
        table.setFocusTraversable(true);
        table.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            StackPane cell = tableCellAt(event);
            if (cell == null) {
                return;
            }
            table.requestFocus();
            selection.start(cell);
            event.consume();
        });
        table.addEventFilter(MouseEvent.MOUSE_DRAGGED, event -> {
            if (!event.isPrimaryButtonDown() || !selection.active()) {
                return;
            }
            StackPane cell = tableCellAt(event);
            if (cell != null) {
                selection.extend(cell);
            }
            event.consume();
        });
        table.addEventFilter(MouseEvent.MOUSE_RELEASED, event -> selection.finish());
        table.setOnKeyPressed(event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.C && selection.hasSelection()) {
                putClipboard(selection.selectedText());
                event.consume();
            }
        });
    }

    private StackPane tableCellAt(MouseEvent event) {
        Node node = event.getPickResult().getIntersectedNode();
        while (node != null) {
            if (node instanceof StackPane cell && cell.getStyleClass().contains("markdown-table-cell")) {
                return cell;
            }
            node = node.getParent();
        }
        return null;
    }

    private void applyEqualTableColumns(GridPane table) {
        int columnCount = table.getColumnCount();
        if (columnCount == 0) {
            return;
        }
        for (int index = 0; index < columnCount; index++) {
            ColumnConstraints constraints = new ColumnConstraints();
            constraints.setMinWidth(0);
            constraints.setHgrow(Priority.ALWAYS);
            constraints.setPercentWidth(100.0 / columnCount);
            table.getColumnConstraints().add(constraints);
        }
    }

    private void applyTableAlignment(StackPane cell, SelectableTextFlow content, TableCell.Alignment alignment) {
        if (alignment == TableCell.Alignment.RIGHT) {
            cell.getStyleClass().add(StyleClasses.MARKDOWN_TABLE_CELL_RIGHT);
            cell.setAlignment(Pos.CENTER_RIGHT);
            content.setTextAlignment(javafx.scene.text.TextAlignment.RIGHT);
        } else if (alignment == TableCell.Alignment.CENTER) {
            cell.getStyleClass().add(StyleClasses.MARKDOWN_TABLE_CELL_CENTER);
            cell.setAlignment(Pos.CENTER);
            content.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        } else {
            cell.getStyleClass().add(StyleClasses.MARKDOWN_TABLE_CELL_LEFT);
            cell.setAlignment(Pos.CENTER_LEFT);
            content.setTextAlignment(javafx.scene.text.TextAlignment.LEFT);
        }
    }

    /**
     * 代码块采用“语言栏 + 内容 + 复制动作”的工具窗口式布局。语言信息只来自
     * Markdown fence，不参与正文复制，避免把 ```java 一并复制给用户。
     */
    private void addCodeBlock(Pane target, String code, String info) {
        target.getChildren().add(new CodeBlockCard(
                code, info, codeCopyTooltip, copiedAction, selectionManagedExternally));
    }

    private void putClipboard(String text) {
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    private void appendInlineNodes(SelectableTextFlow flow, org.commonmark.node.Node parent, List<String> styleClasses) {
        org.commonmark.node.Node child = parent.getFirstChild();
        while (child != null) {
            appendInlineNode(flow, child, styleClasses);
            child = child.getNext();
        }
    }

    private void appendInlineNode(SelectableTextFlow flow, org.commonmark.node.Node node, List<String> styleClasses) {
        if (node instanceof org.commonmark.node.Text text) {
            appendText(flow, text.getLiteral(), styleClasses);
        } else if (node instanceof Code code) {
            appendText(flow, code.getLiteral(), withStyle(styleClasses, "markdown-code-inline"));
        } else if (node instanceof StrongEmphasis) {
            appendInlineNodes(flow, node, withStyle(styleClasses, "markdown-bold"));
        } else if (node instanceof org.commonmark.node.Emphasis) {
            appendInlineNodes(flow, node, withStyle(styleClasses, "markdown-italic"));
        } else if (node instanceof Link link) {
            appendLink(flow, link, styleClasses);
        } else if (node instanceof Image image) {
            String title = image.getTitle() == null ? "" : image.getTitle();
            appendText(flow, title.isBlank() ? image.getDestination() : title, withStyle(styleClasses, "markdown-link"));
        } else if (node instanceof SoftLineBreak || node instanceof HardLineBreak) {
            appendText(flow, "\n", styleClasses);
        } else if (node instanceof HtmlInline htmlInline) {
            appendText(flow, htmlInline.getLiteral(), styleClasses);
        } else {
            appendInlineNodes(flow, node, styleClasses);
        }
    }

    private void appendLink(SelectableTextFlow flow, Link link, List<String> styleClasses) {
        int before = flow.textNodeCount();
        appendInlineNodes(flow, link, withStyle(styleClasses, "markdown-link"));
        if (!link.getDestination().isBlank()) {
            // JavaFX Text 没有天然链接行为，先用 tooltip 暴露目标地址，后续需要再接入打开链接动作。
            Tooltip tooltip = new Tooltip(link.getDestination());
            for (int index = before; index < flow.textNodeCount(); index++) {
                Node linkNode = flow.textNodes().get(index);
                Tooltip.install(linkNode, tooltip);
                linkNode.setOnMouseClicked(event -> openLinkOnPrimaryClick(event, link.getDestination()));
            }
        }
    }

    private void openLinkOnPrimaryClick(MouseEvent event, String destination) {
        if (event.getButton() != MouseButton.PRIMARY || !event.isStillSincePress()) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(destination));
                event.consume();
            }
        } catch (Exception ignored) {
            // 链接打开失败不应影响消息选择、复制和后续对话；目标地址仍可从 tooltip 获取。
        }
    }

    private void appendText(SelectableTextFlow flow, String value, String styleClass) {
        appendText(flow, value, List.of(styleClass));
    }

    private void appendText(SelectableTextFlow flow, String value, List<String> styleClasses) {
        int textStart = 0;
        int index = 0;
        while (index < value.length()) {
            int emojiEnd = emojiSequenceEnd(value, index);
            if (emojiEnd <= index) {
                index += Character.charCount(value.codePointAt(index));
                continue;
            }
            if (textStart < index) {
                appendTextNode(flow, value.substring(textStart, index), styleClasses);
            }
            flow.appendText(new EmojiImageNode(value.substring(index, emojiEnd)));
            index = emojiEnd;
            textStart = index;
        }
        if (textStart < value.length()) {
            appendTextNode(flow, value.substring(textStart), styleClasses);
        }
    }

    private void appendStreamingTail(SelectableTextFlow flow, String tail) {
        org.commonmark.node.Node document = MarkdownBlockParser.parseDocument(tail);
        org.commonmark.node.Node firstBlock = document.getFirstChild();
        if (firstBlock != null && firstBlock.getNext() == null
                && (firstBlock instanceof Paragraph || firstBlock instanceof Heading)) {
            // 实时尾部仍是单一视觉行，但解析其内联节点可在 token 流式输出时，
            // 让加粗文本、链接、软换行与 emoji 回退保持一致。
            appendInlineNodes(flow, firstBlock, List.of());
            return;
        }
        appendText(flow, tail, "markdown-text");
    }

    private void appendTextNode(SelectableTextFlow flow, String value, List<String> styleClasses) {
        Text text = new Text(value);
        text.getStyleClass().add(StyleClasses.MARKDOWN_TEXT);
        text.getStyleClass().addAll(styleClasses);
        flow.appendText(text);
    }

    private int emojiSequenceEnd(String text, int start) {
        int first = text.codePointAt(start);
        if (!isEmojiBase(first)) {
            return -1;
        }
        int index = start + Character.charCount(first);
        if (index < text.length() && text.codePointAt(index) == VARIATION_SELECTOR_16) {
            index += Character.charCount(VARIATION_SELECTOR_16);
        }
        if (index < text.length() && text.codePointAt(index) == COMBINING_ENCLOSING_KEYCAP) {
            return index + Character.charCount(COMBINING_ENCLOSING_KEYCAP);
        }
        while (index < text.length() && text.codePointAt(index) == ZERO_WIDTH_JOINER) {
            int joinerEnd = index + Character.charCount(ZERO_WIDTH_JOINER);
            if (joinerEnd >= text.length()) {
                break;
            }
            int joined = text.codePointAt(joinerEnd);
            if (!isEmojiBase(joined)) {
                break;
            }
            index = joinerEnd + Character.charCount(joined);
            if (index < text.length() && text.codePointAt(index) == VARIATION_SELECTOR_16) {
                index += Character.charCount(VARIATION_SELECTOR_16);
            }
        }
        return index;
    }

    private Set<String> emojiSequences(String text) {
        if (text == null || text.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new java.util.LinkedHashSet<>();
        int index = 0;
        while (index < text.length()) {
            int end = emojiSequenceEnd(text, index);
            if (end > index) {
                result.add(text.substring(index, end));
                index = end;
            } else {
                index += Character.charCount(text.codePointAt(index));
            }
        }
        return result;
    }

    private boolean isEmojiBase(int codePoint) {
        return codePoint >= 0x1F000 && codePoint <= 0x1FAFF
                || codePoint >= 0x2600 && codePoint <= 0x27BF;
    }

    private List<String> withStyle(List<String> styleClasses, String styleClass) {
        List<String> result = new ArrayList<>(styleClasses.size() + 1);
        result.addAll(styleClasses);
        result.add(styleClass);
        return result;
    }

    private final class DocumentSelectionState {
        private SelectableTextFlow anchorFlow;
        private SelectableTextFlow currentFlow;
        private int anchorOffset;
        private int currentOffset;
        private boolean dragging;
        private Set<SelectableTextFlow> selectedFlows = identitySet();

        private void start(SelectableTextFlow flow, int offset) {
            clear();
            anchorFlow = flow;
            currentFlow = flow;
            anchorOffset = offset;
            currentOffset = offset;
            dragging = true;
            apply();
        }

        private void extend(SelectableTextFlow flow, int offset) {
            if (currentFlow == flow && currentOffset == offset) {
                return;
            }
            currentFlow = flow;
            currentOffset = offset;
            apply();
        }

        private void finish() {
            dragging = false;
        }

        private boolean active() {
            return dragging && anchorFlow != null;
        }

        private boolean hasSelection() {
            return selectableTextFlows().stream().anyMatch(SelectableTextFlow::hasSelection);
        }

        private String selectedText() {
            List<String> chunks = new ArrayList<>();
            for (SelectableTextFlow flow : selectableTextFlows()) {
                if (flow.hasSelection()) {
                    chunks.add(flow.selectedText());
                }
            }
            return String.join("\n", chunks);
        }

        private void apply() {
            List<SelectableTextFlow> flows = selectableTextFlows();
            Set<SelectableTextFlow> nextSelectedFlows = identitySet();
            int anchorIndex = flows.indexOf(anchorFlow);
            int currentIndex = flows.indexOf(currentFlow);
            if (anchorIndex < 0 || currentIndex < 0) {
                clearSelectedFlowsExcept(nextSelectedFlows);
                return;
            }
            if (anchorIndex == currentIndex) {
                selectFlow(anchorFlow, anchorOffset, currentOffset, nextSelectedFlows);
                clearSelectedFlowsExcept(nextSelectedFlows);
                return;
            }

            int startIndex = Math.min(anchorIndex, currentIndex);
            int endIndex = Math.max(anchorIndex, currentIndex);
            for (int index = startIndex; index <= endIndex; index++) {
                SelectableTextFlow flow = flows.get(index);
                if (index == anchorIndex) {
                    if (anchorIndex < currentIndex) {
                        selectFlow(flow, anchorOffset, flow.textLength(), nextSelectedFlows);
                    } else {
                        selectFlow(flow, 0, anchorOffset, nextSelectedFlows);
                    }
                } else if (index == currentIndex) {
                    if (anchorIndex < currentIndex) {
                        selectFlow(flow, 0, currentOffset, nextSelectedFlows);
                    } else {
                        selectFlow(flow, currentOffset, flow.textLength(), nextSelectedFlows);
                    }
                } else {
                    selectFlow(flow, 0, flow.textLength(), nextSelectedFlows);
                }
            }
            clearSelectedFlowsExcept(nextSelectedFlows);
        }

        private void clear() {
            dragging = false;
            anchorFlow = null;
            currentFlow = null;
            anchorOffset = 0;
            currentOffset = 0;
            for (SelectableTextFlow flow : selectedFlows) {
                flow.clearSelection();
            }
            selectedFlows.clear();
        }

        private void selectFlow(SelectableTextFlow flow, int start, int end, Set<SelectableTextFlow> nextSelectedFlows) {
            flow.selectRange(start, end);
            if (flow.hasSelection()) {
                nextSelectedFlows.add(flow);
            }
        }

        private void clearSelectedFlowsExcept(Set<SelectableTextFlow> nextSelectedFlows) {
            for (SelectableTextFlow flow : selectedFlows) {
                if (!nextSelectedFlows.contains(flow)) {
                    flow.clearSelection();
                }
            }
            selectedFlows = nextSelectedFlows;
        }

        private Set<SelectableTextFlow> identitySet() {
            return Collections.newSetFromMap(new IdentityHashMap<>());
        }
    }

    private static final class TableSelectionState {
        private final GridPane table;
        private StackPane anchor;
        private StackPane current;
        private boolean dragging;
        private Set<StackPane> selectedCells = identityCellSet();

        private TableSelectionState(GridPane table) {
            this.table = table;
        }

        private void start(StackPane cell) {
            clear();
            anchor = cell;
            current = cell;
            dragging = true;
            apply();
        }

        private void extend(StackPane cell) {
            if (current == cell) {
                return;
            }
            current = cell;
            apply();
        }

        private void finish() {
            dragging = false;
        }

        private boolean active() {
            return dragging && anchor != null;
        }

        private boolean hasSelection() {
            return anchor != null && current != null;
        }

        private String selectedText() {
            if (!hasSelection()) {
                return "";
            }
            int minRow = Math.min(row(anchor), row(current));
            int maxRow = Math.max(row(anchor), row(current));
            int minColumn = Math.min(column(anchor), column(current));
            int maxColumn = Math.max(column(anchor), column(current));

            StringBuilder result = new StringBuilder();
            for (int row = minRow; row <= maxRow; row++) {
                if (row > minRow) {
                    result.append('\n');
                }
                for (int column = minColumn; column <= maxColumn; column++) {
                    if (column > minColumn) {
                        result.append('\t');
                    }
                    StackPane cell = cellAt(row, column);
                    if (cell != null) {
                        result.append(cellText(cell));
                    }
                }
            }
            return result.toString();
        }

        private void apply() {
            if (!hasSelection()) {
                return;
            }
            int minRow = Math.min(row(anchor), row(current));
            int maxRow = Math.max(row(anchor), row(current));
            int minColumn = Math.min(column(anchor), column(current));
            int maxColumn = Math.max(column(anchor), column(current));
            Set<StackPane> nextSelectedCells = identityCellSet();
            for (Node node : table.getChildren()) {
                if (!(node instanceof StackPane cell)
                        || !cell.getStyleClass().contains("markdown-table-cell")) {
                    continue;
                }
                boolean selected = row(cell) >= minRow && row(cell) <= maxRow
                        && column(cell) >= minColumn && column(cell) <= maxColumn;
                if (selected) {
                    nextSelectedCells.add(cell);
                    if (!selectedCells.contains(cell)) {
                        cell.getStyleClass().add(StyleClasses.MARKDOWN_TABLE_CELL_SELECTED);
                    }
                }
            }
            clearSelectedCellsExcept(nextSelectedCells);
        }

        private void clear() {
            for (StackPane cell : selectedCells) {
                cell.getStyleClass().remove("markdown-table-cell-selected");
            }
            selectedCells.clear();
        }

        private void clearSelectedCellsExcept(Set<StackPane> nextSelectedCells) {
            for (StackPane cell : selectedCells) {
                if (!nextSelectedCells.contains(cell)) {
                    cell.getStyleClass().remove("markdown-table-cell-selected");
                }
            }
            selectedCells = nextSelectedCells;
        }

        private static Set<StackPane> identityCellSet() {
            return Collections.newSetFromMap(new IdentityHashMap<>());
        }

        private StackPane cellAt(int row, int column) {
            for (Node node : table.getChildren()) {
                if (node instanceof StackPane cell
                        && cell.getStyleClass().contains("markdown-table-cell")
                        && row(cell) == row
                        && column(cell) == column) {
                    return cell;
                }
            }
            return null;
        }

        private String cellText(StackPane cell) {
            if (cell.getChildren().isEmpty() || !(cell.getChildren().getFirst() instanceof SelectableTextFlow textFlow)) {
                return "";
            }
            StringBuilder result = new StringBuilder();
            result.append(textFlow.plainText());
            return result.toString();
        }

        private int row(Node node) {
            Integer row = GridPane.getRowIndex(node);
            return row == null ? 0 : row;
        }

        private int column(Node node) {
            Integer column = GridPane.getColumnIndex(node);
            return column == null ? 0 : column;
        }
    }
}
