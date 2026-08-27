package com.myagent.myagent.ui.icons;

import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;

/**
 * 集中式图标工厂：从 {@code .svg} 源文件加载 Lucide 风格线性图标，
 * 替代原先依赖 Ikonli / Material Design 字体字形的方案。
 *
 * <h2>设计约定（IntelliJ IDEA 风格的 UI 控件图标）</h2>
 * <ul>
 *     <li>统一 24×24 视图框，线性 stroke 风格（非填充）。</li>
 *     <li>描边宽度 1.75，端点与拐角均为 round，整体克制、硬朗、不卡通化。</li>
 *     <li>图标来源：Lucide 开源线性图标集（MIT）为主，少量项目语义图标
 *         （folder_open / pin / pin_off / copy）为补绘简化造型，统一规格。</li>
 * </ul>
 *
 * <h2>为什么是「加载 .svg」而不是「运行时解析 .svg」</h2>
 * JavaFX 26 没有原生 {@code .svg} 渲染器，不能直接把 svg 文件当图片加载；
 * 但图标又必须是矢量、随主题变色、零运行时依赖。本类的做法是<b>借鉴 IntelliJ
 * 的思路</b>：<b>{@code .svg} 文件是图标的唯一事实来源</b>，在<b>类加载时</b>
 * （一次性）用极轻量的 XML 解析读出每条 {@code <path d="...">}，用 {@code |}
 * 连接成 path 数据字符串缓存起来；运行时仍构造 {@code SVGPath}（零依赖、矢量、
 * 随主题变色）。效果等价于 IDEA 的 build-time SVGTranslator，只是把"构建期生成"
 * 换成"加载期读取"——改图标只需改 {@code .svg} 文件，无需触碰本类。
 *
 * <h2>颜色不在此处硬编码</h2>
 * 由 {@code app.css} / {@code workspace.css} 的 {@code .app-icon} 通过
 * {@code -fx-stroke} 绑定主题变量（默认 {@code -app-muted}，hover/selected 切换），
 * 因此图标可随明暗主题自动变色。
 *
 * <h2>文件约定</h2>
 * 每个图标在 {@code src/main/resources/com/myagent/myagent/icons/} 下有一个同名
 * {@code .svg}（如 {@code settings.svg} → 常量 {@link #SETTINGS}）。新增图标只需
 * 放一个符合 Lucide 格式的 .svg，并在下方常量区加一行 {@code public static final
 * String XXX = load("xxx.svg");} 即可，无需手写 path 数据。
 */
public final class Icons {

    /** 视图框尺寸，所有图标均基于此坐标系绘制。 */
    public static final double VIEWBOX = 24.0;

    /** 图标 .svg 源文件所在资源目录（classpath 相对路径）。 */
    private static final String ICON_DIR = "/com/myagent/myagent/icons/";

    private Icons() {
    }

    // ---- 语义图标常量：从同名 .svg 文件加载，path 数据用 '|' 连接多段 ----
    // 命名：常量 UPPER_SNAKE 对应文件名 xxx.svg（snake_case）。

    public static final String CHAT = load("chat.svg");
    public static final String SETTINGS = load("settings.svg");
    public static final String CHEVRON_RIGHT = load("chevron_right.svg");
    public static final String PLUS = load("plus.svg");
    public static final String FOLDER_PLUS = load("folder_plus.svg");
    public static final String FOLDER_OPEN = load("folder_open.svg");
    /** 收起状态的闭合文件夹。 */
    public static final String FOLDER = load("folder.svg");
    public static final String NOTEBOOK = load("notebook.svg");
    public static final String DOTS_HORIZONTAL = load("dots_horizontal.svg");
    public static final String PENCIL = load("pencil.svg");
    /** 固定（图钉）。使用常规纵向 push-pin 轮廓，避免与排序或菱形状态图标混淆。 */
    public static final String PIN = load("pin.svg");
    /** 取消固定。同 PIN 加对角斜线。 */
    public static final String PIN_OFF = load("pin_off.svg");
    /** 归档（盒子）。Lucide archive。菜单中"删除"已改用 {@link #TRASH} 更直观。 */
    public static final String ARCHIVE = load("archive.svg");
    /** 删除 / 垃圾桶（菜单"移除 / 删除工作空间 / 删除会话"）。Lucide trash-2。 */
    public static final String TRASH = load("trash.svg");
    /** 复制。Lucide copy。 */
    public static final String COPY = load("copy.svg");
    /** 发送消息。Lucide arrow-up。 */
    public static final String SEND = load("send.svg");
    /** 停止流式生成。紧凑方形 stop。 */
    public static final String STOP = load("stop.svg");
    /** AI 总结 / 生成。Lucide sparkles。 */
    public static final String SPARKLES = load("sparkles.svg");

