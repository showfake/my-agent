package com.myagent.myagent.ui;

/**
 * 集中管理所有 JavaFX 控件的 CSS 样式类名称，消除散落在各 UI 组件里的字符串魔法值。
 *
 * <p>用法示例：
 * <pre>{@code
 *     title.getStyleClass().add(StyleClasses.APP_HEADER_TITLE);
 * }</pre>
 *
 * <p>约定：
 * <ul>
 *   <li>每个常量的值必须与 {@code app.css} / {@code workspace.css} 中的 {@code .class} 选择器完全一致，
 *       改名时请同步修改 CSS，否则样式会静默失效。</li>
 *   <li>常量名采用全大写下划线风格，按 UI 区域分组，便于在 IDE 中输入前缀即可联想。</li>
 *   <li>这里只存放“样式类字符串”，不存放字号、颜色等具体样式值——那属于 CSS 的职责。</li>
 * </ul>
 *
 * <p>历史：此前样式类名以魔法字符串直接写在 {@code getStyleClass().add("...")} 中，
 * 跨 20+ 个文件，拼写错误无法在编译期发现。本类作为单一事实来源（single source of truth），
 * 同时让 {@code WorkspaceTreeView} 等文件里局部定义的 {@code THEME_DARK}/{@code THEME_LIGHT}
 * 也可改为引用本类的 {@link #THEME_DARK} / {@link #THEME_LIGHT}。</p>
 */
public final class StyleClasses {

    /** 私有构造：纯常量工具类，禁止实例化。 */
    private StyleClasses() {
        throw new AssertionError("No instances for constant holder class");
    }

    // ---------------------------------------------------------------------
    // 全局 / 主题 / 根容器
    // ---------------------------------------------------------------------

    /** 应用根容器样式类，挂在 Scene 根节点上（MainController）。 */
    public static final String APP_ROOT = "app-root";

    /** 顶层窗口根容器样式类，用于承载整个应用的窗口外壳（MyAgentApplication）。 */
    public static final String APP_WINDOW = "app-window";

    /** 亮色主题样式类，挂到根节点开启浅色配色（app.css 的 {@code .theme-light}）。 */
    public static final String THEME_LIGHT = "theme-light";

    /** 暗色主题样式类，挂到根节点开启深色配色（app.css 的 {@code .theme-dark}）。 */
    public static final String THEME_DARK = "theme-dark";

    // ---------------------------------------------------------------------
    // 侧边栏 / 品牌区（MainController 左侧导航）
    // ---------------------------------------------------------------------

    /** 左侧主侧边栏容器。 */
    public static final String SIDEBAR = "sidebar";

    /** 侧边栏内品牌（产品名）整行容器。 */
    public static final String BRAND_ROW = "brand-row";

    /** 品牌图标（logo 标记）。 */
    public static final String BRAND_MARK = "brand-mark";

    /** 品牌标记中的蓝色能量条。 */
    public static final String BRAND_ENERGY_BAR = "brand-energy-bar";

    /** 品牌标记中的几何字形线条。 */
    public static final String BRAND_GLYPH = "brand-glyph";

    /** 品牌主标题文字（产品名）。 */
    public static final String BRAND_TITLE = "brand-title";

    /** 品牌副标题文字（产品定位/范围描述）。 */
    public static final String BRAND_SUBTITLE = "brand-subtitle";

    /** 侧边栏一级行的统一尺寸契约（聊天、项目、最近、设置）。 */
    public static final String SIDEBAR_ROW = "sidebar-row";

    /** 侧边栏二级会话行的统一尺寸契约。 */
    public static final String SIDEBAR_SUB_ROW = "sidebar-sub-row";

    /** 具有组件内 selected 状态的侧边栏行。 */
    public static final String SIDEBAR_SELECTABLE_ROW = "sidebar-selectable-row";

    /** 侧边栏导航按钮（如“设置”“对话”入口）。 */
    public static final String NAV_BUTTON = "nav-button";

