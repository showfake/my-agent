package com.myagent.myagent.ui;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.chat.StoredChatMessage;
import com.myagent.myagent.chat.WorkDirectorySummary;
import com.myagent.myagent.chat.WorkspaceSummary;
import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.config.ConfigStore;
import com.myagent.myagent.config.JvmMemoryProfile;
import com.myagent.myagent.config.SidebarState;
import com.myagent.myagent.config.UiTheme;
import com.myagent.myagent.i18n.AppLanguage;
import com.myagent.myagent.i18n.I18n;
import com.myagent.myagent.llm.AgentRuntime;
import com.myagent.myagent.llm.AgentActivity;
import com.myagent.myagent.llm.AgentExecutionContext;
import com.myagent.myagent.llm.InteractionIntent;
import com.myagent.myagent.llm.ToolGroupCatalog;
import com.myagent.myagent.llm.interaction.UiInteractionValidationContext;
import com.myagent.myagent.llm.interaction.UiInteractionValidationException;
import com.myagent.myagent.llm.tools.RecentConversationDeletionProposal;
import com.myagent.myagent.llm.tools.RecentConversationDeletionTools;
import com.myagent.myagent.llm.tools.SettingsTools;
import com.myagent.myagent.settings.SettingsChangeProposal;
import com.myagent.myagent.settings.SettingsOption;
import com.myagent.myagent.settings.SettingsQuestion;
import com.myagent.myagent.ui.action.UiAction;
import com.myagent.myagent.ui.action.UiActionStatus;
import com.myagent.myagent.ui.icons.Icons;
import com.myagent.myagent.viewmodel.MainViewModel;
import io.agentscope.core.message.AssistantMessage;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.SystemMessage;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.tool.ToolGroup;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.Window;
import javafx.util.Duration;
import reactor.core.Disposable;

import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.function.UnaryOperator;
import java.util.function.Supplier;

public class MainController {
    private static final Logger LOGGER = Logger.getLogger(MainController.class.getName());
    private static final double JVM_MEMORY_THUMB_SIZE = 18.0;
    private static final double JVM_MEMORY_TRACK_CENTER_Y = 14.0;
    private static final double JVM_MEMORY_TICK_Y = 28.0;
    private static final double JVM_MEMORY_LABEL_Y = 40.0;
    private static final Duration TOAST_DURATION = Duration.seconds(1.8);
    // IDE 风格过渡：足够细微，绝不会延迟点击；又足够长，能被感知为有意为之的动作。
    // 远低于 120ms 在高刷新率屏幕上会像闪烁，远高于 200ms 则显得迟钝。
    private static final Duration PAGE_FADE_DURATION = Duration.millis(140);
    private static final Duration TOAST_FADE_IN_DURATION = Duration.millis(140);
    private static final Duration TOAST_FADE_OUT_DURATION = Duration.millis(120);
    private static final int UI_ACTION_MAX_DELIVERY_ATTEMPTS = 2;
    private static final int TITLE_MAX_CHARACTERS = 42;
    private static final double SIDEBAR_MIN_WIDTH = 168.0;
    private static final double SIDEBAR_PREFERRED_WIDTH = 240.0;
    private static final double SIDEBAR_COMPACT_WIDTH_RATIO = 0.22;

    private final ConfigStore configStore;
    // ChatStore 在窗口显示前同步创建（见 MyAgentApplication.createInitialViewModel），
    // 因此此处始终可用。
    private final ChatStore chatStore;
    private final AgentRuntime agentRuntime;
    private final MainViewModel viewModel;
    private final I18n i18n;
    private final BorderPane root = new BorderPane();
    private final VBox sidebar = new VBox();
    private final Label productScope = new Label();
    private final Button chatNav = new Button();
    private final WorkspaceTreeView workspaceTree;
    private final RecentChatsView recentChats;
    private final Button settingsNav = new Button();
    private final StackPane content = new StackPane();
    private final ChatView chatView = new ChatView();
    private final StackPane settingsPage = new StackPane();
    private final VBox settingsContent = new VBox();
    private final Label settingsTitle = new Label();
    private final Label connectionTitle = new Label();
    private final Label modelLimitsTitle = new Label();
    private final Label preferencesTitle = new Label();
    private final TextField baseUrlField = new TextField();
    private final PasswordField apiKeyField = new PasswordField();
    private final TextField modelNameField = new TextField();
    private final TextField maxContextTokensField = new TextField();
    private final TextField maxOutputTokensField = new TextField();
    private final SettingsSelect<AppLanguage> languageCombo = new SettingsSelect<>(AppLanguage::label);
    private final SettingsSelect<UiTheme> themeCombo = new SettingsSelect<>(this::themeLabel);
    private final SettingsSelect<String> fontCombo = new SettingsSelect<>(font -> font);
    private final SettingsSelect<Integer> fontSizeCombo = new SettingsSelect<>(size -> Integer.toString(size));
    private final Slider jvmMemorySlider = new Slider(0, 3, 3);
    private final Button saveButton = new Button();
    private final Label toastLabel = new Label();
    private final PauseTransition toastDismiss = new PauseTransition(TOAST_DURATION);
    private final Label baseUrlLabel = new Label();
    private final Label apiKeyLabel = new Label();
    private final Label modelNameLabel = new Label();
    private final Label maxContextTokensLabel = new Label();
    private final Label maxOutputTokensLabel = new Label();
    private final Label languageLabel = new Label();
    private final Label themeLabel = new Label();
    private final Label fontLabel = new Label();
    private final Label fontSizeLabel = new Label();
    private final Label jvmMemoryLabel = new Label();
    // conversation 只保存真正发给模型的消息；界面上展示的本地化文案可能与模型输入不同。
    private final List<Msg> conversation = new ArrayList<>();
    private final Set<String> expandedProjectIds = new HashSet<>();
    private List<WorkspaceSummary> workspaces = new ArrayList<>();
    // 使用单个不可变快照，确保工作区、目录和会话之间的关联始终来自同一次刷新。
    private SidebarNavigation sidebarNavigation = new SidebarNavigation(List.of(), List.of());
    private final Map<String, Integer> conversationLimitsByProject = new LinkedHashMap<>();
    private final List<Region> jvmMemoryTickMarks = new ArrayList<>();
    private final List<Label> jvmMemoryTickLabels = new ArrayList<>();

    private AppSettings settings;
    private Scene scene;
    private WorkspaceSummary activeWorkspace;
    private String activeWorkDirectoryId;
    private String activeConversationId;
    private boolean workspacePanelExpanded = true;
    /** 标题生成按会话隔离，避免并发首轮回复互相覆盖或无法取消。 */
    private final Map<String, Disposable> titleStreamsByConversation = new ConcurrentHashMap<>();
    // 流式请求按会话保存；导航只替换可见内容，不再拥有或取消后台请求。
    private final Map<String, StreamSession> runningSessions = new LinkedHashMap<>();
    private Pane jvmMemorySliderPane;
    private Region jvmMemoryTrack;
    private Region jvmMemoryThumb;

    public MainController(MainViewModel viewModel) {
        this.viewModel = viewModel;
        this.configStore = viewModel.configStore();
        // ChatStore 在窗口显示前同步创建，因此始终存在。
        this.chatStore = viewModel.chatStore();
        this.settings = viewModel.settings();
        this.agentRuntime = viewModel.agentRuntime();
        this.i18n = viewModel.i18n();
        fontSizeCombo.setLabelProvider(size -> i18n.text("settings.fontSize.value", size));
        this.workspaceTree = new WorkspaceTreeView(i18n);
        this.recentChats = new RecentChatsView(i18n);
        this.workspaceTree.setRecentChatsView(recentChats);
        loadSidebarState();
        recentChats.setOnExpandedChanged(ignored -> persistSidebarState());
        BundledFonts.load();
        buildLayout();
        bindActions();
        loadSettingsIntoControls();
        refreshTexts();
        // 聊天存储已经打开，因此写控件默认启用，且初始会话在构造期间同步加载。
        loadInitialConversation();
        showChat();
    }

    public BorderPane getRoot() {
        return root;
    }

    public void attach(Scene scene) {
        this.scene = scene;
        applyTheme();
    }

    /**
     * 在应用关闭前停止所有后台流和 JavaFX 定时器，避免 stop() 关闭 ChatStore 后仍有回调写库。
     */
    public void shutdown() {
        for (StreamSession session : new ArrayList<>(runningSessions.values())) {
            session.stopTimers();
            Disposable stream = session.stream();
            if (stream != null && !stream.isDisposed()) {
                if (stream instanceof AgentRuntime.InterruptibleStream interruptible) {
                    interruptible.interrupt();
                }
                stream.dispose();
            }
        }
        runningSessions.clear();
        for (Disposable stream : titleStreamsByConversation.values()) {
            if (stream != null && !stream.isDisposed()) {
                stream.dispose();
            }
        }
        titleStreamsByConversation.clear();
        toastDismiss.stop();
    }

    private void buildLayout() {
        root.getStyleClass().add(StyleClasses.APP_ROOT);
        buildSidebar();
        buildSettingsPage();
        configureResponsiveSidebar();
        content.getChildren().addAll(chatView, settingsPage);
        buildToast();
        // 侧栏、分隔线和工作区属于同一水平布局；分隔线独占 1px，任何页面都无法覆盖。
        HBox workbench = new HBox(sidebar, new LayoutDivider(Orientation.VERTICAL), content);
        workbench.setFillHeight(true);
        content.setMinWidth(0);
        content.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(content, Priority.ALWAYS);
        root.setCenter(workbench);
    }

    private void configureResponsiveSidebar() {
        // BorderPane 使用左侧节点的首选宽度，因此绑定它可在紧凑窗口上保持工具窗口可用，
        // 同时保留正常的 IntelliJ 风格 240px 侧边栏。
        sidebar.setMinWidth(SIDEBAR_MIN_WIDTH);
        sidebar.setMaxWidth(SIDEBAR_PREFERRED_WIDTH);
        sidebar.prefWidthProperty().bind(Bindings.createDoubleBinding(
                () -> Math.clamp(root.getWidth() * SIDEBAR_COMPACT_WIDTH_RATIO, SIDEBAR_MIN_WIDTH, SIDEBAR_PREFERRED_WIDTH),
                root.widthProperty()));
    }

    private void buildToast() {
        // Toast 叠在内容区底部但浮在 composer 上方，避免贴着分隔线造成“嵌在边框里”
        // 的错觉；它仍不参与页面布局，不会撑开聊天或设置页面。
        toastLabel.getStyleClass().add(StyleClasses.TOAST);
        toastLabel.setVisible(false);
        toastLabel.setManaged(false);
        toastLabel.setMouseTransparent(true);
        StackPane.setAlignment(toastLabel, Pos.BOTTOM_CENTER);
        StackPane.setMargin(toastLabel, new javafx.geometry.Insets(0, 0, 56, 0));
        content.getChildren().add(toastLabel);
        // 隐藏前先淡出，让关闭看起来像动作而不是突然切断；新的 toast 在 showToast() 中
        // 淡入播放前会把不透明度重置为 1.0，因此连续出现的 toast 不会叠加过期的透明度。
        toastDismiss.setOnFinished(event -> fadeOutToastAndHide());
    }

