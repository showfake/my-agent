package com.myagent.myagent.ui;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.scene.text.HitInfo;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.util.List;

final class SelectableTextFlow extends StackPane {
    private final TextFlow content = new TextFlow();
    private final Path selectionHighlight = new Path();
    private final boolean selectionManagedExternally;
    private int selectionAnchor = -1;
    private int selectionStart = 0;
    private int selectionEnd = 0;
    private String plainTextCache;
    // 缓存最近渲染进高亮路径的范围，这样布局遍历与不改变选区边界的重复拖拽事件
    // 都能跳过开销很大的 TextFlow.rangeShape() 调用。rangeShape 会按所选视觉行数
    // 分配一个新的 PathElement[]，因此在每次布局/像素移动时重算它，正是长段多行
    // 选区期间堆内存飙升的原因。
    private int shapeStart = -1;
    private int shapeEnd = -1;
    private boolean shapeRefreshQueued = false;

    SelectableTextFlow() {
        this(false);
    }

    SelectableTextFlow(boolean selectionManagedExternally) {
        this.selectionManagedExternally = selectionManagedExternally;
        getStyleClass().add(StyleClasses.SELECTABLE_TEXT_FLOW);
        setFocusTraversable(!selectionManagedExternally);
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);

        content.getStyleClass().add(StyleClasses.SELECTABLE_TEXT_CONTENT);
        content.setMinWidth(0);
        content.setMaxWidth(Double.MAX_VALUE);

        selectionHighlight.getStyleClass().add(StyleClasses.MARKDOWN_SELECTION);
        selectionHighlight.setManaged(false);
        selectionHighlight.setMouseTransparent(true);
        getChildren().addAll(selectionHighlight, content);

        widthProperty().addListener((observable, oldValue, newValue) -> refreshSelectionShape());
        heightProperty().addListener((observable, oldValue, newValue) -> refreshSelectionShape());

        // 跨气泡选中时由 ChatView 统一协调：单 flow 不再自行处理鼠标/键盘，也不在失焦时清空，
        // 否则切换到另一条消息会把已经选中的相邻气泡一并清掉。
        if (selectionManagedExternally) {
            return;
        }

        // 选区属于获得焦点的文本流；在失焦时清除可避免陈旧的高亮在另一次点击后
        // 看起来像是额外的复制目标。
        focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (!isFocused) {
                clearSelection();
            }
        });

        setOnMousePressed(event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            requestFocus();
            selectionAnchor = hitInsertionIndex(event.getX(), event.getY());
            selectRange(selectionAnchor, selectionAnchor);
            event.consume();
        });
        setOnMouseDragged(event -> {
            if (!event.isPrimaryButtonDown() || selectionAnchor < 0) {
                return;
            }
            selectRange(selectionAnchor, hitInsertionIndex(event.getX(), event.getY()));
            event.consume();
        });
        setOnMouseReleased(event -> selectionAnchor = -1);
        setOnKeyPressed(event -> {
            if (event.isShortcutDown() && event.getCode() == KeyCode.C && hasSelection()) {
                copySelection();
                event.consume();
            }
        });
    }

    void appendText(Node node) {
        content.getChildren().add(node);
        plainTextCache = null;
    }

    void clearText() {
        clearSelection();
        content.getChildren().clear();
        plainTextCache = null;
    }

    int textNodeCount() {
        return content.getChildren().size();
    }

    List<Node> textNodes() {
        return content.getChildren();
    }

    void setTextAlignment(javafx.scene.text.TextAlignment alignment) {
        content.setTextAlignment(alignment);
    }

    TextFlow content() {
        return content;
    }

    int insertionIndexAtScene(double sceneX, double sceneY) {
        Point2D localPoint = sceneToLocal(sceneX, sceneY);
        return hitInsertionIndex(localPoint.getX(), localPoint.getY());
    }

    void clearSelection() {
        selectionAnchor = -1;
        selectRange(0, 0);
    }

    void selectRange(int anchor, int caret) {
        int length = textLength();
        int nextStart = clamp(Math.min(anchor, caret), 0, length);
        int nextEnd = clamp(Math.max(anchor, caret), 0, length);
        if (selectionStart == nextStart && selectionEnd == nextEnd) {
            return;
        }
        selectionStart = nextStart;
        selectionEnd = nextEnd;
        // 把开销很大的高亮重建合并为每帧至多一次，这样一连串拖拽事件（每次只是
        // 微小的光标移动）就不会为每次事件都分配一个 PathElement[]。来自
        // layoutChildren 的同步 refreshSelectionShape() 仍能在布局遍历时保持高亮正确。
        scheduleSelectionShape();
    }

    boolean hasSelection() {
        return selectionEnd > selectionStart;
    }

    int textLength() {
        return plainText().length();
    }

    String selectedText() {
        return textInRange(selectionStart, selectionEnd);
    }

    String plainText() {
        if (plainTextCache != null) {
            return plainTextCache;
        }
        StringBuilder result = new StringBuilder();
        for (Node child : content.getChildren()) {
            result.append(nodeText(child));
        }
        plainTextCache = result.toString();
        return plainTextCache;
    }

    String textInRange(int start, int end) {
        String text = plainText();
        int safeStart = clamp(start, 0, text.length());
        int safeEnd = clamp(end, 0, text.length());
        if (safeEnd <= safeStart) {
            return "";
        }
        return text.substring(safeStart, safeEnd);
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        selectionHighlight.setTranslateX(content.getLayoutX());
        selectionHighlight.setTranslateY(content.getLayoutY());
        refreshSelectionShape();
    }

    @Override
    protected double computePrefWidth(double height) {
        return content.prefWidth(height) + snappedLeftInset() + snappedRightInset();
    }

    @Override
    protected double computePrefHeight(double width) {
        Insets insets = getInsets();
        double contentWidth = width < 0 ? width : Math.max(0, width - insets.getLeft() - insets.getRight());
        return content.prefHeight(contentWidth) + snappedTopInset() + snappedBottomInset();
    }

    private int hitInsertionIndex(double x, double y) {
        Point2D contentPoint = content.sceneToLocal(localToScene(x, y));
        HitInfo hitInfo = content.hitTest(contentPoint);
        return clamp(hitInfo.getInsertionIndex(), 0, textLength());
    }

    private void scheduleSelectionShape() {
        if (shapeRefreshQueued) {
            return;
        }
        shapeRefreshQueued = true;
        Platform.runLater(() -> {
            shapeRefreshQueued = false;
            refreshSelectionShape();
        });
    }

    private void refreshSelectionShape() {
        if (!hasSelection()) {
            if (shapeStart != 0 || shapeEnd != 0) {
                shapeStart = 0;
                shapeEnd = 0;
                selectionHighlight.getElements().clear();
            }
            return;
        }
        // 当已渲染的范围未变化时，跳过开销很大的 rangeShape。
        if (shapeStart == selectionStart && shapeEnd == selectionEnd) {
            return;
        }
        shapeStart = selectionStart;
        shapeEnd = selectionEnd;
        PathElement[] shape = content.rangeShape(selectionStart, selectionEnd);
        selectionHighlight.getElements().setAll(shape);
    }

    private void copySelection() {
        String text = selectedText();
        if (text.isEmpty()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    private String nodeText(Node node) {
        if (node instanceof Text text) {
            return text.getText();
        }
        if (node instanceof EmojiImageNode emoji) {
            return emoji.text();
        }
        return "";
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