    /** 导航按钮处于选中态时追加的修饰类（与 {@link #NAV_BUTTON} 叠加）。 */
    public static final String SELECTED = "selected";

    // ---------------------------------------------------------------------
    // 页面通用布局（ChatView / MainController 各 page）
    // ---------------------------------------------------------------------

    /** 通用页面容器类（聊天页、设置页等复用）。 */
    public static final String PAGE = "page";

    /** 主工作区之间独立参与布局的一像素分隔条。 */
    public static final String LAYOUT_DIVIDER = "layout-divider";

    /** 水平分隔条方向修饰类。 */
    public static final String HORIZONTAL = "horizontal";

    /** 垂直分隔条方向修饰类。 */
    public static final String VERTICAL = "vertical";

    /** 页面顶部紧凑标题栏。 */
    public static final String PAGE_HEADER = "page-header";

    /** 聊天主内容区（消息列表 + 输入区的整体页面）。 */
    public static final String CHAT_INPUT = "chat-input";

    /** 底部输入区外壳（composer 容器）。 */
    public static final String COMPOSER = "composer";

    /** 输入框与底部操作栏组成的单一有边框表面。 */
    public static final String COMPOSER_SURFACE = "composer-surface";

    /** 输入区右侧操作按钮组（发送 / 新建会话等）。 */
    public static final String COMPOSER_ACTIONS = "composer-actions";

    /** 流式生成期间替代发送按钮的停止操作。 */
    public static final String STOP_BUTTON = "stop-button";

    /** 状态提示文字（如连接状态、模型就绪等）。 */
    public static final String STATUS_LABEL = "status-label";

    /** 列表首行修饰类，用于去除首条消息多余的顶部间距。 */
    public static final String FIRST = "first";

    // ---------------------------------------------------------------------
    // 应用头栏 / 对话框头栏（AppHeaderBar / DialogHeaderBar）
    // ---------------------------------------------------------------------

    /** 扩展式窗口（EXTENDED stage）的应用头栏容器。 */
    public static final String APP_HEADER_BAR = "app-header-bar";

    /** 应用头栏居中标题文字。 */
    public static final String APP_HEADER_TITLE = "app-header-title";

    /** 自定义对话框头栏容器（workspace.css）。 */
    public static final String DIALOG_HEADER_BAR = "dialog-header-bar";

    /** 对话框头栏居中标题文字（workspace.css）。 */
    public static final String DIALOG_HEADER_TITLE = "dialog-header-title";

    // ---------------------------------------------------------------------
    // 消息气泡 / 聊天（ChatView / ChatMessageBubble / ChatThinkingIndicator）
    // ---------------------------------------------------------------------

    /** 消息列表容器。 */
    public static final String MESSAGE_LIST = "message-list";

    /** 原生虚拟对话列表的外层容器。 */
    public static final String MESSAGES_SCROLL = "messages-scroll";

    /** 单条消息的 ListCell 可复用单元。 */
    public static final String MESSAGE_LIST_CELL = "message-list-cell";

    /** 消息作者名标签。 */
    public static final String MESSAGE_AUTHOR = "message-author";

    /** “思考中”指示块容器（打字省略号动画的外层）。 */
    public static final String MESSAGE_THINKING = "message-thinking";

    /** 思考提示文字（“正在思考…”）。 */
    public static final String THINKING_LABEL = "thinking-label";

    /** 思考动画的省略号容器（多个点的外层）。 */
    public static final String THINKING_DOTS = "thinking-dots";

    /** 思考动画中的单个圆点。 */
    public static final String THINKING_DOT = "thinking-dot";

    // ---------------------------------------------------------------------
    // Markdown 渲染（MarkdownTextView / EmojiImageNode / SelectableTextFlow）
    // ---------------------------------------------------------------------

    /** Markdown 正文根容器，所有富文本节点挂载其下。 */
    public static final String MARKDOWN_BODY = "markdown-body";

    /** 普通段落文字。 */
    public static final String MARKDOWN_TEXT = "markdown-text";

