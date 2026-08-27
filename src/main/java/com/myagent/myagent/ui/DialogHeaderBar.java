package com.myagent.myagent.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;

/**
 * 用于自定义 EXTENDED 风格对话框的标题栏。
 *
 * <p>配合 {@link javafx.stage.StageStyle#EXTENDED} 使用：平台会在标题区域内渲染原生窗口按钮，
 * 因此应用只需提供一个居中标题。HeaderBar 内置的拖拽处理使对话框无需自定义鼠标处理器即可移动。</p>
 */
@SuppressWarnings("deprecation")
public final class DialogHeaderBar extends HeaderBar {
    public DialogHeaderBar(String titleText) {
        getStyleClass().add(StyleClasses.DIALOG_HEADER_BAR);

        Label title = new Label(titleText);
        title.getStyleClass().add(StyleClasses.DIALOG_HEADER_TITLE);
        title.setMouseTransparent(true);
        // 让鼠标事件穿透标签，使 HeaderBar 背景仍可拖拽。
        HeaderBar.setDragType(title, HeaderDragType.TRANSPARENT);
        HeaderBar.setAlignment(title, Pos.CENTER);
        setCenter(title);
    }
}
