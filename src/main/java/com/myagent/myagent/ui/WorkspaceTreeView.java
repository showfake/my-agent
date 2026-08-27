package com.myagent.myagent.ui;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.chat.WorkDirectorySummary;
import com.myagent.myagent.chat.WorkspaceSummary;
import com.myagent.myagent.i18n.I18n;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.animation.TranslateTransition;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.MenuItem;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import com.myagent.myagent.ui.icons.Icons;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public final class WorkspaceTreeView extends VBox {
    static final int COLLAPSED_CONVERSATION_LIMIT = 5;
    static final int CONVERSATION_PAGE_SIZE = 10;

    private static final Runnable NO_OP = () -> {
    };
    private static final Consumer<String> STRING_NO_OP = ignored -> {
    };
    private static final Consumer<WorkspaceSummary> WORKSPACE_NO_OP = ignored -> {
    };
    private static final Consumer<WorkDirectorySummary> DIRECTORY_NO_OP = ignored -> {
    };
    // 主题样式类统一引用 StyleClasses 中的全局常量，避免与 app.css 选择器重复定义。
    private static final Duration TREE_ANIMATION_DURATION = Duration.millis(165);
    private static final String CHEVRON_TARGET_ROTATION = WorkspaceTreeView.class.getName() + ".chevronTargetRotation";
    private static final String CHEVRON_ROTATION_TRANSITION = WorkspaceTreeView.class.getName() + ".chevronRotationTransition";

    private final Icons.AppIcon workspaceNavChevron = Icons.icon(Icons.CHEVRON_RIGHT, 18);
    {
        workspaceNavChevron.getStyleClass().add(StyleClasses.WORKSPACE_NAV_CHEVRON);
    }
    private final Label title = new Label();
    private final Button createWorkspaceButton = iconButton(Icons.PLUS, 14);
    private final Button addDirectoryButton = iconButton(Icons.FOLDER_PLUS, 14);

    private final HBox workspaceNavRow = new HBox();
    private final VBox workspaceList = new VBox();
    private final VBox navigationList = new VBox();
    private final ScrollPane scrollPane = new ScrollPane(navigationList);
    private RecentChatsView recentChatsView;

    private I18n i18n;
    private Runnable workspaceNavAction = NO_OP;
    private Runnable createWorkspaceAction = NO_OP;
    private Consumer<String> addDirectoryAction = STRING_NO_OP;
    private Consumer<String> workspaceSelectedAction = STRING_NO_OP;
    private Consumer<WorkDirectorySummary> directorySelectedAction = DIRECTORY_NO_OP;
    private Consumer<String> conversationSelectedAction = STRING_NO_OP;
    private Consumer<String> loadMoreConversationsAction = STRING_NO_OP;
    private Consumer<String> collapseConversationsAction = STRING_NO_OP;
    private Consumer<String> deleteConversationAction = STRING_NO_OP;
    private Consumer<WorkspaceSummary> deleteWorkspaceAction = WORKSPACE_NO_OP;
    private Consumer<WorkDirectorySummary> togglePinAction = DIRECTORY_NO_OP;
    private Consumer<WorkDirectorySummary> showInFinderAction = DIRECTORY_NO_OP;
    private Consumer<WorkDirectorySummary> renameDirectoryAction = DIRECTORY_NO_OP;
    private Consumer<WorkDirectorySummary> archiveDirectoryAction = DIRECTORY_NO_OP;
    private Consumer<WorkDirectorySummary> summarizeProjectAction = DIRECTORY_NO_OP;
    private String activeWorkspaceId;
    private boolean workspacePanelExpanded = true;
    private String fontFamilyValue;
    private List<String> previousVisibleKeys = List.of();
    private boolean previousWorkspacePanelExpanded = true;
    private Set<String> previousExpandedWorkspaceIds = Set.of();
    private FadeTransition workspacePanelFade;
    private TranslateTransition workspacePanelSlide;

    public WorkspaceTreeView(I18n i18n) {
        this.i18n = i18n;
        getStyleClass().add(StyleClasses.WORKSPACE_TREE);
        buildLayout();
        bindActions();
        setTexts(i18n);
    }

    public void setTexts(I18n i18n) {
        this.i18n = i18n;
        title.setText(i18n.text("workspace.title"));
        createWorkspaceButton.setTooltip(new Tooltip(i18n.text("workspace.newWorkspace")));
        addDirectoryButton.setTooltip(new Tooltip(i18n.text("workspace.addDirectory")));
        applyFontFamilyToTooltip(createWorkspaceButton.getTooltip());
        applyFontFamilyToTooltip(addDirectoryButton.getTooltip());
    }

    public void setFontFamilyValue(String fontFamilyValue) {
        this.fontFamilyValue = fontFamilyValue;
        applyFontFamilyToTooltip(createWorkspaceButton.getTooltip());
        applyFontFamilyToTooltip(addDirectoryButton.getTooltip());
    }

    /**
     * 在同一个导航列中，把相邻的 Recent 分组追加到 Projects 分组之后。
     * 因此两个分组的标题共享同一个布局宿主，并具有一致的间距行为。
     */
    public void setRecentChatsView(RecentChatsView recentChatsView) {
        if (this.recentChatsView == recentChatsView) {
            return;
        }
        if (this.recentChatsView != null) {
            navigationList.getChildren().remove(this.recentChatsView);
        }
        this.recentChatsView = recentChatsView;
        if (recentChatsView != null) {
            navigationList.getChildren().add(recentChatsView);
        }
    }

    private void applyFontFamilyToTooltip(Tooltip tooltip) {
        if (tooltip == null || fontFamilyValue == null || fontFamilyValue.isBlank()) {
            return;
        }
        tooltip.setStyle("-fx-font-family: " + fontFamilyValue + ";");
    }

    /**
     * 保留旧测试和外部调用方的兼容入口；新的生产代码应直接传入侧边栏快照。
     */
    @Deprecated
    public void render(
            List<WorkspaceSummary> workspaces,
            WorkspaceSummary activeWorkspace,
            Map<String, List<ConversationSummary>> conversationsByWorkspace,
            Map<String, List<ConversationSummary>> conversationsByDirectory,
            Map<String, List<WorkDirectorySummary>> directoriesByWorkspace,
            Set<String> expandedProjectIds,
            Map<String, Integer> conversationLimitsByProject,
            String activeConversationId,
            String activeWorkDirectoryId,
            boolean chatVisible,
            boolean workspacePanelExpanded) {
        List<SidebarNavigation.WorkspaceItem> items = workspaces.stream()
                .map(workspace -> new SidebarNavigation.WorkspaceItem(
                        workspace,
                        directoriesByWorkspace.getOrDefault(workspace.id(), List.of()).stream()
                                .map(directory -> new SidebarNavigation.DirectoryItem(
                                        directory,
                                        conversationsByDirectory.getOrDefault(directory.id(), List.of())))
                                .toList(),
                        conversationsByWorkspace.getOrDefault(workspace.id(), List.of())))
                .toList();
        render(
                new SidebarNavigation(items, List.of()),
                activeWorkspace,
                expandedProjectIds,
                conversationLimitsByProject,
                activeConversationId,
                activeWorkDirectoryId,
                chatVisible,
                workspacePanelExpanded);
    }

    public void render(
            SidebarNavigation navigation,
            WorkspaceSummary activeWorkspace,
            Set<String> expandedProjectIds,
            Map<String, Integer> conversationLimitsByProject,
            String activeConversationId,
            String activeWorkDirectoryId,
            boolean chatVisible,
            boolean workspacePanelExpanded) {
        List<WorkspaceSummary> workspaces = navigation.workspaces().stream()
                .map(SidebarNavigation.WorkspaceItem::workspace)
                .toList();
        this.activeWorkspaceId = activeWorkspace == null ? null : activeWorkspace.id();
        this.workspacePanelExpanded = workspacePanelExpanded;
        syncWorkspaceNavState();

        if (!workspacePanelExpanded) {
            animateWorkspacePanel(false);
            previousVisibleKeys = List.of();
            previousExpandedWorkspaceIds = Set.copyOf(expandedProjectIds);
            previousWorkspacePanelExpanded = false;
            return;
        }

        scrollPane.setManaged(true);
        scrollPane.setVisible(true);
        List<String> visibleKeys = new ArrayList<>();
        List<Node> visibleRows = new ArrayList<>();
        List<ProjectRow> projectRows = new ArrayList<>();
        if (workspaces.isEmpty()) {
            Label empty = new Label(i18n.text("workspace.emptyWorkspaces"));
            empty.getStyleClass().add(StyleClasses.WORKSPACE_EMPTY);
            visibleRows.add(empty);
            visibleKeys.add("empty");
        }

        for (WorkspaceSummary workspace : workspaces) {
            SidebarNavigation.WorkspaceItem workspaceItem = navigation.workspaces().stream()
                    .filter(item -> item.workspace().id().equals(workspace.id()))
                    .findFirst()
                    .orElse(null);
            List<WorkDirectorySummary> directories = workspaceItem == null
                    ? List.of()
                    : workspaceItem.directories().stream()
                            .map(SidebarNavigation.DirectoryItem::directory)
                            .toList();
            boolean renderedWorkspaceRows = false;
            for (WorkDirectorySummary directory : directories) {
                if (directory.virtualDirectory()) {
                    continue;
                }
                projectRows.add(new ProjectRow(
                        workspace,
                        directory,
                        directory.id(),
                        conversationsForDirectory(navigation, directory.id())));
                renderedWorkspaceRows = true;
            }
            if (!renderedWorkspaceRows && !ChatStore.DEFAULT_WORKSPACE_ID.equals(workspace.id())) {
                WorkDirectorySummary virtualDirectory = firstVirtualDirectory(directories);
                String projectKey = virtualDirectory == null ? workspace.id() : virtualDirectory.id();
                List<ConversationSummary> conversations = virtualDirectory == null
                        ? workspaceItem == null ? List.of() : workspaceItem.conversations()
                        : conversationsForDirectory(navigation, virtualDirectory.id());
                projectRows.add(new ProjectRow(
                        workspace,
                        virtualDirectory,
                        projectKey,
                        conversations));
            }
        }
        projectRows.sort((first, second) -> Boolean.compare(second.pinned(), first.pinned()));
        for (ProjectRow project : projectRows) {
            addProjectRows(
                    visibleRows,
                    visibleKeys,
                    project.workspace(),
                    project.directory(),
                    project.projectKey(),
                    project.conversations(),
                    expandedProjectIds,
                    conversationLimitsByProject,
                    activeConversationId,
                    activeWorkDirectoryId,
                    chatVisible);
        }
        if (!workspaces.isEmpty() && visibleRows.isEmpty()) {
            Label empty = new Label(i18n.text("workspace.emptyDirectories"));
            empty.getStyleClass().add(StyleClasses.WORKSPACE_EMPTY);
            visibleRows.add(empty);
            visibleKeys.add("empty-directories");
        }
        reconcileVisibleRows(visibleKeys, visibleRows);
        animateWorkspacePanel(true);
        animateTreeChange(visibleKeys);
        previousVisibleKeys = visibleKeys;
        previousExpandedWorkspaceIds = Set.copyOf(expandedProjectIds);
        previousWorkspacePanelExpanded = true;
    }

    private List<ConversationSummary> conversationsForDirectory(
            SidebarNavigation navigation,
            String directoryId) {
        return navigation.workspaces().stream()
                .flatMap(item -> item.directories().stream())
                .filter(item -> item.directory().id().equals(directoryId))
                .findFirst()
                .map(SidebarNavigation.DirectoryItem::conversations)
                .orElseGet(List::of);
    }

    private record ProjectRow(
            WorkspaceSummary workspace,
            WorkDirectorySummary directory,
            String projectKey,
            List<ConversationSummary> conversations) {
        private boolean pinned() {
            return directory != null && directory.pinned();
        }
    }

    private void reconcileVisibleRows(List<String> visibleKeys, List<Node> visibleRows) {
        if (previousVisibleKeys.isEmpty()) {
            workspaceList.getChildren().setAll(visibleRows);
            return;
        }
        ObservableList<Node> currentRows = workspaceList.getChildren();
        List<Node> reconciledRows = new ArrayList<>(visibleRows.size());
        for (int index = 0; index < visibleRows.size(); index++) {
            Node replacement = visibleRows.get(index);
            if (index < previousVisibleKeys.size()
                    && index < currentRows.size()
                    && visibleKeys.get(index).equals(previousVisibleKeys.get(index))) {
                Node current = currentRows.get(index);
                syncReusableRowState(current, replacement);
                reconciledRows.add(current);
            } else {
                reconciledRows.add(replacement);
            }
        }
        currentRows.setAll(reconciledRows);
    }

    private void syncReusableRowState(Node current, Node replacement) {
        syncSelectedClass(current, replacement);
        if (current instanceof Labeled currentLabel && replacement instanceof Labeled replacementLabel) {
            currentLabel.setText(replacementLabel.getText());
            currentLabel.setDisable(replacementLabel.isDisable());
            currentLabel.setTooltip(replacementLabel.getTooltip());
        }
        if (current instanceof Icons.AppIcon currentIcon && replacement instanceof Icons.AppIcon replacementIcon) {
            syncReusableIconState(currentIcon, replacementIcon);
        }
        if (current instanceof Parent currentParent && replacement instanceof Parent replacementParent) {
            List<Node> currentChildren = currentParent.getChildrenUnmodifiable();
            List<Node> replacementChildren = replacementParent.getChildrenUnmodifiable();
            int childCount = Math.min(currentChildren.size(), replacementChildren.size());
            for (int index = 0; index < childCount; index++) {
                syncReusableRowState(currentChildren.get(index), replacementChildren.get(index));
            }
        }
    }

    private void syncReusableIconState(Icons.AppIcon currentIcon, Icons.AppIcon replacementIcon) {
        // 行节点会被复用以保留 hover/动画状态，因此必须显式同步 SVG path；否则工作区
        // 第一次渲染出的闭合文件夹会一直留在复用节点上，即使展开内容已经更新。
        currentIcon.syncPathFrom(replacementIcon);
        Object targetRotation = replacementIcon.getProperties().get(CHEVRON_TARGET_ROTATION);
        if (targetRotation instanceof Number rotation) {
            // 项目行在多次渲染中被复用，因此现有 chevron 必须接收新计算出的方向，
            // 而不是保留之前展开/折叠的角度。
            rotateChevron(currentIcon, rotation.doubleValue(), !sameRotation(currentIcon.getRotate(), rotation.doubleValue()));
            return;
        }
        currentIcon.setRotate(replacementIcon.getRotate());
    }

    private void syncSelectedClass(Node current, Node replacement) {
        if (replacement.getStyleClass().contains("selected")) {
            if (!current.getStyleClass().contains("selected")) {
                current.getStyleClass().add(StyleClasses.SELECTED);
            }
        } else {
            current.getStyleClass().removeAll("selected");
        }
    }

    private WorkDirectorySummary firstVirtualDirectory(List<WorkDirectorySummary> directories) {
        for (WorkDirectorySummary directory : directories) {
            if (directory.virtualDirectory()) {
                return directory;
            }
        }
        return null;
    }

    public void setOnWorkspaceNav(Runnable action) {
        workspaceNavAction = action == null ? NO_OP : action;
    }

    public void setOnCreateWorkspace(Runnable action) {
        createWorkspaceAction = action == null ? NO_OP : action;
    }

    public void setOnAddDirectory(Consumer<String> action) {
        addDirectoryAction = action == null ? STRING_NO_OP : action;
    }

    public void setOnWorkspaceSelected(Consumer<String> action) {
        workspaceSelectedAction = action == null ? STRING_NO_OP : action;
    }

    public void setOnDirectorySelected(Consumer<WorkDirectorySummary> action) {
        directorySelectedAction = action == null ? DIRECTORY_NO_OP : action;
    }

    public void setOnConversationSelected(Consumer<String> action) {
        conversationSelectedAction = action == null ? STRING_NO_OP : action;
    }

    public void setOnLoadMoreConversations(Consumer<String> action) {
        loadMoreConversationsAction = action == null ? STRING_NO_OP : action;
    }

    public void setOnCollapseConversations(Consumer<String> action) {
        collapseConversationsAction = action == null ? STRING_NO_OP : action;
    }

    public void setOnDeleteConversation(Consumer<String> action) {
        deleteConversationAction = action == null ? STRING_NO_OP : action;
    }

    public void setOnDeleteWorkspace(Consumer<WorkspaceSummary> action) {
        deleteWorkspaceAction = action == null ? WORKSPACE_NO_OP : action;
    }

    public void setOnTogglePin(Consumer<WorkDirectorySummary> action) {
        togglePinAction = action == null ? DIRECTORY_NO_OP : action;
    }

    public void setOnShowInFinder(Consumer<WorkDirectorySummary> action) {
        showInFinderAction = action == null ? DIRECTORY_NO_OP : action;
    }

    public void setOnRenameDirectory(Consumer<WorkDirectorySummary> action) {
        renameDirectoryAction = action == null ? DIRECTORY_NO_OP : action;
    }

    public void setOnArchiveDirectory(Consumer<WorkDirectorySummary> action) {
        archiveDirectoryAction = action == null ? DIRECTORY_NO_OP : action;
    }

    public void setOnSummarizeProject(Consumer<WorkDirectorySummary> action) {
        summarizeProjectAction = action == null ? DIRECTORY_NO_OP : action;
    }

    private void buildLayout() {
        workspaceNavChevron.getStyleClass().add(StyleClasses.WORKSPACE_NAV_CHEVRON);
        workspaceNavChevron.setRotate(workspacePanelExpanded ? 90 : 0);
        title.getStyleClass().add(StyleClasses.WORKSPACE_TITLE);
        // Header 布局：title 在左、chevron 紧随其后（同一个"标识"分组），spacer 把右侧
        // 的新建工作区/添加目录按钮推到行尾。chevron 旋转仍按展开状态切换
        // （展开 = 下 v、折叠 = 右 >），符合 IntelliJ 折叠惯例。
        workspaceNavRow.getChildren().addAll(
                title,
                workspaceNavChevron,
                createSpacer(),
                createWorkspaceButton,
                addDirectoryButton);
        workspaceNavRow.setAlignment(Pos.CENTER_LEFT);
        workspaceNavRow.getStyleClass().addAll(StyleClasses.WORKSPACE_NAV_ROW, StyleClasses.SIDEBAR_ROW);

        workspaceList.getStyleClass().add(StyleClasses.WORKSPACE_DIRECTORY_LIST);
        navigationList.getStyleClass().add(StyleClasses.WORKSPACE_NAVIGATION_LIST);
        navigationList.getChildren().setAll(workspaceNavRow, workspaceList);
        scrollPane.getStyleClass().add(StyleClasses.WORKSPACE_SCROLL);
        scrollPane.setFitToWidth(true);
        // 侧边栏保留滚轮/触控板滚动，但滚动条本身绝不能进入布局。仅靠 CSS 把 JavaFX
        // ScrollBar 设为透明是不够的：一旦展开内容溢出，其皮肤仍会预留最小条宽并压缩每一条
        // 导航行。NEVER 可在展开/折叠各状态间保持视口宽度稳定。
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        getChildren().add(scrollPane);
    }

    private void bindActions() {
        workspaceNavRow.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY
                    && !isInsideButton(event.getPickResult().getIntersectedNode())) {
                workspaceNavAction.run();
            }
            event.consume();
        });
        createWorkspaceButton.setOnAction(event -> createWorkspaceAction.run());
        addDirectoryButton.setOnAction(event -> addDirectoryAction.accept(activeWorkspaceId));
    }

    private void syncWorkspaceNavState() {
        workspaceNavRow.getStyleClass().removeAll("selected");
        rotateChevron(workspaceNavChevron, workspacePanelExpanded ? 90 : 0, previousWorkspacePanelExpanded != workspacePanelExpanded);
    }

    private void addProjectRows(
            List<Node> visibleRows,
            List<String> visibleKeys,
            WorkspaceSummary workspace,
            WorkDirectorySummary directory,
            String projectKey,
            List<ConversationSummary> conversations,
            Set<String> expandedProjectIds,
            Map<String, Integer> conversationLimitsByProject,
            String activeConversationId,
            String activeWorkDirectoryId,
            boolean chatVisible) {
        boolean expanded = expandedProjectIds.contains(projectKey);
        boolean previouslyExpanded = previousExpandedWorkspaceIds.contains(projectKey);
        boolean selected = workspace.id().equals(activeWorkspaceId)
                && (directory == null || directory.id().equals(activeWorkDirectoryId))
                && !hasVisibleActiveConversation(chatVisible, activeConversationId);

        HBox row = workspaceRow(workspace, directory, selected, expanded);
        visibleRows.add(row);
        visibleKeys.add("project:" + projectKey);

        if (!expanded) {
            return;
        }

        int visibleLimit = conversationLimitsByProject.getOrDefault(projectKey, COLLAPSED_CONVERSATION_LIMIT);
        int visibleCount = Math.min(visibleLimit, conversations.size());
        for (int index = 0; index < visibleCount; index++) {
            ConversationSummary conversation = conversations.get(index);
            visibleRows.add(conversationRow(
                    conversation,
                    chatVisible && conversation.id().equals(activeConversationId)));
            visibleKeys.add("conversation:" + conversation.id());
        }

        if (conversations.isEmpty()) {
            Label empty = new Label(i18n.text("workspace.emptyConversations"));
            empty.getStyleClass().addAll("workspace-empty", "workspace-conversation-empty");
            visibleRows.add(empty);
            visibleKeys.add("conversation-empty:" + projectKey);
        } else if (visibleCount < conversations.size() || visibleCount > COLLAPSED_CONVERSATION_LIMIT) {
            HBox pager = conversationPager(projectKey, visibleCount, conversations.size());
            visibleRows.add(pager);
            visibleKeys.add("pager:" + projectKey + ":" + visibleCount);
        }
    }

    private HBox workspaceRow(
            WorkspaceSummary workspace,
            WorkDirectorySummary primaryDirectory,
            boolean selected,
            boolean expanded) {
        // 文件夹图标直接表达该工作区的展开状态：闭合文件夹表示只显示项目行，
        // 打开文件夹表示下方正在展示会话/空状态/分页内容，避免用户只依赖右侧箭头猜测。
        Icons.AppIcon projectIcon = Icons.icon(expanded ? Icons.FOLDER_OPEN : Icons.FOLDER, 18);
        projectIcon.getStyleClass().add(StyleClasses.WORKSPACE_PROJECT_ICON);

        Label name = new Label(primaryDirectory == null || primaryDirectory.virtualDirectory()
                ? workspace.name()
                : primaryDirectory.name());
        name.getStyleClass().add(StyleClasses.WORKSPACE_DIRECTORY_NAME);
        name.setTextOverrun(OverrunStyle.ELLIPSIS);
        name.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(name, Priority.ALWAYS);

        HBox titleGroup = new HBox(name);
        titleGroup.setAlignment(Pos.CENTER_LEFT);
        titleGroup.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(titleGroup, Priority.ALWAYS);

        Button menuButton = iconButton(Icons.DOTS_HORIZONTAL, 13);
        menuButton.getStyleClass().add(StyleClasses.WORKSPACE_MENU_BUTTON);
        ContextMenu menu = workspaceMenu(workspace, primaryDirectory);
        menuButton.setOnAction(event -> showMenu(menu, menuButton));

        // 编辑动作与文件夹图标保持同一视觉重量；12px 在高 DPI 下会显得发虚且过细。
        Button renameButton = iconButton(Icons.PENCIL, 14);
        renameButton.getStyleClass().add(StyleClasses.WORKSPACE_QUICK_BUTTON);
        renameButton.setDisable(primaryDirectory == null);
        renameButton.setTooltip(new Tooltip(i18n.text("workspace.renameDirectory")));
        renameButton.setOnAction(event -> renameDirectoryAction.accept(primaryDirectory));

        SidebarRow row = new SidebarRow(6, projectIcon, titleGroup, menuButton, renameButton);
        row.getStyleClass().addAll(StyleClasses.WORKSPACE_DIRECTORY_ROW, StyleClasses.SIDEBAR_ROW);
        row.setSelected(selected);
        row.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY
                    && !isInsideButton(event.getPickResult().getIntersectedNode())) {
                if (primaryDirectory != null) {
                    directorySelectedAction.accept(primaryDirectory);
                } else {
                    workspaceSelectedAction.accept(workspace.id());
                }
            }
        });
        row.setOnContextMenuRequested(event -> showMenu(menu, row, event.getScreenX(), event.getScreenY()));
        return row;
    }

    private boolean hasVisibleActiveConversation(boolean chatVisible, String activeConversationId) {
        return chatVisible && activeConversationId != null && !activeConversationId.isBlank();
    }

    private HBox conversationRow(ConversationSummary conversation, boolean selected) {
        Button titleButton = new Button(conversation.title());
        titleButton.getStyleClass().add(StyleClasses.WORKSPACE_CONVERSATION_TITLE);
        if (selected) {
            titleButton.getStyleClass().add(StyleClasses.SELECTED);
        }
        titleButton.setTextOverrun(OverrunStyle.ELLIPSIS);
        titleButton.setWrapText(false);
        titleButton.setMaxWidth(Double.MAX_VALUE);
        titleButton.setOnAction(event -> conversationSelectedAction.accept(conversation.id()));
        HBox.setHgrow(titleButton, Priority.ALWAYS);

        Button menuButton = iconButton(Icons.DOTS_HORIZONTAL, 12);
        menuButton.getStyleClass().add(StyleClasses.WORKSPACE_CONVERSATION_MENU_BUTTON);
        ContextMenu menu = conversationMenu(conversation);
        menuButton.setOnAction(event -> showMenu(menu, menuButton));

        SidebarRow row = new SidebarRow(2, titleButton, menuButton);
        row.getStyleClass().addAll(StyleClasses.WORKSPACE_CONVERSATION_ROW, StyleClasses.SIDEBAR_SUB_ROW);
        row.setSelected(selected);
        row.setOnContextMenuRequested(event -> showMenu(menu, row, event.getScreenX(), event.getScreenY()));
        return row;
    }

    private HBox conversationPager(String workspaceId, int visibleCount, int totalCount) {
        HBox pager = new HBox(6);
        pager.getStyleClass().add(StyleClasses.WORKSPACE_CONVERSATION_PAGER);
        if (visibleCount < totalCount) {
            Button more = pagerButton(i18n.text("workspace.expand"));
            more.setOnAction(event -> loadMoreConversationsAction.accept(workspaceId));
            pager.getChildren().add(more);
        }
        if (visibleCount > COLLAPSED_CONVERSATION_LIMIT) {
            Button collapse = pagerButton(i18n.text("workspace.collapse"));
            collapse.setOnAction(event -> collapseConversationsAction.accept(workspaceId));
            pager.getChildren().add(collapse);
        }
        return pager;
    }

    private Button pagerButton(String text) {
        Button button = new Button(text);
        button.getStyleClass().add(StyleClasses.WORKSPACE_EXPAND_BUTTON);
        return button;
    }

    private ContextMenu workspaceMenu(WorkspaceSummary workspace, WorkDirectorySummary primaryDirectory) {
        MenuItem addDirectoryItem = new MenuItem(i18n.text("workspace.addDirectory"), menuIcon(Icons.FOLDER_PLUS));
        addDirectoryItem.setOnAction(event -> addDirectoryAction.accept(workspace.id()));

        MenuItem pinItem = new MenuItem(
                primaryDirectory != null && primaryDirectory.pinned()
                        ? i18n.text("workspace.unpin")
                        : i18n.text("workspace.pin"),
                menuIcon(primaryDirectory != null && primaryDirectory.pinned()
                        ? Icons.PIN_OFF
                        : Icons.PIN));
        pinItem.setDisable(primaryDirectory == null);
        pinItem.setOnAction(event -> togglePinAction.accept(primaryDirectory));

        MenuItem finderItem = new MenuItem(i18n.text("workspace.showInFinder"), menuIcon(Icons.FOLDER_OPEN));
        finderItem.setDisable(primaryDirectory == null
                || primaryDirectory.path() == null
                || primaryDirectory.path().isBlank());
        finderItem.setOnAction(event -> showInFinderAction.accept(primaryDirectory));

        MenuItem renameItem = new MenuItem(i18n.text("workspace.renameDirectory"), menuIcon(Icons.PENCIL));
        renameItem.setDisable(primaryDirectory == null);
        renameItem.setOnAction(event -> renameDirectoryAction.accept(primaryDirectory));

        MenuItem summarizeItem = new MenuItem(i18n.text("workspace.summarizeProject"), menuIcon(Icons.SPARKLES));
        summarizeItem.setDisable(primaryDirectory == null
                || primaryDirectory.path() == null
                || primaryDirectory.path().isBlank());
        summarizeItem.setOnAction(event -> summarizeProjectAction.accept(primaryDirectory));

        MenuItem archiveDirectoryItem = new MenuItem(i18n.text("workspace.archiveDirectory"), menuIcon(Icons.TRASH));
        archiveDirectoryItem.setDisable(primaryDirectory == null);
        archiveDirectoryItem.setOnAction(event -> archiveDirectoryAction.accept(primaryDirectory));

        MenuItem deleteWorkspaceItem = new MenuItem(i18n.text("workspace.deleteWorkspace"), menuIcon(Icons.TRASH));
        deleteWorkspaceItem.setDisable(ChatStore.DEFAULT_WORKSPACE_ID.equals(workspace.id()));
        deleteWorkspaceItem.setOnAction(event -> deleteWorkspaceAction.accept(workspace));

        return new ContextMenu(
                addDirectoryItem,
                pinItem,
                finderItem,
                renameItem,
                summarizeItem,
                archiveDirectoryItem,
                deleteWorkspaceItem);
    }

    private ContextMenu conversationMenu(ConversationSummary conversation) {
        MenuItem deleteItem = new MenuItem(i18n.text("workspace.deleteConversation"), menuIcon(Icons.TRASH));
        deleteItem.setOnAction(event -> deleteConversationAction.accept(conversation.id()));
        return new ContextMenu(deleteItem);
    }

    private void animateTreeChange(List<String> visibleKeys) {
        if (previousVisibleKeys.isEmpty() || previousVisibleKeys.equals(visibleKeys)) {
            return;
        }
        Set<String> previousKeys = Set.copyOf(previousVisibleKeys);
        for (int index = 0; index < visibleKeys.size() && index < workspaceList.getChildren().size(); index++) {
            if (previousKeys.contains(visibleKeys.get(index))) {
                continue;
            }
            Node node = workspaceList.getChildren().get(index);
            node.setOpacity(0);
            node.setTranslateY(-2);
            FadeTransition fade = new FadeTransition(TREE_ANIMATION_DURATION, node);
            fade.setFromValue(0);
            fade.setToValue(1);
            fade.setInterpolator(Interpolator.EASE_OUT);
            fade.setDelay(Duration.millis(Math.min(index * 6L, 42)));
            TranslateTransition slide = new TranslateTransition(TREE_ANIMATION_DURATION, node);
            slide.setToY(0);
            slide.setInterpolator(Interpolator.EASE_OUT);
            slide.setDelay(fade.getDelay());
            fade.play();
            slide.play();
        }
    }

    private void animateWorkspacePanel(boolean expanded) {
        if (workspacePanelFade != null) {
            workspacePanelFade.stop();
        }
        if (workspacePanelSlide != null) {
            workspacePanelSlide.stop();
        }
        if (previousWorkspacePanelExpanded == expanded) {
            workspaceList.setManaged(expanded);
            workspaceList.setVisible(expanded);
            workspaceList.setOpacity(1);
            workspaceList.setTranslateY(0);
            return;
        }
        if (expanded) {
            workspaceList.setManaged(true);
            workspaceList.setVisible(true);
            workspaceList.setOpacity(0);
            workspaceList.setTranslateY(-4);
        }

        FadeTransition fade = new FadeTransition(TREE_ANIMATION_DURATION, workspaceList);
        fade.setToValue(expanded ? 1 : 0);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        TranslateTransition slide = new TranslateTransition(TREE_ANIMATION_DURATION, workspaceList);
        slide.setToY(expanded ? 0 : -4);
        slide.setInterpolator(Interpolator.EASE_BOTH);
        fade.setOnFinished(event -> {
            if (!expanded && !workspacePanelExpanded) {
                workspaceList.setVisible(false);
                workspaceList.setManaged(false);
                workspaceList.setOpacity(1);
                workspaceList.setTranslateY(0);
            }
            workspacePanelFade = null;
            workspacePanelSlide = null;
        });
        workspacePanelFade = fade;
        workspacePanelSlide = slide;
        fade.play();
        slide.play();
    }

    private void rotateChevron(Icons.AppIcon chevron, double targetAngle, boolean animated) {
        chevron.getProperties().put(CHEVRON_TARGET_ROTATION, targetAngle);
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
        Object existingTransition = chevron.getProperties().remove(CHEVRON_ROTATION_TRANSITION);
        if (existingTransition instanceof RotateTransition transition) {
            transition.stop();
        }
    }

    private boolean sameRotation(double currentAngle, double targetAngle) {
        return Math.abs(currentAngle - targetAngle) < 0.1;
    }

    private void showMenu(ContextMenu menu, Node owner) {
        syncPopupTheme(menu, owner, fontFamilyValue);
        menu.show(owner, javafx.geometry.Side.BOTTOM, 0, 0);
    }

    private void showMenu(ContextMenu menu, Node owner, double screenX, double screenY) {
        syncPopupTheme(menu, owner, fontFamilyValue);
        menu.show(owner, screenX, screenY);
    }

    static void syncPopupTheme(ContextMenu menu, Node owner) {
        syncPopupTheme(menu, owner, null);
    }

    static void syncPopupTheme(ContextMenu menu, Node owner, String fontFamilyValue) {
        menu.getStyleClass().removeAll(StyleClasses.THEME_LIGHT, StyleClasses.THEME_DARK);
        if (owner.getScene() == null) {
            return;
        }
        // ContextMenu 渲染在自身的弹窗场景中，因此无法继承查找到的主题色或主窗口的内联
        // 字体样式。在显示前复制当前主题类与字体族，以保持 workspace.css 查找有效且菜单视觉一致。
        if (owner.getScene().getRoot().getStyleClass().contains(StyleClasses.THEME_DARK)) {
            menu.getStyleClass().add(StyleClasses.THEME_DARK);
        } else {
            menu.getStyleClass().add(StyleClasses.THEME_LIGHT);
        }
        if (fontFamilyValue != null && !fontFamilyValue.isBlank()) {
            menu.setStyle("-fx-font-family: " + fontFamilyValue + ";");
        }
    }

    private Icons.AppIcon menuIcon(String pathData) {
        Icons.AppIcon icon = Icons.icon(pathData, 16);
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

    private Region createSpacer() {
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
}
