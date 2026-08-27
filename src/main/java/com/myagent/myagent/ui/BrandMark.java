package com.myagent.myagent.ui;

import javafx.scene.layout.StackPane;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

/**
 * My Agent 的品牌标记。使用少量几何图形而不是字体字形，保证在 32px 侧栏
 * 和高分辨率应用图标中都能保持清晰；颜色交给 CSS，随明暗主题统一变化。
 */
public final class BrandMark extends StackPane {
    public BrandMark(double size) {
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        getStyleClass().add(StyleClasses.BRAND_MARK);

        Rectangle energyBar = new Rectangle(size * 0.12, size * 0.56);
        energyBar.setArcWidth(size * 0.12);
        energyBar.setArcHeight(size * 0.12);
        energyBar.setTranslateX(-size * 0.27);
        energyBar.getStyleClass().add(StyleClasses.BRAND_ENERGY_BAR);

        Line left = line(size, 0.42, 0.69, 0.42, 0.31);
        Line middle = line(size, 0.42, 0.31, 0.50, 0.54);
        Line right = line(size, 0.50, 0.54, 0.58, 0.31);
        Line finalStroke = line(size, 0.58, 0.31, 0.58, 0.69);
        getChildren().addAll(energyBar, left, middle, right, finalStroke);
    }

    private static Line line(double size, double startX, double startY, double endX, double endY) {
        Line line = new Line(size * startX, size * startY, size * endX, size * endY);
        line.setStrokeWidth(Math.max(1.5, size * 0.075));
        line.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        line.setStrokeLineJoin(javafx.scene.shape.StrokeLineJoin.ROUND);
        line.getStyleClass().add(StyleClasses.BRAND_GLYPH);
        return line;
    }
}
