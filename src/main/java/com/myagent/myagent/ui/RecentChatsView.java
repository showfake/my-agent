package com.myagent.myagent.ui;

import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.i18n.I18n;
import com.myagent.myagent.ui.icons.Icons;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.List;
import java.util.function.Consumer;

/**
 * 用于「文件系统中的项目之外创建的会话」的紧凑侧边栏分组。该分组刻意镜像项目会话行的样式，
 * 以便在 Recent 与 Projects 之间切换时不会引入第二种导航模式。
 */
public final class RecentChatsView extends VBox {
    private static final Runnable NO_OP = () -> {
    };
    private static final Consumer<String> STRING_NO_OP = ignored -> {
    };
    private static final Consumer<ConversationSummary> CONVERSATION_NO_OP = ignored -> {
    };
    // IDE 风格过渡：足够长以被感知为动作，又足够短而不挡路。镜像 WorkspaceTreeView 的
    // chevron 与面板时序，使 Recent 和 Projects 像是同一组件家族。
    private static final Duration TREE_ANIMATION_DURATION = Duration.millis(165);
    // 动画状态缓存于 chevron 节点上，这样在动画进行中再次切换可以停止上一次的
    // RotateTransition，而不是让两条时间线争抢角度。
    private static final String CHEVRON_TARGET_ROTATION =
            RecentChatsView.class.getName() + ".chevronTargetRotation";
    private static final String CHEVRON_ROTATION_TRANSITION =
            RecentChatsView.class.getName() + ".chevronRotationTransition";
    private static final String LIST_FADE_TRANSITION =
            RecentChatsView.class.getName() + ".listFadeTransition";

    private final Icons.AppIcon chevron = Icons.icon(Icons.CHEVRON_RIGHT, 18);
    private final Label title = new Label();
    private final Button newChatButton = iconButton(Icons.PENCIL, 16);
    private final HBox header = new HBox();
    private final VBox conversationList = new VBox();

    private I18n i18n;
    private boolean expanded = true;
    /** 最近分组自己的点击选中态；不复用项目树的 active/expanded 状态。 */
    private String selectedConversationId;
    private Runnable newChatAction = NO_OP;
    private Consumer<Boolean> expandedChangedAction = ignored -> {
    };
    private Consumer<String> conversationSelectedAction = STRING_NO_OP;
    private Consumer<ConversationSummary> togglePinAction = CONVERSATION_NO_OP;
    private Consumer<String> deleteConversationAction = STRING_NO_OP;
    private String fontFamilyValue;

    public RecentChatsView(I18n i18n) {
        this.i18n = i18n;
        getStyleClass().add(StyleClasses.RECENT_CHATS);
        buildLayout();
        bindActions();
        setTexts(i18n);
    }

    public void setTexts(I18n i18n) {
        this.i18n = i18n;
        title.setText(i18n.text("recent.title"));
        newChatButton.setTooltip(new Tooltip(i18n.text("chat.newConversation")));
        applyTooltipFont(newChatButton.getTooltip());
    }

    public void setFontFamilyValue(String fontFamilyValue) {
        this.fontFamilyValue = fontFamilyValue;
        applyTooltipFont(newChatButton.getTooltip());
    }

    public void render(List<ConversationSummary> conversations, String activeConversationId, boolean chatVisible) {
        if (chatVisible && activeConversationId != null && !activeConversationId.isBlank()) {
            selectedConversationId = activeConversationId;
        } else {
            selectedConversationId = null;
        }
        conversationList.getChildren().clear();
        for (ConversationSummary conversation : conversations) {
            conversationList.getChildren().add(conversationRow(
                    conversation,
                    chatVisible && conversation.id().equals(selectedConversationId)));
        }
        if (conversations.isEmpty()) {
            Label empty = new Label(i18n.text("recent.empty"));
            empty.getStyleClass().addAll(StyleClasses.WORKSPACE_EMPTY, StyleClasses.RECENT_EMPTY);
            conversationList.getChildren().add(empty);
        }
        // 重新应用当前的展开状态，但不让每次渲染都重播动画。
        applyExpanded(expanded, false);
    }

    public void setOnNewChat(Runnable action) {
        newChatAction = action == null ? NO_OP : action;
    }

    public void setOnExpandedChanged(Consumer<Boolean> action) {
        expandedChangedAction = action == null ? ignored -> { } : action;
    }

    public boolean isExpanded() {
        return expanded;
    }

    public void setExpanded(boolean expanded) {
        applyExpanded(expanded, false);
    }

    public void setOnConversationSelected(Consumer<String> action) {
        conversationSelectedAction = action == null ? STRING_NO_OP : action;
    }

    public void setOnTogglePin(Consumer<ConversationSummary> action) {
        togglePinAction = action == null ? CONVERSATION_NO_OP : action;
    }

