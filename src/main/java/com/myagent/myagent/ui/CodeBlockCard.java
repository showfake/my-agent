package com.myagent.myagent.ui;

import com.myagent.myagent.ui.icons.Icons;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;

/**
 * 可原地更新的代码块。流式代码内容改变时保留卡片、复制按钮和 CSS 节点，仅替换
 * 代码 Text，减少场景图分配并避免代码块高度瞬间归零。
 */
final class CodeBlockCard extends StackPane {
    private final SelectableTextFlow codeView;
    private final Label languageLabel = new Label();
    private final Runnable copiedAction;
    private String code = "";

    CodeBlockCard(
            String code,
            String language,
            String copyTooltip,
            Runnable copiedAction,
            boolean selectionManagedExternally) {
        this.copiedAction = copiedAction == null ? () -> { } : copiedAction;
        codeView = new SelectableTextFlow(selectionManagedExternally);
        codeView.setMinWidth(0);
        codeView.setMaxWidth(Double.MAX_VALUE);
        codeView.getStyleClass().add(StyleClasses.MARKDOWN_CODE_TEXT);

        languageLabel.getStyleClass().add("markdown-code-language");
        VBox content = new VBox(languageLabel, codeView);
        content.getStyleClass().add("markdown-code-content");

        Button copyButton = new Button();
        copyButton.setGraphic(Icons.icon(Icons.COPY, 15));
        copyButton.setFocusTraversable(false);
        copyButton.setMnemonicParsing(false);
        copyButton.getStyleClass().add(StyleClasses.MARKDOWN_COPY_BUTTON);
        if (copyTooltip != null && !copyTooltip.isBlank()) {
            copyButton.setTooltip(new Tooltip(copyTooltip));
        }
        copyButton.setOnAction(event -> copyCode());

        getChildren().addAll(content, copyButton);
        getStyleClass().add(StyleClasses.MARKDOWN_CODE_BLOCK);
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);
        StackPane.setAlignment(copyButton, Pos.TOP_RIGHT);
        updateCode(code, language);
    }

    void updateCode(String nextCode, String nextLanguage) {
        code = stripTrailingLineBreak(nextCode == null ? "" : nextCode);
        String language = normalizeLanguage(nextLanguage);
        languageLabel.setText(language);
        languageLabel.setManaged(!language.isBlank());
        languageLabel.setVisible(!language.isBlank());
        codeView.clearText();
        Text text = new Text(code);
        text.getStyleClass().addAll(StyleClasses.MARKDOWN_TEXT);
        codeView.appendText(text);
    }

    private void copyCode() {
        ClipboardContent content = new ClipboardContent();
        content.putString(code);
        Clipboard.getSystemClipboard().setContent(content);
        copiedAction.run();
    }

    private static String normalizeLanguage(String info) {
        if (info == null || info.isBlank()) {
            return "";
        }
        return info.strip().split("\\s+", 2)[0];
    }

    private static String stripTrailingLineBreak(String value) {
        String result = value;
        while (result.endsWith("\n")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