    private void buildSidebar() {
        BrandMark brand = new BrandMark(32);
        Label productName = new Label("My Agent");
        productName.getStyleClass().add(StyleClasses.BRAND_TITLE);
        productScope.getStyleClass().add(StyleClasses.BRAND_SUBTITLE);
        VBox brandText = new VBox(1, productName, productScope);
        HBox brandRow = new HBox(10, brand, brandText);
        brandRow.setAlignment(Pos.CENTER_LEFT);
        brandRow.getStyleClass().add(StyleClasses.BRAND_ROW);
        chatNav.getStyleClass().addAll("nav-button", "selected", StyleClasses.SIDEBAR_ROW);
        settingsNav.getStyleClass().addAll(StyleClasses.NAV_BUTTON, StyleClasses.SIDEBAR_ROW);
        // IntelliJ 风格侧边栏：图标 + 文字。nav-button 已预留 graphic 在文字左侧的布局。
        Icons.AppIcon chatIcon = Icons.icon(Icons.CHAT, 18);
        Icons.AppIcon settingsIcon = Icons.icon(Icons.SETTINGS, 18);
        chatIcon.setTranslateY(-1);
        settingsIcon.setTranslateY(-1);
        chatNav.setGraphic(chatIcon);
        settingsNav.setGraphic(settingsIcon);
        VBox.setVgrow(workspaceTree, Priority.ALWAYS);
        Region spacer = new Region();
        sidebar.getStyleClass().add(StyleClasses.SIDEBAR);
        sidebar.getChildren().addAll(brandRow, chatNav, workspaceTree, spacer, settingsNav);
    }

    private void buildSettingsPage() {
        settingsPage.getStyleClass().add(StyleClasses.PAGE);
        settingsContent.getStyleClass().add(StyleClasses.PAGE);
        HBox header = new HBox(settingsTitle);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add(StyleClasses.PAGE_HEADER);

        languageCombo.setItems(FXCollections.observableArrayList(AppLanguage.values()));
        themeCombo.setItems(FXCollections.observableArrayList(UiTheme.values()));
        fontCombo.setItems(FXCollections.observableArrayList(availableUiFonts()));
        fontSizeCombo.setItems(FXCollections.observableArrayList(13, 14, 15, 16, 17, 18));
        configureTokenField(maxContextTokensField);
        configureTokenField(maxOutputTokensField);
        // PasswordField 的实心圆会跟随全局 UI 字号等比放大；单独标记 API Key，
        // 让 CSS 只收紧掩码视觉，不改变设置页其它输入框的字号和尺寸。
        apiKeyField.getStyleClass().add(StyleClasses.API_KEY_FIELD);
        jvmMemorySlider.setMajorTickUnit(1);
        jvmMemorySlider.setMinorTickCount(0);
        jvmMemorySlider.setBlockIncrement(1);
        jvmMemorySlider.setSnapToTicks(true);
        jvmMemorySlider.setShowTickMarks(false);
        jvmMemorySlider.setShowTickLabels(false);
        VBox jvmMemoryScale = new VBox(createJvmMemorySliderPane());
        jvmMemoryScale.getStyleClass().add(StyleClasses.SLIDER_SCALE);
        refreshJvmMemoryTickLabels();

        connectionTitle.getStyleClass().add(StyleClasses.SETTINGS_SECTION_TITLE);
        modelLimitsTitle.getStyleClass().add(StyleClasses.SETTINGS_SECTION_TITLE);
        preferencesTitle.getStyleClass().add(StyleClasses.SETTINGS_SECTION_TITLE);

        VBox connectionCard = new VBox(14,
                connectionTitle,
                settingRow(baseUrlLabel, baseUrlField),
                settingRow(apiKeyLabel, apiKeyField),
                settingRow(modelNameLabel, modelNameField));
        connectionCard.getStyleClass().add(StyleClasses.SETTINGS_CARD);

        VBox modelLimitsCard = new VBox(14,
                modelLimitsTitle,
                settingRow(maxContextTokensLabel, maxContextTokensField),
                settingRow(maxOutputTokensLabel, maxOutputTokensField));
        modelLimitsCard.getStyleClass().add(StyleClasses.SETTINGS_CARD);

        VBox preferencesCard = new VBox(14,
                preferencesTitle,
                settingRow(languageLabel, languageCombo),
                settingRow(themeLabel, themeCombo),
                settingRow(fontLabel, fontCombo),
                settingRow(fontSizeLabel, fontSizeCombo),
                settingRow(jvmMemoryLabel, jvmMemoryScale));
        preferencesCard.getStyleClass().add(StyleClasses.SETTINGS_CARD);

        VBox form = new VBox(14,
                connectionCard,
                modelLimitsCard,
                preferencesCard,
                saveButton);
        form.getStyleClass().add(StyleClasses.SETTINGS_FORM);
        // 表单刻意不限制宽度上限：它应随窗口一起扩展，让卡片和输入框填满可用空间。
        // 固定的左右留白来自 .settings-content 的内边距（见 app.css），它能在全屏时
        // 保持布局正常，而不是用一个硬性 max-width 让页面显得残缺/狭窄。
        ScrollPane formScroll = new ScrollPane(form);
        formScroll.getStyleClass().add(StyleClasses.SETTINGS_SCROLL);
        // 二者都满足：表单跟随视口宽度（页面的内边距预留了两侧边距），并填满页面高度。
        formScroll.setFitToWidth(true);
        formScroll.setFitToHeight(true);
        formScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        formScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(formScroll, Priority.ALWAYS);
        saveButton.getStyleClass().add(StyleClasses.PRIMARY_BUTTON);
        settingsContent.getChildren().addAll(
                header,
                new LayoutDivider(Orientation.HORIZONTAL),
                formScroll);
        settingsPage.getChildren().addAll(settingsContent);
    }

    private void configureTokenField(TextField field) {
        UnaryOperator<TextFormatter.Change> digitsOnly = change ->
                change.getControlNewText().matches("\\d{0,9}") ? change : null;
        field.setTextFormatter(new TextFormatter<>(digitsOnly));
    }

    private HBox settingRow(Label label, Node field) {
        label.getStyleClass().add(StyleClasses.SETTING_LABEL);
        HBox row = new HBox(14, label, field);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add(StyleClasses.SETTING_ROW);
        HBox.setHgrow(field, Priority.ALWAYS);
        if (field instanceof Region region) {
            // 字段随行一起扩展以填满可用宽度；两侧边距来自 .settings-content 的内边距，而非硬性上限。
            region.setMinWidth(0);
            region.setMaxWidth(Double.MAX_VALUE);
        }
        row.setMinWidth(0);
        return row;
    }

    private Region createSpacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    private Pane createJvmMemorySliderPane() {
        jvmMemorySliderPane = new Pane();
        jvmMemorySliderPane.getStyleClass().add(StyleClasses.MEMORY_SLIDER_CONTROL);
        jvmMemorySliderPane.setMaxWidth(Double.MAX_VALUE);
        jvmMemorySliderPane.widthProperty().addListener((observable, oldValue, newValue) -> layoutJvmMemorySlider());

        // JavaFX Slider 默认刻度在中英文标签下不够稳定，这里用一个隐藏值控件加自绘轨道保证尺寸可控。
        jvmMemoryTrack = new Region();
        jvmMemoryTrack.getStyleClass().add(StyleClasses.MEMORY_SLIDER_TRACK);
        jvmMemoryTrack.setManaged(false);
        jvmMemorySliderPane.getChildren().add(jvmMemoryTrack);

        for (JvmMemoryProfile ignored : JvmMemoryProfile.values()) {
            Region tickMark = new Region();
            tickMark.getStyleClass().add(StyleClasses.SLIDER_TICK_MARK);
            tickMark.setManaged(false);
            jvmMemoryTickMarks.add(tickMark);
            jvmMemorySliderPane.getChildren().add(tickMark);

            Label tickLabel = new Label();
            tickLabel.getStyleClass().add(StyleClasses.SLIDER_TICK_LABEL);
            tickLabel.setManaged(false);
            jvmMemoryTickLabels.add(tickLabel);
            jvmMemorySliderPane.getChildren().add(tickLabel);
        }

        jvmMemoryThumb = new Region();
        jvmMemoryThumb.getStyleClass().add(StyleClasses.MEMORY_SLIDER_THUMB);
        jvmMemoryThumb.setManaged(false);
        jvmMemorySliderPane.getChildren().add(jvmMemoryThumb);
        jvmMemorySliderPane.setOnMousePressed(event -> updateJvmMemoryFromPointer(event.getX()));
        jvmMemorySliderPane.setOnMouseDragged(event -> updateJvmMemoryFromPointer(event.getX()));

        return jvmMemorySliderPane;
    }

    private void bindActions() {
        chatNav.setOnAction(event -> newRecentConversation());
        settingsNav.setOnAction(event -> showSettings());
        chatView.setOnNewConversation(this::newConversation);
        chatView.setOnSend(this::sendMessage);
        chatView.setOnStop(this::stopActiveResponse);
        chatView.setOnCodeCopied(() -> showToast(i18n.text("chat.copySuccess")));
        workspaceTree.setOnWorkspaceNav(this::toggleWorkspacePanel);
        workspaceTree.setOnCreateWorkspace(this::createWorkspace);
        workspaceTree.setOnAddDirectory(this::addWorkDirectory);
        workspaceTree.setOnWorkspaceSelected(this::selectWorkspace);
        workspaceTree.setOnDirectorySelected(this::selectWorkDirectory);
        workspaceTree.setOnConversationSelected(this::selectConversation);
        workspaceTree.setOnLoadMoreConversations(this::loadMoreWorkspaceConversations);
        workspaceTree.setOnCollapseConversations(this::collapseWorkspaceConversations);
        workspaceTree.setOnDeleteConversation(this::archiveConversation);
        workspaceTree.setOnDeleteWorkspace(this::archiveWorkspace);
        workspaceTree.setOnTogglePin(this::toggleWorkDirectoryPinned);
        workspaceTree.setOnShowInFinder(this::showWorkDirectoryInFinder);
        workspaceTree.setOnRenameDirectory(this::renameWorkDirectory);
        workspaceTree.setOnArchiveDirectory(this::archiveWorkDirectory);
        workspaceTree.setOnSummarizeProject(this::summarizeProject);
        recentChats.setOnNewChat(this::newRecentConversation);
        // 最近会话是独立导航入口：切换会话即可，不应隐式展开对应的项目树节点。
        recentChats.setOnConversationSelected(this::selectConversationFromRecent);
        recentChats.setOnTogglePin(this::toggleConversationPinned);
        recentChats.setOnDeleteConversation(this::archiveConversation);
        saveButton.setOnAction(event -> saveSettings());
        jvmMemorySlider.valueProperty().addListener((observable, oldValue, newValue) -> updateJvmMemoryValueLabel());
    }

    private void loadSettingsIntoControls() {
        baseUrlField.setText(settings.baseUrl());
        apiKeyField.setText(settings.apiKey());
        modelNameField.setText(settings.modelName());
        maxContextTokensField.setText(Integer.toString(settings.maxContextTokens()));
        maxOutputTokensField.setText(Integer.toString(settings.maxOutputTokens()));
        languageCombo.setValue(settings.language());
        themeCombo.setValue(settings.theme());
        fontCombo.setValue(resolveUiFont(settings.uiFont()));
        fontSizeCombo.setValue(settings.uiFontSize());
        jvmMemorySlider.setValue(settings.jvmMemoryProfile().sliderIndex());
        updateJvmMemoryValueLabel();
    }

