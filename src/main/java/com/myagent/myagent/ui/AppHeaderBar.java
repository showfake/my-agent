package com.myagent.myagent.ui;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;

/**
 * 扩展窗口使用的应用标题栏。
 *
 * <p>{@link HeaderBar} 主动接管窗口拖拽与平台按钮内边距。把这些职责排除在应用代码之外，
 * 可保留原生窗口行为，同时让标题区域在视觉上与 IDE 风格界面其余部分保持一致。</p>
 */
@SuppressWarnings("deprecation")
public final class AppHeaderBar extends HeaderBar {
    public AppHeaderBar() {
        getStyleClass().add(StyleClasses.APP_HEADER_BAR);

        Label title = new Label("My Agent");
        title.getStyleClass().add(StyleClasses.APP_HEADER_TITLE);
        title.setMouseTransparent(true);
        // HeaderBar 内容默认会挡住可拖拽背景。该标题仅用于显示，因此让点击测试穿透它，
        // 从而保留最自然的拖拽目标。
        HeaderBar.setDragType(title, HeaderDragType.TRANSPARENT);
        HeaderBar.setAlignment(title, Pos.CENTER);
        setCenter(title);
    }
}
