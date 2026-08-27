package com.myagent.myagent.ui;

import com.myagent.myagent.i18n.I18n;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;

import java.util.List;
import java.util.Optional;

/**
 * 用于工作区创建/重命名操作的 IDE 风格文本输入对话框。
 *
 * <p>使用独立的 {@link Stage}，配合 {@link StageStyle#EXTENDED} 与自定义的
 * {@link DialogHeaderBar}，使对话框看起来像 IntelliJ IDEA 的模态框（统一的标题栏
 * 带原生窗口按钮，没有独立的系统标题区）。</p>
 */
@SuppressWarnings("deprecation")
final class WorkspaceTextInputDialog {
    private final Stage stage = new Stage();
    private final TextField editor = new TextField();
    private String result = null;

    WorkspaceTextInputDialog(
            Window owner,
            List<String> stylesheets,
            String themeStyleClass,
            String fontFamilyValue,
            I18n i18n,
            String title,
            String label,
            String initialValue) {
        if (owner != null) {
            stage.initOwner(owner);
        }
        // EXTENDED 让 HeaderBar 占据原生标题区，同时平台仍负责调整大小与窗口按钮。
        // 不支持的平台会回退到 DECORATED。
        stage.initStyle(StageStyle.EXTENDED);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.setResizable(false);
        stage.setTitle(title);

        BorderPane root = new BorderPane();
        root.getStyleClass().addAll("workspace-dialog", themeStyleClass);
        root.setTop(new DialogHeaderBar(title));
        root.setCenter(createContent(label, initialValue));
        root.setBottom(createButtonBar(i18n));

        Scene scene = new Scene(root);
        scene.getStylesheets().setAll(stylesheets == null ? List.of() : stylesheets);
        // HeaderBar 利用 Scene.fill 的亮度来选择合适的原生窗口按钮字形。
        // 让对话框表面与之匹配，使扩展标题栏区域与内容融为一体。
        scene.setFill(isDarkTheme(themeStyleClass) ? Color.web("#313335") : Color.web("#ffffff"));
        // 对话框存在于各自的弹窗场景中，无法继承主窗口的内联字体样式。
        if (fontFamilyValue != null && !fontFamilyValue.isBlank()) {
            scene.getRoot().setStyle("-fx-font-family: " + fontFamilyValue + ";");
        }

        // 键盘快捷键：Enter 确认，Esc 取消。
        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                confirmIfValid();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });

        stage.setScene(scene);
        stage.setOnShown(event -> Platform.runLater(() -> {
            editor.requestFocus();
            editor.selectAll();
        }));
    }

    Optional<String> showAndWait() {
        stage.showAndWait();
        return Optional.ofNullable(result);
    }

    /**
     * 为需要在不显示对话框的情况下检查其场景图的测试而暴露。
     */
    Stage stage() {
        return stage;
    }

    private Node createContent(String labelText, String initialValue) {
        Label fieldLabel = new Label(labelText);
        fieldLabel.getStyleClass().add(StyleClasses.WORKSPACE_DIALOG_LABEL);

        editor.setText(initialValue == null ? "" : initialValue);
        editor.setPrefColumnCount(24);
        editor.setMinWidth(260);
        GridPane.setHgrow(editor, Priority.ALWAYS);

        GridPane form = new GridPane();
        form.getStyleClass().add(StyleClasses.WORKSPACE_DIALOG_FORM);
        form.setAlignment(Pos.CENTER_LEFT);
        form.add(fieldLabel, 0, 0);
        form.add(editor, 1, 0);
        return form;
    }

    private Node createButtonBar(I18n i18n) {
        Button cancelButton = new Button(i18n.text("common.cancel"));
        cancelButton.getStyleClass().addAll("toolbar-button", "workspace-dialog-button");
        cancelButton.setCancelButton(true);
        cancelButton.setOnAction(event -> stage.close());

        Button okButton = new Button(i18n.text("common.ok"));
        okButton.getStyleClass().addAll("primary-button", "workspace-dialog-button");
        okButton.setDefaultButton(true);
        okButton.disableProperty().bind(Bindings.createBooleanBinding(
                () -> editor.getText() == null || editor.getText().trim().isEmpty(),
                editor.textProperty()));
        okButton.setOnAction(event -> confirmIfValid());

        HBox bar = new HBox(8, cancelButton, okButton);
        bar.getStyleClass().add(StyleClasses.WORKSPACE_DIALOG_BUTTON_BAR);
        return bar;
    }

    private void confirmIfValid() {
        String text = editor.getText();
        if (text != null && !text.trim().isEmpty()) {
            result = text;
            stage.close();
        }
    }

    private static boolean isDarkTheme(String themeStyleClass) {
        return themeStyleClass != null && themeStyleClass.contains("theme-dark");
    }
}
