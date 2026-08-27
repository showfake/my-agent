package com.myagent.myagent.app;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.config.AppPaths;
import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.config.ConfigStore;
import com.myagent.myagent.llm.AgentRuntime;
import com.myagent.myagent.plugin.PluginManager;
import com.myagent.myagent.plugin.PluginRegistry;
import com.myagent.myagent.ui.AppHeaderBar;
import com.myagent.myagent.ui.BundledFonts;
import com.myagent.myagent.ui.StyleClasses;
import com.myagent.myagent.ui.MainController;
import com.myagent.myagent.viewmodel.MainViewModel;
import javafx.application.Application;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.ObjectBinding;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;

public class MyAgentApplication extends Application {
    private static final Logger LOGGER = Logger.getLogger(MyAgentApplication.class.getName());
    private static final double WINDOW_WIDTH = 1100;
    private static final double WINDOW_HEIGHT = 720;
    private static final double MIN_WINDOW_WIDTH = 920;
    private static final double MIN_WINDOW_HEIGHT = 600;

    // 保留旧的私有初始化辅助字段，待后续迁移完成后删除；当前入口已统一使用 ApplicationRuntime。
    private PluginRegistry pluginRegistry;
    private PluginManager pluginManager;
    private ExecutorService pluginLoadExecutor;
    private CompletableFuture<Void> pluginLoadFuture;
    private ChatStore chatStore;
    private MainController controller;
    private ApplicationRuntime applicationRuntime;

    @Override
    public void init() {
        // 在构建任何场景之前，于启动线程上加载内置字体（Noto Sans SC、JetBrains Mono）。
        // 这保证 UI 不会先以回退字体渲染首帧、之后再跳变到 Noto Sans SC，
        // 并让文字从第一帧起就保持清晰。
        BundledFonts.load();
        // 预热 SQLite JDBC 驱动，使原生库解压在启动线程（此处）完成，
        // 而非在启动线程上首次建立 ChatStore 连接时才进行。这把一次性的原生库开销
        // 从窗口首帧绘制中剔除。
        warmUpSqlite();
    }

    /**
     * 触碰一次 sqlite-jdbc 驱动，以强制其原生库在启动线程上被解压并加载。
     * 创建内存连接会触发与首次真实 ChatStore 连接相同的一次性预热路径，
     * 但不会触及用户的数据库文件。
     */
    private void warmUpSqlite() {
        try (Connection ignore = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            // 故意留空：建立连接即完成驱动预热
        } catch (SQLException exception) {
            LOGGER.warning(() -> "SQLite warm-up failed; first real connection will pay the cost: "
                    + exception.getMessage());
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void start(Stage stage) {
        // ChatStore 在窗口显示之前于启动线程上创建。首次运行时会包含 SQLite 打开与建表
        // （约 1 秒），因此窗口会在数据库就绪后出现，UI 可直接渲染用户已有的对话，
        // 无需加载状态。
        applicationRuntime = new ApplicationRuntime();
        controller = new MainController(applicationRuntime.createViewModel());
        BorderPane windowRoot = createWindowRoot(controller);

        Scene scene = new Scene(windowRoot, WINDOW_WIDTH, WINDOW_HEIGHT);
        scene.getStylesheets().addAll(
                Objects.requireNonNull(MyAgentApplication.class.getResource("/com/myagent/myagent/app.css")).toExternalForm(),
                Objects.requireNonNull(MyAgentApplication.class.getResource("/com/myagent/myagent/workspace.css")).toExternalForm());
        controller.attach(scene);
        bindSceneFillToTheme(scene, windowRoot);

        // EXTENDED 让 HeaderBar 占据原生标题栏区域，同时仍由平台负责窗口缩放与按钮。
        // 不支持的平台会自动回退到 DECORATED。
        stage.initStyle(StageStyle.EXTENDED);
        stage.setTitle("My Agent");
        stage.setResizable(true);
        stage.setMinWidth(MIN_WINDOW_WIDTH);
        stage.setMinHeight(MIN_WINDOW_HEIGHT);
        stage.setScene(scene);
        stage.show();
        applicationRuntime.startBackgroundLoading();
        LOGGER.info("Application window shown");
    }

    private BorderPane createWindowRoot(MainController controller) {
        BorderPane windowRoot = new BorderPane();
        windowRoot.getStyleClass().add(StyleClasses.APP_WINDOW);
        windowRoot.setTop(new AppHeaderBar());
        windowRoot.setCenter(controller.getRoot());
        return windowRoot;
    }

    private void bindSceneFillToTheme(Scene scene, BorderPane windowRoot) {
        // HeaderBar 依据 Scene.fill 的亮度来选择清晰可见的原生窗口按钮图标。
        // 这些值镜像了语义化的 -app-window-bg 变量，因为 CSS 无法直接为 Scene.fill 设置样式。
        ObjectBinding<Paint> fill = Bindings.createObjectBinding(
                () -> windowRoot.getStyleClass().contains("theme-dark")
                        ? Color.rgb(43, 45, 48)
                        : Color.rgb(255, 255, 255),
                windowRoot.getStyleClass());
        scene.fillProperty().bind(fill);
    }

    private MainViewModel createInitialViewModel() {
        ConfigStore configStore = new ConfigStore();
        LOGGER.info(() -> "Settings file: " + configStore.settingsFile());
        AppSettings settings = configStore.load();
        pluginRegistry = new PluginRegistry();
        pluginManager = new PluginManager(AppPaths.pluginsDirectory(), pluginRegistry);
        AgentRuntime agentRuntime = new AgentRuntime(pluginRegistry, this::awaitPluginsLoaded);
        // 在窗口显示之前打开聊天数据库（首次运行会创建表），以便 UI 能在启动线程上
        // 同步加载已有对话。
        this.chatStore = new ChatStore();
        LOGGER.info(() -> "Chat database: " + chatStore.databaseFile());
        return new MainViewModel(configStore, settings, chatStore, agentRuntime);
    }

    private void schedulePluginLoad() {
        pluginLoadFuture();
    }

    private synchronized CompletableFuture<Void> pluginLoadFuture() {
        if (pluginLoadFuture == null) {
            pluginLoadExecutor = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "my-agent-plugin-loader");
                thread.setDaemon(true);
                return thread;
            });
            pluginLoadFuture = CompletableFuture.runAsync(() -> pluginManager.loadAll(), pluginLoadExecutor);
        }
        return pluginLoadFuture;
    }

    private void awaitPluginsLoaded() {
        try {
            pluginLoadFuture().join();
        } catch (CompletionException exception) {
            LOGGER.warning(() -> "Plugin loading failed; continuing without plugins: " + exception.getMessage());
        }
    }


    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
        if (applicationRuntime != null) {
            applicationRuntime.close();
        }
    }
}
