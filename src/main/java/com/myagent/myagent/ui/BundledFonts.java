package com.myagent.myagent.ui;

import com.myagent.myagent.config.AppPaths;
import com.myagent.myagent.config.AppSettings;
import javafx.scene.text.Font;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Stream;

public final class BundledFonts {
    private static final Logger LOGGER = Logger.getLogger(BundledFonts.class.getName());
    // Noto Sans SC（思源黑体）是比例 UI/正文字体，打包为 Regular + Bold，使整个界面与
    // 聊天正文使用同一套一致的比例字体族。JetBrains Mono 是代码块的等宽字体（见 app.css
    // 中的 .markdown-code-* 规则）。JetBrains Mono 没有 CJK 字形，因此代码内联的中文注释
    // 会通过 CSS 字体栈回退到 Noto Sans SC，而不是引入 Sarasa Mono SC 这类较重的 CJK 等宽字体（约 48MB）。
    private static final List<String> UI_FONT_RESOURCES = List.of(
            "/com/myagent/myagent/fonts/NotoSansSC-Regular.otf",
            "/com/myagent/myagent/fonts/NotoSansSC-Bold.otf",
            "/com/myagent/myagent/fonts/JetBrainsMono-Regular.ttf",
            "/com/myagent/myagent/fonts/JetBrainsMono-Bold.ttf");
    private static final List<String> FONT_EXTENSIONS = List.of(".ttf", ".otf");
    private static final List<String> AVAILABLE_FAMILIES = new ArrayList<>();
    private static boolean loaded;

    private BundledFonts() {
    }

    public static synchronized void load() {
        if (loaded) {
            return;
        }
        Set<String> families = new LinkedHashSet<>();
        for (String resource : UI_FONT_RESOURCES) {
            addFamily(families, loadResourceFont(resource));
        }
        loadFontPackage(families);
        AVAILABLE_FAMILIES.clear();
        AVAILABLE_FAMILIES.add(AppSettings.DEFAULT_UI_FONT);
        families.stream()
                .filter(font -> !font.equals(AppSettings.DEFAULT_UI_FONT))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .forEach(AVAILABLE_FAMILIES::add);
        loaded = true;
    }

    static synchronized List<String> availableFamilies() {
        load();
        return List.copyOf(AVAILABLE_FAMILIES);
    }

    private static Font loadResourceFont(String resource) {
        try (InputStream input = BundledFonts.class.getResourceAsStream(resource)) {
            if (input == null) {
                LOGGER.warning(() -> "Bundled font missing: " + resource);
                return null;
            }
            Font font = Font.loadFont(input, 13);
            if (font == null) {
                LOGGER.warning(() -> "Unable to load bundled font: " + resource);
            }
            return font;
        } catch (RuntimeException | java.io.IOException exception) {
            LOGGER.warning(() -> "Unable to load bundled font " + resource + ": " + exception.getMessage());
            return null;
        }
    }

    private static void loadFontPackage(Set<String> families) {
        Path fontsDirectory = AppPaths.fontsDirectory();
        try {
            Files.createDirectories(fontsDirectory);
        } catch (IOException exception) {
            LOGGER.warning(() -> "Unable to create font package directory " + fontsDirectory + ": "
                    + exception.getMessage());
            return;
        }

        // 运行时字体包被刻意设为唯一可选字体来源；不使用 Font.getFamilies()，可避免
        // 平台安装的字体混入设置界面。
        try (Stream<Path> paths = Files.walk(fontsDirectory)) {
            paths.filter(Files::isRegularFile)
                    .filter(BundledFonts::isSupportedFontFile)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                    .forEach(path -> addFamily(families, loadPackageFont(path)));
        } catch (IOException exception) {
            LOGGER.warning(() -> "Unable to read font package directory " + fontsDirectory + ": "
                    + exception.getMessage());
        }
    }

    private static Font loadPackageFont(Path path) {
        try (InputStream input = Files.newInputStream(path)) {
            Font font = Font.loadFont(input, 13);
            if (font == null) {
                LOGGER.warning(() -> "Unable to load font package file: " + path);
            }
            return font;
        } catch (RuntimeException | IOException exception) {
            LOGGER.warning(() -> "Unable to load font package file " + path + ": " + exception.getMessage());
            return null;
        }
    }

    private static boolean isSupportedFontFile(Path path) {
        String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return FONT_EXTENSIONS.stream().anyMatch(fileName::endsWith);
    }

    private static void addFamily(Set<String> families, Font font) {
        if (font != null && font.getFamily() != null && !font.getFamily().isBlank()) {
            families.add(font.getFamily());
        }
    }
}
