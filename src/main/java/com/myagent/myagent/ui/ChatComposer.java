package com.myagent.myagent.ui;

import com.myagent.myagent.i18n.I18n;
import com.myagent.myagent.ui.icons.Icons;
import javafx.geometry.Pos;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 聊天输入器统一管理输入、快捷键和发送/停止状态，避免控制器分别操作多个控件后
 * 出现“按钮已禁用但状态仍像可发送”之类的组合状态。
 */
final class ChatComposer extends VBox {
    private static final PseudoClass INPUT_FOCUSED = PseudoClass.getPseudoClass("input-focused");
    private static final Runnable NO_OP = () -> {
    };

    private final TextArea inputArea = new TextArea();
    private final Label statusLabel = new Label();
    private final Button actionButton = new Button();
    // 16px icons match the compact IDEA toolbar scale and keep the action button visually balanced.
    private final Node sendIcon = Icons.icon(Icons.SEND, 16);
    private final Node stopIcon = Icons.icon(Icons.STOP, 16);
    private Runnable onSend = NO_OP;
    private Runnable onStop = NO_OP;
    private boolean streaming;
    private String sendText = "";
    private String stopText = "";

    ChatComposer() {
        inputArea.setWrapText(true);
        inputArea.setPrefRowCount(3);
        inputArea.getStyleClass().add(StyleClasses.CHAT_INPUT);
        inputArea.textProperty().addListener((observable, oldText, newText) -> refreshActionState());
        inputArea.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE && streaming) {
                onStop.run();
                event.consume();
                return;
            }
            // Enter 只负责提交；Shift+Enter 始终保留为显式换行，生成期间 Enter 不会误触停止。
            if (event.getCode() == KeyCode.ENTER && !event.isShiftDown()) {
                if (!streaming && hasInput()) {
                    onSend.run();
                }
                event.consume();
            }
        });

        statusLabel.getStyleClass().add(StyleClasses.STATUS_LABEL);
        actionButton.getStyleClass().add(StyleClasses.PRIMARY_BUTTON);
        actionButton.setOnAction(event -> {
            if (streaming) {
                onStop.run();
            } else if (hasInput()) {
                onSend.run();
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox actions = new HBox(10, statusLabel, spacer, actionButton);
        actions.setAlignment(Pos.CENTER_LEFT);
        actions.getStyleClass().add(StyleClasses.COMPOSER_ACTIONS);

        VBox surface = new VBox(inputArea, actions);
        surface.getStyleClass().add(StyleClasses.COMPOSER_SURFACE);
        // JavaFX CSS 没有可靠的 :focus-within；由输入框焦点显式驱动外壳伪类，
        // 让组合输入器只出现一圈焦点边框，而不是 TextArea 内外各画一圈。
        inputArea.focusedProperty().addListener((observable, oldFocused, focused) ->
                surface.pseudoClassStateChanged(INPUT_FOCUSED, focused));
        getChildren().add(surface);
        getStyleClass().add(StyleClasses.COMPOSER);
        refreshActionState();
    }

    void setTexts(I18n i18n) {
        inputArea.setPromptText(i18n.text("chat.inputPrompt"));
        sendText = i18n.text("chat.send");
        stopText = i18n.text("chat.stop");
        refreshActionState();
    }

    void setOnSend(Runnable onSend) {
        this.onSend = onSend == null ? NO_OP : onSend;
    }

    void setOnStop(Runnable onStop) {
        this.onStop = onStop == null ? NO_OP : onStop;
    }

    String trimmedInputText() {
        return inputArea.getText() == null ? "" : inputArea.getText().trim();
    }

    void clearInput() {
        inputArea.clear();
    }

    void setStreaming(boolean streaming) {
        this.streaming = streaming;
        refreshActionState();
    }

    void setStatus(String text) {
        statusLabel.setText(text);
    }

    private boolean hasInput() {
        return !trimmedInputText().isEmpty();
    }

    private void refreshActionState() {
        actionButton.setText(streaming ? stopText : sendText);
        actionButton.setGraphic(streaming ? stopIcon : sendIcon);
        actionButton.setDisable(!streaming && !hasInput());
        actionButton.getStyleClass().removeAll(StyleClasses.PRIMARY_BUTTON, StyleClasses.STOP_BUTTON);
        actionButton.getStyleClass().add(streaming ? StyleClasses.STOP_BUTTON : StyleClasses.PRIMARY_BUTTON);
    }
}