    private void refreshTexts() {
        chatNav.setText(i18n.text("nav.chat"));
        settingsNav.setText(i18n.text("nav.settings"));
        workspaceTree.setTexts(i18n);
        recentChats.setTexts(i18n);
        productScope.setText(i18n.text("app.scope"));
        chatView.setTexts(i18n);
        settingsTitle.setText(i18n.text("settings.title"));
        connectionTitle.setText(i18n.text("settings.connection"));
        modelLimitsTitle.setText(i18n.text("settings.modelLimits"));
        preferencesTitle.setText(i18n.text("settings.preferences"));
        baseUrlLabel.setText(i18n.text("settings.baseUrl"));
        apiKeyLabel.setText(i18n.text("settings.apiKey"));
        modelNameLabel.setText(i18n.text("settings.model"));
        maxContextTokensLabel.setText(i18n.text("settings.maxContextTokens"));
        maxOutputTokensLabel.setText(i18n.text("settings.maxOutputTokens"));
        languageLabel.setText(i18n.text("settings.language"));
        themeLabel.setText(i18n.text("settings.theme"));
        fontLabel.setText(i18n.text("settings.font"));
        fontSizeLabel.setText(i18n.text("settings.fontSize"));
        jvmMemoryLabel.setText(i18n.text("settings.jvmMemory"));
        languageCombo.refreshDisplay();
        themeCombo.refreshDisplay();
        fontCombo.refreshDisplay();
        fontSizeCombo.refreshDisplay();
        refreshJvmMemoryTickLabels();
        updateJvmMemoryValueLabel();
        saveButton.setText(i18n.text("settings.save"));
        syncSidebarSelection();
        renderWorkspaceTree();
        if (!chatView.hasMessages()) {
            setStatus(i18n.text("chat.ready"));
        }
    }

    private void loadInitialConversation() {
        refreshConversations();
        Optional<ConversationSummary> firstConversation = firstVisibleConversation();
        if (firstConversation.isPresent()) {
            // 启动时只恢复会话内容，不改变用户上次保存的侧边栏展开状态。
            selectConversation(firstConversation.get().id(), false);
        } else {
            newConversation();
        }
    }

    private void refreshConversations() {
        refreshWorkspaceData();
        syncSidebarSelection();
        renderWorkspaceTree();
    }

    private void refreshWorkspaceData() {
        sidebarNavigation = SidebarNavigation.load(chatStore);
        workspaces = sidebarNavigation.workspaces().stream()
                .map(SidebarNavigation.WorkspaceItem::workspace)
                .toList();
        if (activeWorkspace == null || workspaces.stream().noneMatch(workspace -> workspace.id().equals(activeWorkspace.id()))) {
            activeWorkspace = workspaces.stream()
                    .filter(workspace -> ChatStore.DEFAULT_WORKSPACE_ID.equals(workspace.id()))
                    .findFirst()
                    .orElse(workspaces.getFirst());
        } else {
            activeWorkspace = workspaces.stream()
                    .filter(workspace -> workspace.id().equals(activeWorkspace.id()))
                    .findFirst()
                    .orElse(activeWorkspace);
        }

        for (SidebarNavigation.WorkspaceItem workspace : sidebarNavigation.workspaces()) {
            for (SidebarNavigation.DirectoryItem directory : workspace.directories()) {
                conversationLimitsByProject.putIfAbsent(
                        directory.directory().id(), WorkspaceTreeView.COLLAPSED_CONVERSATION_LIMIT);
            }
        }

        List<WorkDirectorySummary> workDirectories = directoriesForWorkspace(activeWorkspace.id());
        if (workDirectories.isEmpty()) {
            activeWorkDirectoryId = null;
            activeConversationId = null;
            conversation.clear();
            chatView.clearMessages();
            return;
        }
        if (activeWorkDirectoryId == null
                || workDirectories.stream().noneMatch(directory -> directory.id().equals(activeWorkDirectoryId))) {
            activeWorkDirectoryId = workDirectories.getFirst().id();
        }
    }

    private Optional<ConversationSummary> firstVisibleConversation() {
        for (WorkspaceSummary workspace : workspaces) {
            List<ConversationSummary> conversations = conversationsForWorkspace(workspace.id());
            if (!conversations.isEmpty()) {
                return Optional.of(conversations.getFirst());
            }
        }
        return Optional.empty();
    }

    private void renderWorkspaceTree() {
        workspaceTree.render(
                sidebarNavigation,
                activeWorkspace,
                expandedProjectIds,
                conversationLimitsByProject,
                activeConversationId,
                activeWorkDirectoryId,
                chatView.isVisible(),
                workspacePanelExpanded);
        recentChats.render(sidebarNavigation.recentConversations(), activeConversationId, chatView.isVisible());
    }

    private void loadSidebarState() {
        SidebarState state = configStore.loadSidebarState();
        workspacePanelExpanded = state.workspacePanelExpanded();
        expandedProjectIds.clear();
        expandedProjectIds.addAll(state.expandedProjectIds());
        recentChats.setExpanded(state.recentExpanded());
    }

    private void persistSidebarState() {
        configStore.saveSidebarState(new SidebarState(
                workspacePanelExpanded,
                expandedProjectIds,
                recentChats.isExpanded()));
    }

    private List<WorkDirectorySummary> directoriesForWorkspace(String workspaceId) {
        return sidebarNavigation.workspaces().stream()
                .filter(item -> item.workspace().id().equals(workspaceId))
                .findFirst()
                .map(item -> item.directories().stream().map(SidebarNavigation.DirectoryItem::directory).toList())
                .orElseGet(List::of);
    }

    /** 在所有 workspace 中反查当前会话绑定的工作目录路径。 */
    private String findActiveWorkDirectoryPath() {
        if (activeWorkDirectoryId == null || activeWorkDirectoryId.isBlank()) {
            return null;
        }
        return sidebarNavigation.workspaces().stream()
                .flatMap(item -> item.directories().stream())
                .map(SidebarNavigation.DirectoryItem::directory)
                .filter(directory -> activeWorkDirectoryId.equals(directory.id()))
                .findFirst()
                .map(WorkDirectorySummary::path)
                .orElse(null);
    }

    private List<ConversationSummary> conversationsForWorkspace(String workspaceId) {
        return sidebarNavigation.workspaces().stream()
                .filter(item -> item.workspace().id().equals(workspaceId))
                .findFirst()
                .map(SidebarNavigation.WorkspaceItem::conversations)
                .orElseGet(List::of);
    }

    private List<ConversationSummary> conversationsForDirectory(String directoryId) {
        return sidebarNavigation.workspaces().stream()
                .flatMap(item -> item.directories().stream())
                .filter(item -> item.directory().id().equals(directoryId))
                .findFirst()
                .map(SidebarNavigation.DirectoryItem::conversations)
                .orElseGet(List::of);
    }

    private void selectConversation(String conversationId) {
        selectConversation(conversationId, true);
    }

    /**
     * 打开会话与切换项目树状态是两个独立动作。项目树中的会话需要同步其所属项目，
     * 但“最近”入口只是恢复会话；保留用户当前的项目选择/展开状态，避免一次点击
     * 同时触发两个导航区域的视觉变化。
     */
    private void selectConversationFromRecent(String conversationId) {
        selectConversation(conversationId, false);
    }

    private void selectConversation(String conversationId, boolean syncProjectTree) {
        if (conversationId == null || conversationId.isBlank()) {
            return;
        }
        chatStore.findConversation(conversationId).ifPresent(summary -> {
            if (syncProjectTree) {
                activeWorkDirectoryId = summary.workDirectoryId();
                workspaces.stream()
                        .filter(workspace -> workspace.id().equals(summary.workspaceId()))
                        .findFirst()
                        .ifPresent(workspace -> activeWorkspace = workspace);
                expandedProjectIds.add(summary.workDirectoryId());
                workspacePanelExpanded = true;
                persistSidebarState();
            }
        });
        activeConversationId = conversationId;
        conversation.clear();
        chatView.clearMessages();
        List<ChatMessageEntry> entries = new ArrayList<>();
        for (StoredChatMessage message : chatStore.listMessages(conversationId)) {
            addStoredMessageToConversation(message);
            entries.add(toChatMessageEntry(message));
        }
        chatView.addMessageEntries(entries);
        StreamSession runningSession = runningSessions.get(conversationId);
        if (runningSession != null) {
            ChatMessageBubble assistantBody = chatView.addStreamingAssistantMessage(i18n.text("chat.assistant"));
            runningSession.attachAssistantBody(assistantBody);
            chatView.updateMessageNow(assistantBody, finalizedAssistantAnswer(
                    runningSession, runningSession.assistantText()));
            attachPendingCard(runningSession);
        }
        updateComposerForVisibleConversation();
        showChat();
        // 最近入口已经在 RecentChatsView 内同步了自己的选中态；再次重建整个项目树和
        // 最近列表会让首次展开后的节点集中重布局，造成不必要的点击卡顿。
        if (syncProjectTree) {
            renderWorkspaceTree();
        }
    }

    private void addStoredMessageToConversation(StoredChatMessage message) {
        if ("user".equals(message.role())) {
            conversation.add(new UserMessage(message.modelText()));
        } else if ("assistant".equals(message.role())) {
            conversation.add(new AssistantMessage(message.modelText()));
        }
    }

    private ChatMessageEntry toChatMessageEntry(StoredChatMessage message) {
        if ("user".equals(message.role())) {
            return new ChatMessageEntry("user", i18n.text("chat.you"), message.visibleText(), false);
        }
        if ("assistant".equals(message.role())) {
            return new ChatMessageEntry("assistant", i18n.text("chat.assistant"), message.visibleText(), false);
        }
        return new ChatMessageEntry(message.role(), message.role(), message.visibleText(), false);
    }

    private void createWorkspace() {
        workspaceTextInputDialog(i18n.text("workspace.newWorkspace"), i18n.text("workspace.defaultName"))
                .showAndWait()
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .ifPresent(name -> {
                    activeWorkspace = chatStore.createWorkspace(name);
                    activeWorkDirectoryId = null;
                    activeConversationId = null;
                    expandedProjectIds.clear();
                    conversationLimitsByProject.clear();
                    persistSidebarState();
                    refreshConversations();
                    if (activeWorkDirectoryId != null && !activeWorkDirectoryId.isBlank()) {
                        expandedProjectIds.add(activeWorkDirectoryId);
                    }
                    newConversation();
                });
    }

    private void selectWorkspace(String workspaceId) {
        if (workspaceId == null || workspaceId.isBlank()) {
            return;
        }
        activeWorkspace = workspaces.stream()
                .filter(workspace -> workspace.id().equals(workspaceId))
                .findFirst()
                .or(() -> chatStore.findWorkspace(workspaceId))
                .orElse(activeWorkspace);
        List<WorkDirectorySummary> directories = directoriesForWorkspace(workspaceId);
        activeWorkDirectoryId = directories.isEmpty() ? null : directories.getFirst().id();
        workspacePanelExpanded = true;
        String projectId = activeWorkDirectoryId == null || activeWorkDirectoryId.isBlank()
                ? workspaceId
                : activeWorkDirectoryId;
        if (!expandedProjectIds.remove(projectId)) {
            expandedProjectIds.add(projectId);
        }
        persistSidebarState();
        // 切换工作区只改变当前选择和展开状态，数据没有变化，不重新查询存储层。
        renderWorkspaceTree();
    }

    private void selectWorkDirectory(WorkDirectorySummary directory) {
        if (directory == null) {
            return;
        }
        activeWorkspace = workspaces.stream()
                .filter(workspace -> workspace.id().equals(directory.workspaceId()))
                .findFirst()
                .or(() -> chatStore.findWorkspace(directory.workspaceId()))
                .orElse(activeWorkspace);
        activeWorkDirectoryId = directory.id();
        workspacePanelExpanded = true;
        if (!expandedProjectIds.remove(directory.id())) {
            expandedProjectIds.add(directory.id());
        }
        conversationLimitsByProject.putIfAbsent(directory.id(), WorkspaceTreeView.COLLAPSED_CONVERSATION_LIMIT);
        persistSidebarState();
        // 切换目录只改变当前选择和展开状态，数据没有变化，不重新查询存储层。
        renderWorkspaceTree();
    }