    /** 块级引用（blockquote）。 */
    public static final String MARKDOWN_BLOCK_QUOTE = "markdown-block-quote";

    /** 分隔线容器（整行）。 */
    public static final String MARKDOWN_HORIZONTAL_RULE_LINE = "markdown-horizontal-rule-line";

    /** 分隔线本身（hr 元素）。 */
    public static final String MARKDOWN_HORIZONTAL_RULE = "markdown-horizontal-rule";

    /** 无序列表项目符号圆点。 */
    public static final String MARKDOWN_LIST_BULLET = "markdown-list-bullet";

    /** 列表项序号/符号标记（有序列表数字、任务勾选框等）。 */
    public static final String MARKDOWN_LIST_MARKER = "markdown-list-marker";

    /** 列表项文字内容区。 */
    public static final String MARKDOWN_LIST_CONTENT = "markdown-list-content";

    /** 表格容器。 */
    public static final String MARKDOWN_TABLE = "markdown-table";

    /** 单元格容器（不含内容文字，负责边框/内边距）。 */
    public static final String MARKDOWN_TABLE_CELL = "markdown-table-cell";

    /** 表头单元格（与 {@link #MARKDOWN_TABLE_CELL} 叠加）。 */
    public static final String MARKDOWN_TABLE_HEADER_CELL = "markdown-table-header-cell";

    /** 表体单元格（与 {@link #MARKDOWN_TABLE_CELL} 叠加）。 */
    public static final String MARKDOWN_TABLE_BODY_CELL = "markdown-table-body-cell";

    /** 单元格被选中的修饰类（与 {@link #MARKDOWN_TABLE_CELL} 叠加）。 */
    public static final String MARKDOWN_TABLE_CELL_SELECTED = "markdown-table-cell-selected";

    /** 单元格内实际文字内容。 */
    public static final String MARKDOWN_TABLE_CELL_CONTENT = "markdown-table-cell-content";

    /** 单元格右对齐修饰类。 */
    public static final String MARKDOWN_TABLE_CELL_RIGHT = "markdown-table-cell-right";

    /** 单元格居中修饰类。 */
    public static final String MARKDOWN_TABLE_CELL_CENTER = "markdown-table-cell-center";

    /** 单元格左对齐修饰类。 */
    public static final String MARKDOWN_TABLE_CELL_LEFT = "markdown-table-cell-left";

    /** 行内代码块容器。 */
    public static final String MARKDOWN_CODE_BLOCK = "markdown-code-block";

    /** 代码块内文字。 */
    public static final String MARKDOWN_CODE_TEXT = "markdown-code-text";

    /** 代码块右上角复制图标。 */
    public static final String MARKDOWN_COPY_ICON = "markdown-copy-icon";

    /** 代码块复制按钮容器。 */
    public static final String MARKDOWN_COPY_BUTTON = "markdown-copy-button";

    /** 可文本选区高亮（选中 Markdown 文字时的高亮背景）。 */
    public static final String MARKDOWN_SELECTION = "markdown-selection";

    /** 表情图片节点外层（EmojiImageNode）。 */
    public static final String MARKDOWN_EMOJI = "markdown-emoji";

    /** 表情图片元素本身。 */
    public static final String MARKDOWN_EMOJI_IMAGE = "markdown-emoji-image";

    /** 表情加载失败时的文字兜底。 */
    public static final String MARKDOWN_EMOJI_FALLBACK = "markdown-emoji-fallback";

    /** 可选区文本流外层容器（SelectableTextFlow）。 */
    public static final String SELECTABLE_TEXT_FLOW = "selectable-text-flow";

    /** 可选区内部文字内容。 */
    public static final String SELECTABLE_TEXT_CONTENT = "selectable-text-content";

    // ---------------------------------------------------------------------
    // 设置页（MainController / Settings* 卡片）
    // ---------------------------------------------------------------------