    // ---- 加载实现 ----

    /**
     * 从 classpath 读取同名 .svg，提取所有 {@code <path d="...">} 的 d 属性，
     * 合并为同一个 {@link SVGPath} 的 path 数据。
     *
     * <p>仅在类加载期调用一次，异常立即抛出以便尽早暴露"svg 缺失/格式错误"。
     *
     * @param fileName icons 目录下的 svg 文件名（如 {@code "settings.svg"}）
     * @return 合并后的 path 数据
     * @throws IllegalStateException 当资源缺失或解析失败时
     */
    private static String load(String fileName) {
        String resource = ICON_DIR + fileName;
        try (InputStream in = Icons.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("图标资源未找到: " + resource);
            }
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            // 图标文件受控（项目自带），关闭外部实体解析避免 XXE。
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            DocumentBuilder db = dbf.newDocumentBuilder();
            var doc = db.parse(in);
            var pathNodes = doc.getElementsByTagName("path");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < pathNodes.getLength(); i++) {
                var d = pathNodes.item(i).getAttributes().getNamedItem("d");
                if (d == null) {
                    continue;
                }
                if (!sb.isEmpty()) {
                    sb.append(' ');
                }
                sb.append(d.getNodeValue().trim());
            }
            if (sb.isEmpty()) {
                throw new IllegalStateException("图标 " + resource + " 未包含任何 <path d>");
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("加载图标失败: " + resource, e);
        }
    }

    /**
     * 图标节点：在固定尺寸方块内居中承载 {@link SVGPath}。
     *
     * <p>直接用 {@code SVGPath} 时其 layout 尺寸无法按像素控制（JavaFX 不识别
     * width/height），因此包一层 {@code StackPane} 设定精确边长，并把 path 内容
     * （基于 24×24 视图框）等比缩放填满该方块。这样既能在 HBox/VBox 中正确参与
     * 布局，又能保证任意尺寸下矢量清晰。
     *
     * <p>单个语义图标可能由多条 path 组成。它们必须合并到同一个 {@link SVGPath}：
     * JavaFX 会分别居中每个独立节点，若逐条 path 创建节点，省略号、垃圾桶等组合图标
     * 会被拆散并重叠到中心位置。
     */
    public static final class AppIcon extends StackPane {
        private final SVGPath primaryPath;

        private AppIcon(String pathData, double size) {
            SVGPath path = new SVGPath();
            path.setContent(pathData);
            path.getStyleClass().add("app-icon");
            path.setScaleX(size / VIEWBOX);
            path.setScaleY(size / VIEWBOX);
            getChildren().add(path);
            this.primaryPath = path;
            setMinSize(size, size);
            setPrefSize(size, size);
            setMaxSize(size, size);
            // 方块本身不参与鼠标命中，命中交给内部按钮/行。
            setPickOnBounds(false);
        }

        /** 内部首个 path 节点，供需要单独取用或附加样式时使用。 */
        public SVGPath path() {
            return primaryPath;
        }

        /**
         * 同步可复用行中的图标轮廓。工作区列表会复用已有行节点以保留 hover/动画状态，
         * 因此仅替换行本身不足以切换闭合文件夹与打开文件夹。
         */
        public void syncPathFrom(AppIcon replacement) {
            if (replacement != null && replacement != this) {
                primaryPath.setContent(replacement.primaryPath.getContent());
            }
        }
    }

    /**
     * 按 path 数据构造一个图标节点。
     *
     * @param pathData 来自本类常量的合并 path {@code d} 数据
     * @param size     图标边长（像素），基于 24×24 视图框等比缩放
     * @return 已应用 {@code app-icon} 样式类、可随主题变色的图标节点
     */
    public static AppIcon icon(String pathData, double size) {
        return new AppIcon(pathData, size);
    }
}