    private void addWorkDirectory(String workspaceId) {
        if (workspaceId != null && !workspaceId.isBlank()) {
            activeWorkspace = workspaces.stream()
                    .filter(workspace -> workspace.id().equals(workspaceId))
                    .findFirst()
                    .orElse(activeWorkspace);
        }
        if (activeWorkspace == null) {
            refreshConversations();
        }
        // 使用 JavaFX 原生目录选择器。在 macOS 上它会委托给 NSOpenPanel，后者继承应用的
        // 包本地化设置，因此会以与系统其余部分相同的语言渲染（当打包的 .app 声明了 zh-Hans
        // 本地化时即为中文）。打包成带本地化的 .app 才能让此选择器与用户系统语言一致。
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(i18n.text("workspace.chooseDirectory"));
        String home = System.getProperty("user.home");
        if (home != null) {
            chooser.setInitialDirectory(new java.io.File(home));
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        java.io.File selected = chooser.showDialog(owner);
        if (selected == null) {
            return;
        }
        Path dir = selected.toPath();
        WorkDirectorySummary directory = chatStore.addWorkDirectory(
                activeWorkspace.id(),
                dir,
                dir.getFileName() == null ? dir.toString() : dir.getFileName().toString());
        activeWorkDirectoryId = directory.id();
        activeConversationId = null;
        expandedProjectIds.add(directory.id());
        conversationLimitsByProject.put(directory.id(), WorkspaceTreeView.COLLAPSED_CONVERSATION_LIMIT);
        persistSidebarState();
        refreshConversations();
        newConversation();
        showToast(i18n.text("workspace.directoryAdded"));
    }

    private void toggleWorkDirectoryPinned(WorkDirectorySummary directory) {
        chatStore.updateWorkDirectoryPinned(directory.id(), !directory.pinned());
        refreshConversations();
    }

    private void toggleWorkspacePanel() {
        workspacePanelExpanded = !workspacePanelExpanded;
        persistSidebarState();
        renderWorkspaceTree();
    }

    private void loadMoreWorkspaceConversations(String workspaceId) {
        int currentLimit = conversationLimitsByProject.getOrDefault(
                workspaceId,
                WorkspaceTreeView.COLLAPSED_CONVERSATION_LIMIT);
        conversationLimitsByProject.put(
                workspaceId,
                currentLimit + WorkspaceTreeView.CONVERSATION_PAGE_SIZE);
        expandedProjectIds.add(workspaceId);
        persistSidebarState();
        renderWorkspaceTree();
    }

    private void collapseWorkspaceConversations(String workspaceId) {
        conversationLimitsByProject.put(workspaceId, WorkspaceTreeView.COLLAPSED_CONVERSATION_LIMIT);
        expandedProjectIds.add(workspaceId);
        persistSidebarState();
        renderWorkspaceTree();
    }

    private void showWorkDirectoryInFinder(WorkDirectorySummary directory) {
        if (directory.path() == null || directory.path().isBlank()) {
            return;
        }
        try {
            if (!Desktop.isDesktopSupported()) {
                setStatus(i18n.text("workspace.finderUnsupported"));
                return;
            }
            Desktop.getDesktop().open(Path.of(directory.path()).toFile());
        } catch (IOException | RuntimeException exception) {
            LOGGER.log(Level.WARNING, "Unable to show work directory in Finder", exception);
            setStatus(i18n.text("workspace.finderFailed"));
        }
    }

    private void renameWorkDirectory(WorkDirectorySummary directory) {
        workspaceTextInputDialog(i18n.text("workspace.renameDirectory"), renameInitialName(directory))
                .showAndWait()
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .ifPresent(name -> {
                    if (directory.virtualDirectory()) {
                        chatStore.updateWorkspaceName(directory.workspaceId(), name);
                    } else {
                        chatStore.updateWorkDirectoryName(directory.id(), name);
                    }
                    refreshConversations();
                    showToast(i18n.text("workspace.directoryRenamed"));
                });
    }

    private String renameInitialName(WorkDirectorySummary directory) {
        if (!directory.virtualDirectory()) {
            return directory.name();
        }
        // 虚拟目录代表一条工作区行，因此可编辑名称必须与行所显示的内容一致，
        // 而不是内部默认目录名。
        return workspaces.stream()
                .filter(workspace -> workspace.id().equals(directory.workspaceId()))
                .map(WorkspaceSummary::name)
                .findFirst()
                .or(() -> chatStore.findWorkspace(directory.workspaceId()).map(WorkspaceSummary::name))
                .orElse(directory.name());
    }

    private WorkspaceTextInputDialog workspaceTextInputDialog(String title, String initialValue) {
        Scene ownerScene = root.getScene();
        return new WorkspaceTextInputDialog(
                ownerScene == null ? null : ownerScene.getWindow(),
                ownerScene == null ? List.of() : ownerScene.getStylesheets(),
                activeThemeStyleClass(),
                cssFontFamilyValue(resolveUiFont(settings.uiFont())),
                i18n,
                title,
                i18n.text("workspace.namePrompt"),
                initialValue);
    }

    private void archiveWorkDirectory(WorkDirectorySummary directory) {
        cancelSessionsForDirectory(directory.id());
        chatStore.archiveWorkDirectory(directory.id());
        expandedProjectIds.remove(directory.id());
        conversationLimitsByProject.remove(directory.id());
        persistSidebarState();
        if (directory.id().equals(activeWorkDirectoryId)) {
            activeWorkDirectoryId = null;
            activeConversationId = null;
            conversation.clear();
            chatView.clearMessages();
        }
        refreshConversations();
        firstVisibleConversation().ifPresentOrElse(
                summary -> selectConversation(summary.id()),
                this::newConversation);
        showToast(i18n.text("workspace.directoryArchived"));
    }

    private void archiveConversation(String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            return;
        }
        cancelRunningSession(conversationId);
        chatStore.archiveConversation(conversationId);
        boolean archivedActiveConversation = conversationId.equals(activeConversationId);
        if (archivedActiveConversation) {
            activeConversationId = null;
            conversation.clear();
            chatView.clearMessages();
        }
        refreshConversations();
        if (archivedActiveConversation) {
            firstConversationInActiveWorkspace().ifPresentOrElse(
                    summary -> selectConversation(summary.id()),
                    this::newConversation);
        }
        showToast(i18n.text("workspace.conversationDeleted"));
    }

    private void toggleConversationPinned(ConversationSummary conversationSummary) {
        if (conversationSummary == null) {
            return;
        }
        boolean pinned = !conversationSummary.pinned();
        chatStore.updateConversationPinned(conversationSummary.id(), pinned);
        refreshConversations();
        showToast(i18n.text(pinned ? "recent.pinned" : "recent.unpinned"));
    }

    private void archiveWorkspace(WorkspaceSummary workspace) {
        if (workspace == null || ChatStore.DEFAULT_WORKSPACE_ID.equals(workspace.id())) {
            return;
        }
        cancelSessionsForWorkspace(workspace.id());
        chatStore.archiveWorkspace(workspace.id());
        directoriesForWorkspace(workspace.id()).forEach(directory -> {
            expandedProjectIds.remove(directory.id());
            conversationLimitsByProject.remove(directory.id());
        });
        persistSidebarState();
        boolean archivedActiveWorkspace = activeWorkspace != null && workspace.id().equals(activeWorkspace.id());
        if (archivedActiveWorkspace) {
            activeWorkspace = null;
            activeWorkDirectoryId = null;
            activeConversationId = null;
            conversation.clear();
            chatView.clearMessages();
        }
        refreshConversations();
        if (archivedActiveWorkspace) {
            firstVisibleConversation().ifPresentOrElse(
                    summary -> selectConversation(summary.id()),
                    this::newConversation);
        }
        showToast(i18n.text("workspace.workspaceDeleted"));
    }

    private Optional<ConversationSummary> firstConversationInActiveWorkspace() {
        if (activeWorkspace == null) {
            return Optional.empty();
        }
        List<ConversationSummary> conversations = conversationsForWorkspace(activeWorkspace.id());
        return conversations.isEmpty() ? Optional.empty() : Optional.of(conversations.getFirst());
    }

    private void showChat() {
        hideSettingsSelectMenu();
        boolean wasVisible = chatView.isVisible();
        chatView.setVisible(true);
        chatView.setManaged(true);
        settingsPage.setVisible(false);
        settingsPage.setManaged(false);
        // 新页面（聊天或设置）每次可见性切换时淡入一次；停留在同一页面不会重播淡入，
        // 因此重新渲染不会被再次动画化。
        if (!wasVisible) {
            fadeInNode(chatView);
        }
        syncSidebarSelection();
    }

    private void showSettings() {
        boolean wasVisible = settingsPage.isVisible();
        settingsPage.setVisible(true);
        settingsPage.setManaged(true);
        chatView.setVisible(false);
        chatView.setManaged(false);
        if (!wasVisible) {
            fadeInNode(settingsPage);
        }
        syncSidebarSelection();
        renderWorkspaceTree();
    }

    private void fadeInNode(Node node) {
        // 取消该节点上任何进行中的淡入，以免两次过渡相互冲突；否则落败的 Transition
        // 会让不透明度卡在补间动画中间。
        node.setOpacity(0.0);
        FadeTransition fade = new FadeTransition(PAGE_FADE_DURATION, node);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        fade.play();
    }

    private void fadeOutToastAndHide() {
        FadeTransition fade = new FadeTransition(TOAST_FADE_OUT_DURATION, toastLabel);
        fade.setFromValue(toastLabel.getOpacity());
        fade.setToValue(0.0);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        fade.setOnFinished(end -> {
            toastLabel.setVisible(false);
            toastLabel.setManaged(false);
            // 为下一次 showToast() 重置，使淡入从 0 开始，而不是从某次淡出残留的任意值开始。
            toastLabel.setOpacity(1.0);
        });
        fade.play();
    }

    private void hideSettingsSelectMenu() {
        languageCombo.hideMenu();
        themeCombo.hideMenu();
        fontCombo.hideMenu();
    }

    private void syncSidebarSelection() {
        chatNav.getStyleClass().removeAll("selected");
        settingsNav.getStyleClass().removeAll("selected");
        // 聊天页里已有会话条目时只高亮当前会话；新建空聊天才高亮顶层“聊天”入口。
        if (settingsPage.isVisible()) {
            settingsNav.getStyleClass().add(StyleClasses.SELECTED);
        } else if (activeConversationId == null || activeConversationId.isBlank()) {
            chatNav.getStyleClass().add(StyleClasses.SELECTED);
        }
    }

    private void saveSettings() {
        AppSettings updatedSettings = new AppSettings(
                trimOrDefault(baseUrlField.getText(), "https://api.openai.com/v1"),
                apiKeyField.getText() == null ? "" : apiKeyField.getText().trim(),
                modelNameField.getText() == null ? "" : modelNameField.getText().trim(),
                languageCombo.getValue() == null ? AppLanguage.ZH_CN : languageCombo.getValue(),
                themeCombo.getValue() == null ? UiTheme.SYSTEM : themeCombo.getValue(),
                selectedJvmMemoryProfile(),
                fontCombo.getValue() == null ? AppSettings.DEFAULT_UI_FONT : fontCombo.getValue(),
                parseTokenLimit(maxContextTokensField, AppSettings.DEFAULT_MAX_CONTEXT_TOKENS),
                parseTokenLimit(maxOutputTokensField, AppSettings.DEFAULT_MAX_OUTPUT_TOKENS),
                fontSizeCombo.getValue() == null ? AppSettings.DEFAULT_UI_FONT_SIZE : fontSizeCombo.getValue());
        persistSettings(updatedSettings, "settings.saved");
    }

