package com.myagent.myagent.ui;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;

/**
 * 侧边栏可点击行的公共基类。行自己持有 selected 状态并同步 CSS，
 * 业务控制器只负责响应点击，不再跨项目/最近组件拼装选中样式。
 */
public final class SidebarRow extends HBox {
    private final BooleanProperty selected = new SimpleBooleanProperty(this, "selected");

    public SidebarRow(double spacing, Node... children) {
        super(spacing, children);
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add(StyleClasses.SIDEBAR_SELECTABLE_ROW);
        selected.addListener((observable, oldValue, newValue) -> syncSelectedStyle(newValue));
    }

    public BooleanProperty selectedProperty() {
        return selected;
    }

    public boolean isSelected() {
        return selected.get();
    }

    public void setSelected(boolean value) {
        selected.set(value);
    }

    private void syncSelectedStyle(boolean value) {
        if (value) {
            if (!getStyleClass().contains(StyleClasses.SELECTED)) {
                getStyleClass().add(StyleClasses.SELECTED);
            }
        } else {
            getStyleClass().remove(StyleClasses.SELECTED);
        }
    }
}
