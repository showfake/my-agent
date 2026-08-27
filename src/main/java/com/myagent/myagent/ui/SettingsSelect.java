package com.myagent.myagent.ui;

import javafx.collections.ObservableList;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.util.Callback;

import java.util.Objects;
import java.util.function.Function;

/**
 * 设置页用的下拉选择器。
 *
 * <p>设计取舍（参考 AtlantaFX 的思路，而不是自己手搓一个弹层）：
 * <ul>
 *   <li>直接复用 JavaFX 标准 {@link ComboBox}。标准控件的弹窗由 JavaFX 统一创建与管理，
 *       在 Windows 高 DPI（125%/150%）缩放下文字渲染稳定、清晰，避免自绘弹层常见的发虚。</li>
 *   <li>弹层（{@code .combo-box-popup}）只在 CSS 里用「不透明背景 + 1px 实色边框」处理，
 *       不叠加 {@code dropshadow} 特效。dropshadow 会把文字所在节点渲染进离屏缓冲，
 *       在 Windows 上容易让文字发虚；同时也不强制 {@code -fx-font-smoothing-type: gray}
 *       （灰度抗锯齿比默认 LCD 更软）。</li>
 * </ul>
 *
 * @param <T> 选项类型
 */
final class SettingsSelect<T> extends ComboBox<T> {

    private Function<T, String> labelProvider;

    SettingsSelect(Function<T, String> labelProvider) {
        this.labelProvider = Objects.requireNonNull(labelProvider, "labelProvider");
        getStyleClass().add(StyleClasses.SETTINGS_SELECT);
        setFocusTraversable(true);
        applyLabelRenderer();
    }

    /** 设置展示文案的映射；设置后会立即用新映射刷新当前选中项的显示。 */
    void setLabelProvider(Function<T, String> labelProvider) {
        this.labelProvider = Objects.requireNonNull(labelProvider, "labelProvider");
        applyLabelRenderer();
    }

    /**
     * 语言/主题切换后，让当前选中项用最新的 labelProvider 重新渲染一次。
     * 通过重新套用渲染器触发 button cell 重建来实现。
     */
    void refreshDisplay() {
        applyLabelRenderer();
    }

    /** 给定选项返回其展示文案，便于外部（如测试或预览）直接核对 labelProvider 的结果。 */
    String displayOf(T item) {
        return labelProvider.apply(item);
    }

    /** 关闭可能打开的弹层（等价于 {@link ComboBox#hide()}）。 */
    void hideMenu() {
        hide();
    }

    private void applyLabelRenderer() {
        Callback<ListView<T>, ListCell<T>> factory = listView -> {
            LabelListCell<T> cell = new LabelListCell<>(labelProvider);
            // 弹层是独立的 Popup，不能通过 CSS 继承 ComboBox 的高度；直接绑定控件实际布局高度，
            // 让字号、主题或父级布局改变控件尺寸时，弹层选项同步保持同样的行高。
            cell.minHeightProperty().bind(heightProperty());
            cell.prefHeightProperty().bind(heightProperty());
            cell.maxHeightProperty().bind(heightProperty());
            return cell;
        };
        setButtonCell(new LabelListCell<>(labelProvider));
        setCellFactory(factory);
    }

    /** 只负责把选项渲染成 labelProvider 给出的文案，样式完全交给 CSS。 */
    private static final class LabelListCell<T> extends ListCell<T> {
        private final Function<T, String> labelProvider;

        LabelListCell(Function<T, String> labelProvider) {
            this.labelProvider = labelProvider;
        }

        /** 纯函数式地把选项映射为展示文案，便于在测试里直接断言而不依赖 protected 的 updateItem。 */
        String renderText(T item) {
            return labelProvider.apply(item);
        }

        @Override
        protected void updateItem(T item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || item == null) {
                setText(null);
                setGraphic(null);
            } else {
                setText(renderText(item));
            }
        }
    }
}
