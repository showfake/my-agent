package com.myagent.myagent;

import com.myagent.myagent.app.MyAgentApplication;
import com.myagent.myagent.config.LoggingConfig;
import javafx.application.Application;

import java.util.logging.Logger;

public class Launcher {
    private static final Logger LOGGER = Logger.getLogger(Launcher.class.getName());

    static void main(String[] args) {
        // 为内置字体禁用 LCD 亚像素渲染。JavaFX 的 LCD 路径对系统安装字体效果良好，
        // 但对通过 Font.loadFont 加载的字体（如我们内置的 Noto Sans SC），在 Windows 上
        // 容易出现彩色边缘和模糊。灰度抗锯齿能为这些自定义字体提供更一致、更干净的显示效果。
        System.setProperty("prism.lcdtext", "false");
        LoggingConfig.configure();
        LOGGER.info("Starting My Agent");
        Application.launch(MyAgentApplication.class, args);
    }
}
