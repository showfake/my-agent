package com.myagent.myagent.ui;

import javafx.geometry.Orientation;
import javafx.scene.layout.Region;

/**
 * 用于 IDE 风格工具窗口主要区域之间、真实的一像素布局节点。
 *
 * <p>将分隔线保留在布局树中，可防止子级背景、焦点效果以及页面替换
 * 覆盖掉原先绘制在容器边缘上的边框。</p>
 */
public final class LayoutDivider extends Region {
    private static final double THICKNESS = 1.0;

    public LayoutDivider(Orientation orientation) {
        getStyleClass().add(StyleClasses.LAYOUT_DIVIDER);
        setMouseTransparent(true);
        if (orientation == Orientation.HORIZONTAL) {
            getStyleClass().add(StyleClasses.HORIZONTAL);
            setMinHeight(THICKNESS);
            setPrefHeight(THICKNESS);
            setMaxHeight(THICKNESS);
            setMaxWidth(Double.MAX_VALUE);
        } else {
            getStyleClass().add(StyleClasses.VERTICAL);
            setMinWidth(THICKNESS);
            setPrefWidth(THICKNESS);
            setMaxWidth(THICKNESS);
            setMaxHeight(Double.MAX_VALUE);
        }
    }
}