    public void setOnDeleteConversation(Consumer<String> action) {
        deleteConversationAction = action == null ? STRING_NO_OP : action;
    }

    private void buildLayout() {
        chevron.getStyleClass().add(StyleClasses.WORKSPACE_NAV_CHEVRON);
        chevron.setRotate(90);
        title.getStyleClass().add(StyleClasses.WORKSPACE_TITLE);
        newChatButton.getStyleClass().add(StyleClasses.WORKSPACE_QUICK_BUTTON);

        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().addAll(StyleClasses.WORKSPACE_NAV_ROW, StyleClasses.RECENT_HEADER,
                StyleClasses.SIDEBAR_ROW);
        // Header 布局：title 在左、chevron 紧随其后（同一个"标识"分组），spacer 把
        // 右侧的菜单/新建对话按钮推到行尾。顺序与 WorkspaceTreeView 保持一致，
        // 让 Projects 和 Recent 在视觉上像是同一个组件家族。chevron 旋转规则与
        // WorkspaceTreeView 同步：展开 = 下 v、折叠 = 右 >。
        header.getChildren().addAll(title, chevron, spacer(), newChatButton);
        conversationList.getStyleClass().add(StyleClasses.RECENT_LIST);
        getChildren().addAll(header, conversationList);
    }

    private void bindActions() {
        header.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && !isInsideButton(event.getPickResult().getIntersectedNode())) {
                applyExpanded(!expanded, true);
            }
            // 最近分组是独立导航区域，不能把点击继续冒泡给外层项目容器。
            event.consume();
        });
        newChatButton.setOnAction(event -> newChatAction.run());
    }

    /**
     * 更新展开标记、动画旋转 chevron，并淡入/淡出会话列表以匹配 WorkspaceTreeView 的面板
     * 动画。当 {@code animated} 为 false 时立即应用视觉效果，这样由聊天存储变更触发的
     * 渲染不会在每次刷新时重播入场淡入。
     */
    private void applyExpanded(boolean next, boolean animated) {
        boolean changed = expanded != next;
        expanded = next;
        chevron.getProperties().put(CHEVRON_TARGET_ROTATION, next ? 90.0 : 0.0);
        if (animated) {
            rotateChevron(chevron, next ? 90.0 : 0.0, !sameRotation(chevron.getRotate(), next ? 90.0 : 0.0));
            animateConversationList(next);
        } else {
            stopChevronRotation(chevron);
            stopConversationListFade();
            chevron.setRotate(next ? 90 : 0);
            conversationList.setManaged(next);
            conversationList.setVisible(next);
            conversationList.setOpacity(next ? 1.0 : 0.0);
        }
        if (changed && animated) {
            expandedChangedAction.accept(next);
        }
    }

    private void animateConversationList(boolean show) {
        stopConversationListFade();
        conversationList.setManaged(true);
        conversationList.setVisible(true);
        FadeTransition fade = new FadeTransition(TREE_ANIMATION_DURATION, conversationList);
        fade.setFromValue(conversationList.getOpacity());
        fade.setToValue(show ? 1.0 : 0.0);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        fade.setOnFinished(event -> {
            conversationList.setManaged(show);
            conversationList.setVisible(show);
            if (conversationList.getProperties().get(LIST_FADE_TRANSITION) == fade) {
                conversationList.getProperties().remove(LIST_FADE_TRANSITION);
            }
        });
        conversationList.getProperties().put(LIST_FADE_TRANSITION, fade);
        fade.play();
    }

    private void stopConversationListFade() {
        Object existing = conversationList.getProperties().remove(LIST_FADE_TRANSITION);
        if (existing instanceof FadeTransition transition) {
            transition.stop();
        }
    }

    private void rotateChevron(Icons.AppIcon chevron, double targetAngle, boolean animated) {
        stopChevronRotation(chevron);
        if (!animated || sameRotation(chevron.getRotate(), targetAngle)) {
            chevron.setRotate(targetAngle);
            return;
        }
        RotateTransition rotate = new RotateTransition(TREE_ANIMATION_DURATION, chevron);
        rotate.setToAngle(targetAngle);
        rotate.setInterpolator(Interpolator.EASE_BOTH);
        rotate.setOnFinished(event -> {
            chevron.setRotate(targetAngle);
            if (chevron.getProperties().get(CHEVRON_ROTATION_TRANSITION) == rotate) {
                chevron.getProperties().remove(CHEVRON_ROTATION_TRANSITION);
            }
        });
        chevron.getProperties().put(CHEVRON_ROTATION_TRANSITION, rotate);
        rotate.play();
    }

    private void stopChevronRotation(Icons.AppIcon chevron) {
        Object existing = chevron.getProperties().remove(CHEVRON_ROTATION_TRANSITION);
        if (existing instanceof RotateTransition transition) {
            transition.stop();
        }
    }

    private boolean sameRotation(double currentAngle, double targetAngle) {
        return Math.abs(currentAngle - targetAngle) < 0.1;
    }

    private HBox conversationRow(ConversationSummary conversation, boolean selected) {
        Icons.AppIcon pin = Icons.icon(Icons.PIN, 15);
        pin.getStyleClass().add(StyleClasses.RECENT_PIN_ICON);
        pin.setManaged(conversation.pinned());
        pin.setVisible(conversation.pinned());

        Button titleButton = new Button(conversation.title());
        titleButton.getStyleClass().add(StyleClasses.WORKSPACE_CONVERSATION_TITLE);
        titleButton.setTextOverrun(OverrunStyle.ELLIPSIS);
        titleButton.setMaxWidth(Double.MAX_VALUE);
        titleButton.setOnAction(event -> conversationSelectedAction.accept(conversation.id()));
        HBox.setHgrow(titleButton, Priority.ALWAYS);

        Button rowMenuButton = iconButton(Icons.DOTS_HORIZONTAL, 15);
        rowMenuButton.getStyleClass().add(StyleClasses.WORKSPACE_CONVERSATION_MENU_BUTTON);
        ContextMenu menu = conversationMenu(conversation);
        rowMenuButton.setOnAction(event -> showMenu(menu, rowMenuButton));

        SidebarRow row = new SidebarRow(2, pin, titleButton, rowMenuButton);
        row.getProperties().put("recentConversationId", conversation.id());
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll(StyleClasses.WORKSPACE_CONVERSATION_ROW,
                StyleClasses.RECENT_CONVERSATION_ROW, StyleClasses.SIDEBAR_SUB_ROW);
        row.setSelected(selected);
        titleButton.setOnAction(event -> {
            // 先更新本组件的选中视觉，再把业务事件交给控制器；控制器不会反向修改项目树展开态。
            selectedConversationId = conversation.id();
            syncSelectedConversationStyle();
            conversationSelectedAction.accept(conversation.id());
        });
        row.setOnContextMenuRequested(event -> {
            WorkspaceTreeView.syncPopupTheme(menu, row, fontFamilyValue);
            menu.show(row, event.getScreenX(), event.getScreenY());
        });
        return row;
    }

    private void syncSelectedConversationStyle() {
        for (Node child : conversationList.getChildren()) {
            if (!(child instanceof HBox row)) {
                continue;
            }
            boolean selected = java.util.Objects.equals(
                    row.getProperties().get("recentConversationId"), selectedConversationId);
            if (row instanceof SidebarRow sidebarRow) {
                sidebarRow.setSelected(selected);
            }
            for (Node nested : row.getChildren()) {
                if (nested instanceof Button button) {
                    // 最近会话的选中态只由行背景表达；不要给按钮附加通用 selected 样式，
                    // 否则 app.css 会把标题字体提升为粗体。
                    button.getStyleClass().remove(StyleClasses.SELECTED);
                }
            }
        }
    }

    private ContextMenu conversationMenu(ConversationSummary conversation) {
        MenuItem pinItem = new MenuItem(
                conversation.pinned() ? i18n.text("recent.unpin") : i18n.text("recent.pin"),
                menuIcon(conversation.pinned() ? Icons.PIN_OFF : Icons.PIN));
        pinItem.setOnAction(event -> togglePinAction.accept(conversation));
        MenuItem deleteItem = new MenuItem(i18n.text("workspace.deleteConversation"), menuIcon(Icons.TRASH));
        deleteItem.setOnAction(event -> deleteConversationAction.accept(conversation.id()));
        return new ContextMenu(pinItem, deleteItem);
    }

    private void showMenu(ContextMenu menu, Node owner) {
        WorkspaceTreeView.syncPopupTheme(menu, owner, fontFamilyValue);
        menu.show(owner, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    private Icons.AppIcon menuIcon(String pathData) {
        Icons.AppIcon icon = Icons.icon(pathData, 15);
        icon.getStyleClass().add(StyleClasses.WORKSPACE_MENU_ICON);
        return icon;
    }

    private static Button iconButton(String pathData, int size) {
        Button button = new Button();
        Icons.AppIcon icon = Icons.icon(pathData, size);
        icon.getStyleClass().add(StyleClasses.WORKSPACE_ACTION_ICON);
        button.setGraphic(icon);
        button.getStyleClass().add(StyleClasses.WORKSPACE_ICON_BUTTON);
        return button;
    }

    private Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private boolean isInsideButton(Node node) {
        Node current = node;
        while (current != null) {
            if (current instanceof Button) {
                return true;
            }
            current = current.getParent();
        }
        return false;
    }

    private void applyTooltipFont(Tooltip tooltip) {
        if (tooltip != null && fontFamilyValue != null && !fontFamilyValue.isBlank()) {
            tooltip.setStyle("-fx-font-family: " + fontFamilyValue + ";");
        }
    }
}