    /** 设置页表单外层容器。 */
    public static final String SETTINGS_FORM = "settings-form";

    /** 设置页可滚动容器（ScrollPane）。 */
    public static final String SETTINGS_SCROLL = "settings-scroll";

    /** 设置分组卡片（连接 / 模型限制 / 偏好三张卡）。 */
    public static final String SETTINGS_CARD = "settings-card";

    /** 设置分组小标题（如“连接”“模型限制”）。 */
    public static final String SETTINGS_SECTION_TITLE = "settings-section-title";

    /** 单条设置项行（label + 控件水平排列）。 */
    public static final String SETTING_ROW = "setting-row";

    /** 设置项左侧标签文字。 */
    public static final String SETTING_LABEL = "setting-label";

    /** API Key 密码输入框；掩码字号独立收紧，避免实心圆随全局 UI 字号显得过重。 */
    public static final String API_KEY_FIELD = "api-key-field";

    /** 自定义下拉选择控件（SettingsSelect）。 */
    public static final String SETTINGS_SELECT = "settings-select";

    /** 设置助手：建议卡片容器（SettingsProposalCard / SettingsQuestionCard 复用）。 */
    public static final String SETTINGS_ASSISTANT_CARD = "settings-assistant-card";

    /** 建议卡片标题。 */
    public static final String SETTINGS_ASSISTANT_TITLE = "settings-assistant-title";

    /** 建议卡片内“变更项”内容区。 */
    public static final String SETTINGS_ASSISTANT_CHANGES = "settings-assistant-changes";

    /** 建议卡片内单个变更项行。 */
    public static final String SETTINGS_ASSISTANT_CHANGE_VALUES = "settings-assistant-change-values";

    /** 建议卡片内设置项标签。 */
    public static final String SETTINGS_ASSISTANT_SETTING_LABEL = "settings-assistant-setting-label";

    /** 建议卡片底部操作按钮组。 */
    public static final String SETTINGS_ASSISTANT_ACTIONS = "settings-assistant-actions";

    /** 问题卡片内提问文字。 */
    public static final String SETTINGS_ASSISTANT_PROMPT = "settings-assistant-prompt";

    /** 问题卡片内选项区。 */
    public static final String SETTINGS_ASSISTANT_OPTIONS = "settings-assistant-options";

    /** 问题卡片内自定义输入行。 */
    public static final String SETTINGS_ASSISTANT_CUSTOM_ROW = "settings-assistant-custom-row";

    // ---------------------------------------------------------------------
    // 内存滑块（MainController JVM 内存调节）
    // ---------------------------------------------------------------------

    /** 滑块整体控件容器。 */
    public static final String SLIDER_SCALE = "slider-scale";

    /** 滑块刻度标记小竖线。 */
    public static final String SLIDER_TICK_MARK = "slider-tick-mark";

    /** 滑块刻度文字标签。 */
    public static final String SLIDER_TICK_LABEL = "slider-tick-label";

    /** 自定义内存滑块控件外壳。 */
    public static final String MEMORY_SLIDER_CONTROL = "memory-slider-control";

    /** 内存滑块轨道。 */
    public static final String MEMORY_SLIDER_TRACK = "memory-slider-track";

    /** 内存滑块拖拽滑块（thumb）。 */
    public static final String MEMORY_SLIDER_THUMB = "memory-slider-thumb";

    // ---------------------------------------------------------------------
    // 通用按钮（多处复用）
    // ---------------------------------------------------------------------

    /** 主操作按钮（高亮蓝色，如“保存”“发送”）。 */
    public static final String PRIMARY_BUTTON = "primary-button";

    /** 次级工具栏按钮（低调描边，如“新建会话”）。 */
    public static final String TOOLBAR_BUTTON = "toolbar-button";

    /** 轻量提示气泡（toast 通知）。 */
    public static final String TOAST = "toast";

    // ---------------------------------------------------------------------
    // 工作区树（WorkspaceTreeView / WorkspaceTextInputDialog）
    // ---------------------------------------------------------------------