    private void persistSettings(AppSettings updatedSettings, String statusKey) {
        settings = viewModel.saveSettings(withAvailableUiFont(updatedSettings));
        // 设置保存后要同步刷新文案和主题，否则控件值已变但当前窗口仍停留在旧外观或旧文案。
        refreshTexts();
        applyTheme();
        setStatus(i18n.text(statusKey));
    }

    private AppSettings withAvailableUiFont(AppSettings updatedSettings) {
        return updatedSettings.withUiFont(resolveUiFont(updatedSettings.uiFont()));
    }

    private String trimOrDefault(String value, String defaultValue) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.isEmpty() ? defaultValue : trimmed;
    }

    private int parseTokenLimit(TextField field, int defaultValue) {
        String text = field.getText() == null ? "" : field.getText().trim();
        if (text.isEmpty()) {
            return defaultValue;
        }
        try {
            int value = Integer.parseInt(text);
            return value > 0 ? value : defaultValue;
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    private JvmMemoryProfile selectedJvmMemoryProfile() {
        return JvmMemoryProfile.fromSliderIndex((int) Math.round(jvmMemorySlider.getValue()));
    }

    private void updateJvmMemoryValueLabel() {
        JvmMemoryProfile profile = selectedJvmMemoryProfile();
        // 鼠标拖动可能落在小数位置，写回离散 profile 索引可以让视觉圆点和保存值始终一致。
        jvmMemorySlider.setValue(profile.sliderIndex());
        layoutJvmMemorySlider();
    }

    private void refreshJvmMemoryTickLabels() {
        JvmMemoryProfile[] profiles = JvmMemoryProfile.values();
        for (int index = 0; index < profiles.length && index < jvmMemoryTickLabels.size(); index++) {
            jvmMemoryTickLabels.get(index).setText(jvmMemoryProfileLabel(profiles[index]));
        }
        // 文案切换语言后 prefWidth 需要等 CSS/layout 生效再取，否则刻度标签会用旧宽度定位。
        Platform.runLater(this::layoutJvmMemorySlider);
    }

    private void layoutJvmMemorySlider() {
        if (jvmMemorySliderPane == null || jvmMemorySliderPane.getWidth() <= 0) {
            return;
        }
        double availableWidth = jvmMemorySliderPane.getWidth();
        double trackStart = JVM_MEMORY_THUMB_SIZE / 2.0;
        double trackWidth = Math.max(0, availableWidth - JVM_MEMORY_THUMB_SIZE);
        double trackHeight = jvmMemoryTrack.prefHeight(-1);
        jvmMemoryTrack.resizeRelocate(trackStart, JVM_MEMORY_TRACK_CENTER_Y - (trackHeight / 2.0), trackWidth, trackHeight);

        // 自绘控件不走普通布局流程，定位前先应用 CSS 才能拿到准确的 prefWidth/prefHeight。
        for (Label label : jvmMemoryTickLabels) {
            label.applyCss();
        }
        for (Region tickMark : jvmMemoryTickMarks) {
            tickMark.applyCss();
        }
        for (int index = 0; index < jvmMemoryTickLabels.size(); index++) {
            Label label = jvmMemoryTickLabels.get(index);
            JvmMemoryProfile profile = JvmMemoryProfile.values()[index];
            double labelWidth = label.prefWidth(-1);
            double labelHeight = label.prefHeight(-1);
            double tickX = trackStart + (trackWidth * sliderPosition(profile.sliderIndex()));
            if (index < jvmMemoryTickMarks.size()) {
                Region tickMark = jvmMemoryTickMarks.get(index);
                double tickWidth = tickMark.prefWidth(-1);
                double tickHeight = tickMark.prefHeight(-1);
                tickMark.resizeRelocate(tickX - (tickWidth / 2.0), JVM_MEMORY_TICK_Y, tickWidth, tickHeight);
            }
            // 首尾标签如果完全居中会被裁掉，夹在控件范围内可以兼容中英文不同长度。
            double labelX = tickX - (labelWidth / 2.0);
            labelX = Math.max(0, Math.min(availableWidth - labelWidth, labelX));
            label.resizeRelocate(labelX, JVM_MEMORY_LABEL_Y, labelWidth, labelHeight);
        }

        double selectedX = trackStart + (trackWidth * sliderPosition(selectedJvmMemoryProfile().sliderIndex()));
        jvmMemoryThumb.resizeRelocate(
                selectedX - (JVM_MEMORY_THUMB_SIZE / 2.0),
                JVM_MEMORY_TRACK_CENTER_Y - (JVM_MEMORY_THUMB_SIZE / 2.0),
                JVM_MEMORY_THUMB_SIZE,
                JVM_MEMORY_THUMB_SIZE);
    }

    private void updateJvmMemoryFromPointer(double x) {
        if (jvmMemorySliderPane == null || jvmMemorySliderPane.getWidth() <= 0) {
            return;
        }
        double trackStart = JVM_MEMORY_THUMB_SIZE / 2.0;
        double trackWidth = Math.max(1.0, jvmMemorySliderPane.getWidth() - JVM_MEMORY_THUMB_SIZE);
        double ratio = Math.max(0.0, Math.min(1.0, (x - trackStart) / trackWidth));
        jvmMemorySlider.setValue(Math.round(ratio * jvmMemorySlider.getMax()));
    }

    private double sliderPosition(int sliderIndex) {
        return sliderIndex / jvmMemorySlider.getMax();
    }

    private String jvmMemoryProfileLabel(JvmMemoryProfile profile) {
        return i18n.text("settings.jvmMemory." + profile.name());
    }

    private void sendMessage() {
        if (runningSessions.containsKey(activeConversationId)) {
            // 模型响应期间不允许再发一条，避免 conversation 顺序和 UI 气泡对应关系被打乱。
            setStatus(i18n.text("chat.busy"));
            return;
        }
        String text = chatView.trimmedInputText();
        if (text.isEmpty()) {
            return;
        }
        if (settings.apiKey().isBlank() || settings.modelName().isBlank()) {
            LOGGER.info("Chat send blocked because API key or model is missing");
            setStatus(i18n.text("chat.missingConfig"));
            showSettings();
            return;
        }
        sendChatMessage(text);
    }

    private void sendChatMessage(String text) {
        sendChatMessage(text, text, "agentscope-tool-selection", "");
    }

    private void sendChatMessage(String modelText, String visibleUserText) {
        sendChatMessage(modelText, visibleUserText, "agentscope-tool-selection", "");
    }

    private void sendChatMessage(
            String modelText,
            String visibleUserText,
            String settingsIntentReason,
            String projectScanRoot) {
        String conversationId = ensureActiveConversation();
        // 工具可用性由会话上下文决定，而不是由正则猜测用户意图。
        // 只要当前会话绑定了工作目录，就把项目工具交给模型，由模型自行判断是否需要扫描。
        // 右键触发仍显式传入 projectScanRoot 且优先级最高，因为它可能暂时还没来得及更新 activeWorkDirectoryId。
        if (projectScanRoot == null || projectScanRoot.isBlank()) {
            String activePath = findActiveWorkDirectoryPath();
            if (activePath != null && !activePath.isBlank()) {
                projectScanRoot = activePath;
                LOGGER.info(() -> "Project tools attached from active conversation directory: " + activePath);
            }
        }
        final String effectiveProjectScanRoot = projectScanRoot;
        boolean shouldGenerateTitle = shouldGenerateTitleAfterFirstTurn(conversationId);
        // modelText 给模型看，visibleUserText 给用户看；设置助手按钮会用这个差异隐藏机器可读值。
        UserMessage userMessage = new UserMessage(modelText);
        conversation.add(userMessage);
        chatStore.addMessage(conversationId, "user", modelText, visibleUserText);
        refreshConversations();
        LOGGER.info(() -> "User message queued, characters=" + modelText.length()
                + ", settingsIntentReason=" + settingsIntentReason
                + ", projectScanRoot=" + safeLength(effectiveProjectScanRoot));
        chatView.addMessage("user", i18n.text("chat.you"), visibleUserText);
        chatView.clearInput();
        chatView.setSendDisabled(true);
        setStatus(i18n.text("chat.streaming"));

        ChatMessageBubble assistantBody = chatView.addStreamingAssistantMessage(i18n.text("chat.assistant"));
        AgentExecutionContext executionContext = null;
        if (effectiveProjectScanRoot != null && !effectiveProjectScanRoot.isBlank()
                && activeWorkDirectoryId != null && !activeWorkDirectoryId.isBlank()) {
            executionContext = new AgentExecutionContext(
                    Path.of(effectiveProjectScanRoot), activeWorkDirectoryId, conversationId);
        }
        boolean activateSettingsTools = "forced".equals(settingsIntentReason);
        StreamSession session = new StreamSession(
                assistantBody,
                conversationId,
                modelText,
                shouldGenerateTitle,
                List.copyOf(conversation),
                executionContext,
                this::handleStreamIdleTimeout,
                this::flushAssistantUpdate);
        runningSessions.put(conversationId, session);
        if (activateSettingsTools || executionContext != null) {
            dispatchChatStream(
                    session,
                    session.requestMessages(),
                    InteractionIntent.SETTINGS_ACTION,
                    settingsIntentReason,
                    true);
        } else {
            classifyAndDispatchChatStream(session);
        }
    }

    private void classifyAndDispatchChatStream(StreamSession session) {
        LOGGER.info(() -> "Classifying structured settings UI intent: conversationId="
                + session.conversationId());
        Disposable classifier = agentRuntime.classifyInteractionIntent(
                settings,
                session.requestMessages(),
                decision -> Platform.runLater(() -> {
                    if (!isRunningSession(session)) {
                        return;
                    }
                    dispatchChatStream(
                            session,
                            session.requestMessages(),
                            decision,
                            "structured-intent-" + decision.name().toLowerCase(),
                            true);
                }),
                error -> Platform.runLater(() -> {
                    if (!isRunningSession(session)) {
                        return;
                    }
                    // 路由失败时仍允许主 Agent 正常工作；仅放弃“必须生成设置卡片”的额外保证。
                    LOGGER.log(Level.WARNING, "Structured settings intent classification failed", error);
                    dispatchChatStream(
                            session,
                            session.requestMessages(),
                            InteractionIntent.NONE,
                            "structured-intent-fallback",
                            true);
                }));
        session.bindStream(classifier);
    }

    private void dispatchChatStream(
            StreamSession session,
            List<Msg> requestMessages,
            InteractionIntent interactionIntent,
            String dispatchReason,
            boolean persistCompactedConversation) {
        UiInteractionValidationContext validationContext = new UiInteractionValidationContext();
        dispatchChatStream(
                session,
                requestMessages,
                interactionIntent,
                dispatchReason,
                persistCompactedConversation,
                validationContext);
    }

    private void dispatchChatStream(
            StreamSession session,
            List<Msg> requestMessages,
            InteractionIntent interactionIntent,
            String dispatchReason,
            boolean persistCompactedConversation,
            UiInteractionValidationContext validationContext) {
        SettingsTools settingsTools = settingsTools(session, validationContext);
        RecentConversationDeletionTools deletionTools = new RecentConversationDeletionTools(
                chatStore,
                proposal -> Platform.runLater(() -> attachRecentDeletionCard(session, proposal)),
                validationContext);
        Map<ToolGroup, List<Object>> requestToolGroups = ToolGroupCatalog.forChat(
                settingsTools,
                deletionTools,
                interactionIntent.activatesSettingsTools(),
                interactionIntent.activatesRecentConversationTools());
        LOGGER.info(() -> "Dispatching chat stream: settingsIntentReason=" + dispatchReason
                + ", requestToolGroups=" + requestToolGroups.size()
                + ", conversationMessages=" + requestMessages.size()
                + ", shouldGenerateTitle=" + session.shouldGenerateTitle());
        Disposable stream = agentRuntime.stream(
                settings,
                requestMessages,
                // AgentScope 回调不保证在 JavaFX 线程，所有 UI 更新都必须切回 Platform.runLater。
                delta -> Platform.runLater(() -> appendAssistantDelta(session, delta)),
                error -> Platform.runLater(() -> handleStreamError(error, session)),
                () -> Platform.runLater(() -> finishStream(session)),
                requestToolGroups,
                compacted -> Platform.runLater(() -> {
                    // 压缩只替换模型上下文；ChatStore 与界面仍保留完整原始聊天记录。
                    // 自动纠错策略由 AgentScope 的 per-call system prompt 承载，不进入这里的会话消息。
                    if (persistCompactedConversation
                            && Objects.equals(activeConversationId, session.conversationId())) {
                        conversation.clear();
                        conversation.addAll(compacted);
                    }
                }),
                session.executionContext(),
                activity -> Platform.runLater(() -> updateAgentActivity(session, activity)),
                new AgentRuntime.CallOptions(validationContext));
        session.bindStream(stream);
        restartStreamWatchdog(session);
    }

    private void stopActiveResponse() {
        StreamSession session = runningSessions.get(activeConversationId);
        if (!isRunningSession(session)) {
            return;
        }
        stopStreamWatchdog(session);
        session.stopAssistantRenderDelay();
        Disposable stream = session.stream();
        if (stream != null && !stream.isDisposed()) {
            // ReActAgent 有自己的中断检查点；仅 dispose Reactor 订阅可能让正在执行的
            // reasoning 或工具继续运行，因此先通知 AgentScope 中断当前 call。
            if (stream instanceof AgentRuntime.InterruptibleStream interruptibleStream) {
                interruptibleStream.interrupt();
            }
            // 随后取消事件订阅，避免中断完成前仍有新的 delta 排入 JavaFX 事件队列。
            stream.dispose();
        }

        String answer = finalizedAssistantAnswer(session, session.assistantText());
        if (answer.isEmpty()) {
            answer = i18n.text("chat.stoppedBody");
        }
        updateVisibleAssistantNow(session, answer);
        if (isVisibleConversation(session)) {
            conversation.add(new AssistantMessage(answer));
        }
        chatStore.addMessage(session.conversationId(), "assistant", answer, answer);
        runningSessions.remove(session.conversationId(), session);
        updateComposerForVisibleConversation();
        if (isVisibleConversation(session)) {
            setStatus(i18n.text("chat.stopped"));
        }
        refreshConversations();
        startTitleGenerationIfNeeded(session, answer);
    }

    private String ensureActiveConversation() {
        if (activeConversationId != null && !activeConversationId.isBlank()) {
            return activeConversationId;
        }
        if (activeWorkspace == null || activeWorkDirectoryId == null || activeWorkDirectoryId.isBlank()) {
            refreshWorkspaceData();
        }
        ConversationSummary created = chatStore.createConversation(
                i18n.text("chat.defaultTitle"),
                activeWorkspace == null ? ChatStore.DEFAULT_WORKSPACE_ID : activeWorkspace.id(),
                activeWorkDirectoryId);
        activeConversationId = created.id();
        activeWorkDirectoryId = created.workDirectoryId();
        refreshConversations();
        return activeConversationId;
    }

    private boolean shouldGenerateTitleAfterFirstTurn(String conversationId) {
        return chatStore.findConversation(conversationId)
                .filter(conversationSummary -> !conversationSummary.titleGenerated())
                .isPresent()
                && chatStore.listMessages(conversationId).isEmpty();
    }

    private SettingsTools settingsTools(
            StreamSession session,
            UiInteractionValidationContext validationContext) {
        LOGGER.info("Creating settings tools for current chat turn");
        return new SettingsTools(
                settings,
                // 工具只生成审阅卡片；真正保存设置必须等用户在卡片上点“应用”。
                proposal -> Platform.runLater(() -> attachSettingsProposal(session, proposal)),
                question -> Platform.runLater(() -> attachSettingsQuestion(session, question)),
                validationContext);
    }

    /**
     * 侧边栏"用 AI 总结项目"菜单项触发：切换到该工作目录上下文、开新会话，
     * 并把项目扫描工具作为本轮请求工具派发出去，AI 会自行决定读取哪些文件。
     */
    private void summarizeProject(WorkDirectorySummary directory) {
        if (directory == null || directory.path() == null || directory.path().isBlank()) {
            showToast(i18n.text("workspace.finderFailed"));
            return;
        }
        // 切到该工作目录上下文，保证总结落在对应的对话里。
        activeWorkspace = workspaces.stream()
                .filter(workspace -> workspace.id().equals(directory.workspaceId()))
                .findFirst()
                .orElse(activeWorkspace);
        activeWorkDirectoryId = directory.id();
        conversationLimitsByProject.putIfAbsent(directory.id(), WorkspaceTreeView.COLLAPSED_CONVERSATION_LIMIT);
        expandedProjectIds.add(directory.id());
        // 开新会话并切到聊天视图，让总结结果有干净的输出位置。
        newConversation();
        showChat();
        // 路径已经是工具调用上下文的一部分（System instructions + 工具参数），
        // user message 这里只保留自然语言的意图触发器；只在 visibleUserText 显示项目名便于多目录区分。
        String projectName = Path.of(directory.path()).getFileName().toString();
        String modelText = i18n.text("workspace.summarizeModelPrompt");
        String visibleUserText = i18n.text("workspace.summarizePrompt", projectName);
        showToast(i18n.text("workspace.summarizeStarted"));
        // 非设置意图，但带真实项目根目录：本轮请求会走 Harness 并启用受限编码工具。
        // 即使本轮由项目扫描入口触发，设置工具仍保持可见，由智能体自行决定是否需要。
        sendChatMessage(modelText, visibleUserText, "agentscope-tool-selection", directory.path());
    }

    private void attachSettingsQuestion(StreamSession session, SettingsQuestion question) {
        if (!canAttachInteraction(session)) {
            LOGGER.info("设置问题卡片已忽略：流式会话已无法附加");
            return;
        }
        UiAction<SettingsQuestion> action = UiAction.create(
                session.toolCallIdFor(SettingsTools.ASK_QUESTION_TOOL),
                "SHOW_SETTINGS_QUESTION",
                question);
        // SettingsTools 已完成选项数量、值和自定义输入约束校验；进入 UI 层后只接收强类型对象。
        action.markValidated();
        logUiAction(session, action, "validated");
        session.rememberSettingsQuestion(action);
        if (isVisibleConversation(session)) {
            attachPendingCard(session);
        }
    }

    private void attachSettingsProposal(StreamSession session, SettingsChangeProposal proposal) {
        if (!canAttachInteraction(session)) {
            LOGGER.info("设置提案卡片已忽略：流式会话已无法附加");
            return;
        }
        UiAction<SettingsChangeProposal> action = UiAction.create(
                session.toolCallIdFor(SettingsTools.PROPOSE_CHANGE_TOOL),
                "SHOW_SETTINGS_PROPOSAL",
                proposal);
        // proposal 的设置键、格式和允许值已由 SettingsTools 校验，禁止再从助手文本反推修改内容。
        action.markValidated();
        logUiAction(session, action, "validated");
        session.rememberSettingsProposal(action);
        if (isVisibleConversation(session)) {
            attachPendingCard(session);
        }
    }

    private void attachRecentDeletionCard(StreamSession session, RecentConversationDeletionProposal proposal) {
        if (!canAttachInteraction(session)) {
            LOGGER.info("最近对话删除卡片已忽略：流式会话已无法附加");
            return;
        }
        session.rememberRecentDeletionProposal(proposal);
        if (isVisibleConversation(session)) {
            attachPendingCard(session);
        }
    }

    private void confirmRecentDeletion(StreamSession session, RecentConversationDeletionProposal proposal) {
        int deleted = chatStore.deleteRecentConversations(
                proposal.conversations().stream().map(ConversationSummary::id).toList());
        refreshConversations();
        if (proposal.conversations().stream().anyMatch(c -> c.id().equals(activeConversationId))) {
            newConversation();
        }
        setStatus(i18n.text("recentDeletion.deleted", deleted));
        showToast(i18n.text("recentDeletion.deleted", deleted));
    }

    private boolean canAttachInteraction(StreamSession session) {
        if (!isRunningSession(session)) {
            return false;
        }
        if (!session.hasPendingInteraction()) {
            return true;
        }
        LOGGER.info("Ignored duplicate interaction card for active chat turn");
        return false;
    }

    private void handleSettingsOption(SettingsOption option) {
        // 模型需要稳定的选项值继续推理，用户只需要看到自己选择了哪个本地化按钮。
        String answer = "已选择选项：" + option.label() + "\n传递值：" + option.value();
        LOGGER.info(() -> "已选择设置问题选项：id=" + option.id());
        sendChatMessage(answer, i18n.text("settingsAssistant.optionMessage", option.label()), "forced", "");
    }

    private void handleSettingsCustomInput(String customValue) {
        LOGGER.info(() -> "已提交设置问题自定义输入：字符数=" + safeLength(customValue));
        sendChatMessage(customValue, i18n.text("settingsAssistant.customMessage", customValue), "forced", "");
    }

    private void applySettingsProposal(SettingsChangeProposal proposal) {
        // proposal 已在工具层完成白名单和格式校验，这里只处理用户确认后的持久化和界面刷新。
        persistSettings(proposal.applyTo(settings), "settingsAssistant.applied");
        loadSettingsIntoControls();
        showToast(i18n.text("settingsAssistant.applied"));
    }

    private String settingLabel(String settingKey) {
        return switch (settingKey) {
            case "baseUrl" -> i18n.text("settings.baseUrl");
            case "apiKey" -> i18n.text("settings.apiKey");
            case "modelName" -> i18n.text("settings.model");
            case "language" -> i18n.text("settings.language");
            case "theme" -> i18n.text("settings.theme");
            case "uiFont" -> i18n.text("settings.font");
            case "uiFontSize" -> i18n.text("settings.fontSize");
            case "jvmMemoryProfile" -> i18n.text("settings.jvmMemory");
            case "maxContextTokens" -> i18n.text("settings.maxContextTokens");
            case "maxOutputTokens" -> i18n.text("settings.maxOutputTokens");
            default -> settingKey;
        };
    }

    private int safeLength(String text) {
        return text == null ? 0 : text.length();
    }

    private void appendAssistantDelta(StreamSession session, String delta) {
        if (!isRunningSession(session)) {
            return;
        }
        session.appendAssistantText(delta);
        if (isVisibleConversation(session)) {
            queueAssistantUpdate(session);
        }
        restartStreamWatchdog(session);
    }

    private void queueAssistantUpdate(StreamSession session) {
        session.queueAssistantRender();
    }

    private void flushAssistantUpdate(StreamSession session) {
        if (!isRunningSession(session) || !isVisibleConversation(session)) {
            return;
        }
        chatView.updateMessage(session.assistantBody(), finalizedAssistantAnswer(session, session.assistantText()));
    }

    private void finishStream(StreamSession session) {
        if (!isRunningSession(session)) {
            return;
        }
        stopStreamWatchdog(session);
        session.stopAssistantRenderDelay();
        String rawAnswer = session.assistantText();
        session.completeUiInteractionRetry();
        // 工具回调通常会立即挂载卡片；完成时再做一次幂等绑定，覆盖切换会话或 UI 重建造成的延迟。
        attachPendingCard(session);
        String answer = finalizedAssistantAnswer(session, rawAnswer);
        if (answer.isEmpty()) {
            // 工具调用型回复可能只产生卡片，没有自然语言 delta；按会话状态给出更准确的占位。
            answer = session.hasPendingInteraction()
                    ? i18n.text("settingsAssistant.awaitingChoice")
                    : i18n.text("chat.emptyResponse");
        }
        updateVisibleAssistantNow(session, answer);
        if (isVisibleConversation(session)) {
            conversation.add(new AssistantMessage(answer));
        }
        chatStore.addMessage(session.conversationId(), "assistant", answer, answer);
        int answerLength = answer.length();
        LOGGER.info(() -> "Assistant response completed, characters=" + answerLength);
        runningSessions.remove(session.conversationId(), session);
        updateComposerForVisibleConversation();
        refreshConversations();
        startTitleGenerationIfNeeded(session, answer);
    }

    private void handleStreamError(Throwable error, StreamSession session) {
        if (!isRunningSession(session)) {
            return;
        }
        stopStreamWatchdog(session);
        session.stopAssistantRenderDelay();
        UiInteractionValidationException validationError = findUiInteractionValidationError(error);
        if (validationError != null && session.tryBeginUiInteractionRetry()) {
            LOGGER.warning(() -> "UI 交互校验未通过，自动重试一次：tool=" + validationError.toolName()
                    + ", reason=" + validationError.getMessage());
            session.prepareForUiInteractionRetry();
            updateVisibleAssistantNow(session, i18n.text("interaction.retrying"));
            if (isVisibleConversation(session)) {
                setStatus(i18n.text("interaction.retrying"));
            }
            dispatchChatStream(
                    session,
                    session.requestMessages(),
                    interactionIntentForUiTool(validationError.toolName()),
                    "automatic-ui-interaction-retry",
                    false,
                    new UiInteractionValidationContext(validationError.retrySystemContent()));
            return;
        }
        if (validationError != null) {
            // 第二次仍未通过时不再消耗 token；完整原因只写日志，界面展示稳定的可恢复提示。
            LOGGER.log(Level.WARNING, "UI 交互重试后仍未通过校验", validationError);
            updateVisibleAssistantNow(session, i18n.text("interaction.unavailable"));
            runningSessions.remove(session.conversationId(), session);
            updateComposerForVisibleConversation();
            if (isVisibleConversation(session)) {
                setStatus(i18n.text("chat.errorStatus"));
            }
            return;
        }
        LOGGER.log(Level.WARNING, "Chat stream failed", error);
        String message = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        updateVisibleAssistantNow(session, i18n.text("chat.errorBody", message));
        // 不论错误来自网络、模型还是工具，都要恢复输入状态，让用户可以修正配置后重试。
        runningSessions.remove(session.conversationId(), session);
        updateComposerForVisibleConversation();
        if (isVisibleConversation(session)) {
            setStatus(i18n.text("chat.errorStatus"));
        }
    }

    private UiInteractionValidationException findUiInteractionValidationError(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof UiInteractionValidationException validationException) {
                return validationException;
            }
            current = current.getCause();
        }
        return null;
    }

    private InteractionIntent interactionIntentForUiTool(String toolName) {
        if (SettingsTools.PROPOSE_CHANGE_TOOL.equals(toolName)
                || SettingsTools.ASK_QUESTION_TOOL.equals(toolName)) {
            return InteractionIntent.SETTINGS_ACTION;
        }
        if (RecentConversationDeletionTools.DELETE_TOOL.equals(toolName)) {
            return InteractionIntent.RECENT_CONVERSATION_DELETE;
        }
        return InteractionIntent.NONE;
    }

    private void handleStreamIdleTimeout(StreamSession session) {
        if (!isRunningSession(session)) {
            return;
        }
        LOGGER.warning("Chat stream idle timeout reached; restoring composer state");
        Disposable stream = session.stream();
        if (stream != null && !stream.isDisposed()) {
            stream.dispose();
        }
        session.stopAssistantRenderDelay();

        String answer = finalizedAssistantAnswer(session, session.assistantText());
        boolean recordAssistantMessage = !answer.isEmpty() || session.hasPendingInteraction();
        if (answer.isEmpty()) {
            answer = session.hasPendingInteraction()
                    ? i18n.text("settingsAssistant.awaitingChoice")
                    : i18n.text("chat.timeoutBody");
        }
        if (recordAssistantMessage) {
            if (isVisibleConversation(session)) {
                conversation.add(new AssistantMessage(answer));
            }
            chatStore.addMessage(session.conversationId(), "assistant", answer, answer);
        }
        updateVisibleAssistantNow(session, answer);
        runningSessions.remove(session.conversationId(), session);
        updateComposerForVisibleConversation();
        if (isVisibleConversation(session)) {
            setStatus(i18n.text("chat.timeoutStatus"));
        }
        refreshConversations();
        if (recordAssistantMessage) {
            startTitleGenerationIfNeeded(session, answer);
        }
    }

    private String finalizedAssistantAnswer(StreamSession session, String rawAnswer) {
        String answer = rawAnswer == null ? "" : rawAnswer.trim();
        if (session.attachedRecentDeletionProposal() != null) {
            // 删除确认卡已成功创建后，模型即使继续循环到 maxIters，也不能用内部失败提示覆盖真实状态。
            return i18n.text("recentDeletion.awaitingConfirmation");
        }
        UiAction<SettingsChangeProposal> proposalAction = session.attachedSettingsProposal();
        if (proposalAction != null) {
            // 提案卡片才是状态真相；模型生成的“已调整”之类文本不能覆盖尚待用户确认的事实。
            return i18n.text("settingsAssistant.awaitingApply");
        }
        UiAction<SettingsQuestion> questionAction = session.attachedSettingsQuestion();
        if (questionAction == null) {
            if (session.uiInteractionRetryInProgress()) {
                return i18n.text("interaction.retrying");
            }
            if (session.uiInteractionRetryAttempted()) {
                return i18n.text("interaction.unavailable");
            }
            return answer;
        }
        // 问题卡片已经承载可点选项；这里压掉模型常见的二次枚举，避免同一组选项上下重复出现。
        return SettingsAssistantResponseFilter.compactRepeatedOptions(
                answer,
                questionAction.payload(),
                i18n.text("settingsAssistant.awaitingChoice"));
    }

    private void startTitleGenerationIfNeeded(StreamSession session, String assistantAnswer) {
        if (!session.shouldGenerateTitle()
                || session.firstUserText().isBlank()
                || assistantAnswer == null
                || assistantAnswer.isBlank()) {
            return;
        }
        String conversationId = session.conversationId();
        StringBuilder generatedTitle = new StringBuilder();
        LOGGER.info(() -> "Starting conversation title generation: conversationId=" + conversationId);
        Disposable titleStream = agentRuntime.streamWithModelOnly(
                settings,
                List.of(
                        new SystemMessage(titleSystemPrompt()),
                        new UserMessage(titleUserPrompt(session.firstUserText(), assistantAnswer))),
                generatedTitle::append,
                error -> LOGGER.log(Level.WARNING, "Unable to generate conversation title", error),
                () -> {
                    titleStreamsByConversation.remove(conversationId);
                    finishTitleGeneration(conversationId, generatedTitle.toString());
                });
        titleStreamsByConversation.put(conversationId, titleStream);
    }

    private String titleSystemPrompt() {
        String language = settings.language() == AppLanguage.ZH_CN ? "Chinese" : "English";
        return """
                Create a concise chat title for the user's first exchange.
                Return only the title, with no quotes, markdown, prefix, or explanation.
                Keep it under 12 words or 12 Chinese characters.
                Use this language:
                """
                + language;
    }

    private String titleUserPrompt(String userText, String assistantAnswer) {
        return "User:\n" + trimTitleSource(userText) + "\n\nAssistant:\n" + trimTitleSource(assistantAnswer);
    }

    private String trimTitleSource(String text) {
        String source = text == null ? "" : text.trim();
        int maxCharacters = 1_200;
        if (source.length() <= maxCharacters) {
            return source;
        }
        return source.substring(0, maxCharacters);
    }

    private void finishTitleGeneration(String conversationId, String rawTitle) {
        titleStreamsByConversation.remove(conversationId);
        String title = normalizeGeneratedTitle(rawTitle);
        if (title.isBlank()) {
            LOGGER.info("Conversation title generation returned an empty title");
            return;
        }
        try {
            if (chatStore.findConversation(conversationId)
                    .filter(conversationSummary -> !conversationSummary.titleGenerated())
                    .isEmpty()) {
                return;
            }
            chatStore.updateConversationTitle(conversationId, title);
            Platform.runLater(this::refreshConversations);
        } catch (RuntimeException exception) {
            LOGGER.log(Level.WARNING, "Unable to persist conversation title", exception);
        }
    }

    private String normalizeGeneratedTitle(String rawTitle) {
        String title = rawTitle == null ? "" : rawTitle.replace('\n', ' ').replace('\r', ' ').trim();
        while ((title.startsWith("\"") && title.endsWith("\""))
                || (title.startsWith("'") && title.endsWith("'"))) {
            title = title.substring(1, title.length() - 1).trim();
        }
        if (title.length() > TITLE_MAX_CHARACTERS) {
            return title.substring(0, TITLE_MAX_CHARACTERS).trim();
        }
        return title;
    }

    private void restartStreamWatchdog(StreamSession session) {
        if (!isRunningSession(session)) {
            return;
        }
        session.restartWatchdog();
    }

    private void stopStreamWatchdog(StreamSession session) {
        if (session != null) {
            session.stopWatchdog();
        }
    }

    private void newConversation() {
        activeConversationId = null;
        if (activeWorkDirectoryId == null || activeWorkDirectoryId.isBlank()) {
            refreshWorkspaceData();
        }
        if (activeWorkDirectoryId != null && !activeWorkDirectoryId.isBlank()) {
            expandedProjectIds.add(activeWorkDirectoryId);
        }
        conversation.clear();
        chatView.clearMessages();
        LOGGER.info("New conversation started");
        chatView.setSendDisabled(false);
        setStatus(i18n.text("chat.ready"));
        showChat();
        renderWorkspaceTree();
    }

    private void newRecentConversation() {
        activeWorkspace = workspaces.stream()
                .filter(workspace -> ChatStore.DEFAULT_WORKSPACE_ID.equals(workspace.id()))
                .findFirst()
                .orElseGet(chatStore::defaultWorkspace);
        activeWorkDirectoryId = chatStore.defaultWorkDirectory(activeWorkspace.id()).id();
        newConversation();
    }

    private void cancelRunningSession(String conversationId) {
        StreamSession session = runningSessions.remove(conversationId);
        if (session == null) {
            return;
        }
        session.stopTimers();
        Disposable stream = session.stream();
        if (stream instanceof AgentRuntime.InterruptibleStream interruptibleStream) {
            interruptibleStream.interrupt();
        }
        if (stream != null && !stream.isDisposed()) {
            stream.dispose();
        }
    }

    private void cancelSessionsForDirectory(String directoryId) {
        List<String> conversationIds = runningSessions.keySet().stream()
                .filter(id -> chatStore.findConversation(id)
                        .map(summary -> Objects.equals(directoryId, summary.workDirectoryId()))
                        .orElse(false))
                .toList();
        conversationIds.forEach(this::cancelRunningSession);
    }

    private void cancelSessionsForWorkspace(String workspaceId) {
        List<String> conversationIds = runningSessions.keySet().stream()
                .filter(id -> chatStore.findConversation(id)
                        .map(summary -> Objects.equals(workspaceId, summary.workspaceId()))
                        .orElse(false))
                .toList();
        conversationIds.forEach(this::cancelRunningSession);
    }

    private void setStatus(String text) {
        chatView.setStatus(text);
    }

    /** 工具事件只更新紧凑状态栏，不把内部调用参数或子 Agent 文本混入聊天记录。 */
    private void updateAgentActivity(StreamSession session, AgentActivity activity) {
        if (!isRunningSession(session)) {
            return;
        }
        if (activity.stage() == AgentActivity.Stage.STARTED && isSettingsTool(activity.toolName())) {
            // UI Action 关联真实工具调用 ID；领域校验由 onActing middleware 负责。
            session.rememberToolCall(activity.toolName(), activity.toolCallId());
        }
        if (!isVisibleConversation(session)) {
            return;
        }
        if (activity.stage() == AgentActivity.Stage.FINISHED) {
            if (session.toolFinished() == 0) {
                setStatus(i18n.text("chat.streaming"));
            }
            return;
        }
        session.toolStarted();
        String key = switch (activity.toolName()) {
            case "write_file", "edit_file" -> "chat.activityEditing";
            case "read_file", "grep_files", "glob_files", "list_files" ->
                    "chat.activityInspecting";
            case "run_project_check" -> "chat.activityChecking";
            case "review_code" -> "chat.activityReviewing";
            default -> "chat.activityTool";
        };
        setStatus(i18n.text(key));
    }

    private boolean isSettingsTool(String toolName) {
        return SettingsTools.PROPOSE_CHANGE_TOOL.equals(toolName)
                || SettingsTools.ASK_QUESTION_TOOL.equals(toolName);
    }

    private void showToast(String text) {
        toastDismiss.stop();
        // 显示前先重置不透明度，避免之前被中断的淡出泄漏到新 toast 的淡入中。
        toastLabel.setOpacity(1.0);
        toastLabel.setText(text);
        toastLabel.setManaged(true);
        toastLabel.setVisible(true);
        toastLabel.toFront();
        FadeTransition fade = new FadeTransition(TOAST_FADE_IN_DURATION, toastLabel);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        fade.play();
        toastDismiss.playFromStart();
    }

    private void applyTheme() {
        if (scene == null) {
            return;
        }
        scene.getRoot().getStyleClass().removeAll(StyleClasses.THEME_LIGHT, StyleClasses.THEME_DARK);
        scene.getRoot().getStyleClass().add(activeThemeStyleClass());
        // 用户可选字体仅来自应用级字体包加上内置的默认字体。缺失或旧版的
        // 取值会在写入场景样式之前先回退到默认值。
        String fontFamily = resolveUiFont(settings.uiFont());
        String fontFamilyValue = cssFontFamilyValue(fontFamily);
        LOGGER.info(() -> "Applying theme font: requested=" + settings.uiFont()
                + ", resolved=" + fontFamily
                + ", cssValue=" + fontFamilyValue);
        scene.getRoot().setStyle("-fx-font-family: " + fontFamilyValue + "; -fx-font-size: "
                + settings.uiFontSize() + "px;");
        // 弹窗与对话框存在于各自的场景中；让它们的内联字体与主窗口保持一致。
        workspaceTree.setFontFamilyValue(fontFamilyValue);
        recentChats.setFontFamilyValue(fontFamilyValue);
    }

    private String themeLabel(UiTheme theme) {
        return i18n.text("settings.theme." + theme.name());
    }

    private List<String> availableUiFonts() {
        return BundledFonts.availableFamilies();
    }

    private String resolveUiFont(String fontFamily) {
        String requestedFont = trimOrDefault(fontFamily, AppSettings.DEFAULT_UI_FONT);
        return fontCombo.getItems().contains(requestedFont) ? requestedFont : AppSettings.DEFAULT_UI_FONT;
    }

    private String cssFontFamilyValue(String fontFamily) {
        // 与浏览器 CSS 不同，JavaFX 的 -fx-font-family 只接受单一字体族。逗号分隔的回退列表
        // 在 macOS 上会使该声明失效，因此让 JavaFX 自行选择 CJK 与 emoji 的回退字形，
        // 同时把所请求的内置字体族作为控件的基础字体。
        return cssQuotedFontFamily(fontFamily);
    }

    private String cssQuotedFontFamily(String fontFamily) {
        String escaped = fontFamily.replace("\\", "\\\\").replace("\"", "\\\"");
        return "\"" + escaped + "\"";
    }

    private String activeThemeStyleClass() {
        // SYSTEM 主题目前依赖 macOS 注入的外观属性；拿不到时默认按浅色处理，避免误进深色。
        boolean dark = settings.theme() == UiTheme.DARK
                || (settings.theme() == UiTheme.SYSTEM && isSystemDark());
        return dark ? StyleClasses.THEME_DARK : StyleClasses.THEME_LIGHT;
    }

    private boolean isSystemDark() {
        String mode = System.getProperty("apple.awt.application.appearance", "");
        return mode.toLowerCase().contains("dark");
    }

    private boolean isRunningSession(StreamSession session) {
        // 完成、超时或删除后，Reactor/JavaFX 队列仍可能残留回调；按会话和实例双重校验。
        return session != null && runningSessions.get(session.conversationId()) == session;
    }

    private boolean isVisibleConversation(StreamSession session) {
        return session != null && Objects.equals(activeConversationId, session.conversationId());
    }

    private void updateVisibleAssistantNow(StreamSession session, String text) {
        if (isVisibleConversation(session) && session.assistantBody() != null) {
            chatView.updateMessageNow(session.assistantBody(), text);
        }
    }

    private void updateComposerForVisibleConversation() {
        boolean streaming = activeConversationId != null && runningSessions.containsKey(activeConversationId);
        chatView.setSendDisabled(streaming);
        setStatus(i18n.text(streaming ? "chat.streaming" : "chat.ready"));
    }

    private void attachPendingCard(StreamSession session) {
        ChatMessageBubble body = session.assistantBody();
        if (body == null) {
            return;
        }
        UiAction<SettingsQuestion> questionAction = session.attachedSettingsQuestion();
        if (questionAction != null) {
            deliverUiAction(session, questionAction, () -> new SettingsQuestionCard(
                    questionAction.payload(),
                    i18n,
                    option -> handleUiActionClick(
                            session, questionAction, () -> handleSettingsOption(option)),
                    value -> handleUiActionClick(
                            session, questionAction, () -> handleSettingsCustomInput(value))));
            return;
        }
        UiAction<SettingsChangeProposal> proposalAction = session.attachedSettingsProposal();
        if (proposalAction != null) {
            deliverUiAction(session, proposalAction, () -> new SettingsProposalCard(
                    proposalAction.payload(),
                    i18n,
                    this::settingLabel,
                    () -> handleUiActionClick(
                            session, proposalAction, () -> applySettingsProposal(proposalAction.payload())),
                    () -> handleUiActionClick(session, proposalAction, () -> {
                        setStatus(i18n.text("settingsAssistant.cancelled"));
                        showToast(i18n.text("settingsAssistant.cancelled"));
                    })));
            return;
        }
        RecentConversationDeletionProposal deletionProposal = session.attachedRecentDeletionProposal();
        if (deletionProposal != null) {
            if (!session.markAttachmentsBound(body)) {
                return;
            }
            body.addAttachment(new RecentConversationDeletionCard(
                    deletionProposal,
                    i18n,
                    () -> confirmRecentDeletion(session, deletionProposal),
                    () -> {
                        setStatus(i18n.text("recentDeletion.cancelled"));
                        showToast(i18n.text("recentDeletion.cancelled"));
                    }));
        }
    }

    private <T> void deliverUiAction(
            StreamSession session,
            UiAction<T> action,
            Supplier<Node> cardFactory) {
        if (action.status() == UiActionStatus.CLICKED || action.status() == UiActionStatus.FAILED) {
            return;
        }
        ChatMessageBubble body = session.assistantBody();
        if (body == null || body.hasAttachment(action.actionId())) {
            return;
        }
        Node card = body.addAttachment(action.actionId(), cardFactory.get());
        action.markSent();
        logUiAction(session, action, "sent");
        if (isUiActionRendered(body, card)) {
            action.markRendered();
            logUiAction(session, action, "rendered");
        } else {
            // 尚未进入 Scene 时等待下一次 JavaFX 事件循环；这不是模型错误，不能触发 LLM 重试。
            Platform.runLater(() -> acknowledgeUiActionRender(session, action, cardFactory, body, card));
        }
    }

    private <T> void acknowledgeUiActionRender(
            StreamSession session,
            UiAction<T> action,
            Supplier<Node> cardFactory,
            ChatMessageBubble attemptedBody,
            Node card) {
        if (action.status() != UiActionStatus.SENT) {
            return;
        }
        boolean rendered = isUiActionRendered(attemptedBody, card);
        if (rendered) {
            action.markRendered();
            logUiAction(session, action, "rendered");
            return;
        }
        if (action.canRetryUiDelivery(UI_ACTION_MAX_DELIVERY_ATTEMPTS)) {
            // 渲染失败只重放缓存的 UI Action；不追加 prompt，也不再次调用模型。
            ChatMessageBubble currentBody = session.assistantBody();
            if (currentBody == attemptedBody && currentBody.hasAttachment(action.actionId())) {
                Node replayedCard = currentBody.replayAttachment(action.actionId());
                action.markSent();
                logUiAction(session, action, "resent");
                Platform.runLater(() -> acknowledgeUiActionRender(
                        session, action, cardFactory, currentBody, replayedCard));
            } else {
                deliverUiAction(session, action, cardFactory);
            }
            return;
        }
        action.markFailed();
        logUiAction(session, action, "failed");
        updateVisibleAssistantNow(session, i18n.text("settingsAssistant.cardUnavailable"));
        if (isVisibleConversation(session)) {
            setStatus(i18n.text("settingsAssistant.cardUnavailable"));
        }
    }

    private boolean isUiActionRendered(ChatMessageBubble body, Node card) {
        return card != null
                && card.getParent() == body
                && card.getScene() != null
                && card.isManaged()
                && card.isVisible();
    }

    private void handleUiActionClick(StreamSession session, UiAction<?> action, Runnable handler) {
        if (action.status() != UiActionStatus.RENDERED) {
            LOGGER.warning(() -> "Ignored UI action click before render ACK: conversationId="
                    + session.conversationId() + ", actionId=" + action.actionId()
                    + ", status=" + action.status());
            return;
        }
        action.markClicked();
        logUiAction(session, action, "clicked");
        handler.run();
    }

    private void logUiAction(StreamSession session, UiAction<?> action, String transition) {
        LOGGER.info(() -> "UI Action " + transition
                + ": conversationId=" + session.conversationId()
                + ", toolCallId=" + action.toolCallId()
                + ", actionId=" + action.actionId()
                + ", type=" + action.type()
                + ", status=" + action.status()
                + ", uiDeliveryAttempts=" + action.uiDeliveryAttempts());
    }


}