    /** 工作区目录树根容器。 */
    public static final String WORKSPACE_TREE = "workspace-tree";

    /** 工作区目录/会话列表滚动容器。 */
    public static final String WORKSPACE_SCROLL = "workspace-scroll";

    /** 工作区空状态提示区。 */
    public static final String WORKSPACE_EMPTY = "workspace-empty";

    /** 工作区导航整行（标题 + 折叠箭头）。 */
    public static final String WORKSPACE_NAV_ROW = "workspace-nav-row";

    /** 工作区标题文字。 */
    public static final String WORKSPACE_TITLE = "workspace-title";

    /** 工作区折叠/展开箭头。 */
    public static final String WORKSPACE_NAV_CHEVRON = "workspace-nav-chevron";

    /** 工作区目录列表容器。 */
    public static final String WORKSPACE_DIRECTORY_LIST = "workspace-directory-list";

    /** 项目列表与最近分组共享的滚动内容列。 */
    public static final String WORKSPACE_NAVIGATION_LIST = "workspace-navigation-list";

    /** 工作区目录名文字。 */
    public static final String WORKSPACE_DIRECTORY_NAME = "workspace-directory-name";

    /** 工作区目录行容器。 */
    public static final String WORKSPACE_DIRECTORY_ROW = "workspace-directory-row";

    /** 工作区项目（工程）图标。 */
    public static final String WORKSPACE_PROJECT_ICON = "workspace-project-icon";

    /** 工作区行右侧菜单按钮。 */
    public static final String WORKSPACE_MENU_BUTTON = "workspace-menu-button";

    /** 工作区行快速操作按钮（如重命名）。 */
    public static final String WORKSPACE_QUICK_BUTTON = "workspace-quick-button";

    /** 工作区会话标题。 */
    public static final String WORKSPACE_CONVERSATION_TITLE = "workspace-conversation-title";

    /** 工作区会话菜单按钮。 */
    public static final String WORKSPACE_CONVERSATION_MENU_BUTTON = "workspace-conversation-menu-button";

    /** 工作区会话行容器。 */
    public static final String WORKSPACE_CONVERSATION_ROW = "workspace-conversation-row";

    /** 工作区会话分页器。 */
    public static final String WORKSPACE_CONVERSATION_PAGER = "workspace-conversation-pager";

    /** 工作区展开/收起按钮。 */
    public static final String WORKSPACE_EXPAND_BUTTON = "workspace-expand-button";

    /** 工作区菜单内图标。 */
    public static final String WORKSPACE_MENU_ICON = "workspace-menu-icon";

    /** 工作区操作图标（菜单项图标）。 */
    public static final String WORKSPACE_ACTION_ICON = "workspace-action-icon";

    /** 工作区纯图标按钮。 */
    public static final String WORKSPACE_ICON_BUTTON = "workspace-icon-button";

    /** 工作区输入对话框标签。 */
    public static final String WORKSPACE_DIALOG_LABEL = "workspace-dialog-label";

    /** 工作区输入对话框表单容器。 */
    public static final String WORKSPACE_DIALOG_FORM = "workspace-dialog-form";

    /** 工作区输入对话框底部按钮栏。 */
    public static final String WORKSPACE_DIALOG_BUTTON_BAR = "workspace-dialog-button-bar";

    /** 普通聊天的“最近”分组根容器。 */
    public static final String RECENT_CHATS = "recent-chats";

    /** “最近”分组标题行。 */
    public static final String RECENT_HEADER = "recent-header";

    /** “最近”对话列表。 */
    public static final String RECENT_LIST = "recent-list";

    /** “最近”中的对话行。 */
    public static final String RECENT_CONVERSATION_ROW = "recent-conversation-row";

    /** 置顶对话旁的状态图标。 */
    public static final String RECENT_PIN_ICON = "recent-pin-icon";

    /** “最近”为空时的紧凑提示。 */
    public static final String RECENT_EMPTY = "recent-empty";
}
