package com.myagent.myagent.ui;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Font;
import javafx.scene.text.FontSmoothingType;
import javafx.scene.text.Text;

import java.io.ByteArrayInputStream;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class EmojiImageNode extends StackPane {
    private static final double DISPLAY_SIZE = 16.0;
    private static final double FALLBACK_FONT_SIZE = 15.0;
    private static final int MAX_CACHE_SIZE = 256;
    private static final Map<String, Image> IMAGE_CACHE = new LinkedHashMap<>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > MAX_CACHE_SIZE;
        }
    };

    private final String text;

    EmojiImageNode(String text) {
        this.text = text;
        getStyleClass().add(StyleClasses.MARKDOWN_EMOJI);
        setAlignment(Pos.CENTER);
        setMinSize(DISPLAY_SIZE, DISPLAY_SIZE);
        setPrefSize(DISPLAY_SIZE, DISPLAY_SIZE);
        setMaxSize(DISPLAY_SIZE, DISPLAY_SIZE);
        setMouseTransparent(true);

        getChildren().add(graphicFor(text));
    }

    String text() {
        return text;
    }

    @Override
    public double getBaselineOffset() {
        // TextFlow 按基线对齐内嵌节点。默认的 StackPane 基线是它的完整高度，
        // 这会把 emoji 底部钉在文字基线上，使其看起来偏高。
        return DISPLAY_SIZE * 0.78;
    }

    static String resourceName(String emoji) {
        StringBuilder name = new StringBuilder("emoji_u");
        emoji.codePoints()
                // Noto 的文件名省略了文字/表情变体选择符，但保留 ZWJ 与肤色修饰符，
                // 因此等价的 Unicode 呈现形式共用一份资源。
                .filter(codePoint -> codePoint != 0xfe0e && codePoint != 0xfe0f)
                .forEach(codePoint -> {
                    if (name.length() > "emoji_u".length()) {
                        name.append('_');
                    }
                    name.append(String.format(Locale.ROOT, "%04x", codePoint));
                });
        return name.append(".png").toString();
    }

    static boolean hasBundledImage(String emoji) {
        return EmojiAssetStore.contains(resourceName(emoji));
    }

    /**
     * 批量预热一条 Markdown 消息使用到的 Emoji。资源库使用 ZIP 中央目录
     * 按名称随机读取，因此缓存未命中不会再从归档头部顺序扫描。
     */
    static void preload(Collection<String> emojis) {
        if (emojis == null || emojis.isEmpty()) {
            return;
        }
        Set<String> missing = new java.util.LinkedHashSet<>();
        synchronized (IMAGE_CACHE) {
            for (String emoji : emojis) {
                String name = resourceName(emoji);
                if (!IMAGE_CACHE.containsKey(name) && EmojiAssetStore.contains(name)) {
                    missing.add(name);
                }
            }
        }
        if (missing.isEmpty()) {
            return;
        }

        Map<String, Image> loaded = new LinkedHashMap<>();
        for (String name : missing) {
            byte[] bytes = EmojiAssetStore.read(name);
            if (bytes != null) {
                loaded.put(name, new Image(new ByteArrayInputStream(bytes)));
            }
        }
        synchronized (IMAGE_CACHE) {
            IMAGE_CACHE.putAll(loaded);
        }
    }

    private static Node graphicFor(String emoji) {
        Image image = imageFor(emoji);
        if (image != null) {
            ImageView imageView = new ImageView(image);
            imageView.getStyleClass().add(StyleClasses.MARKDOWN_EMOJI_IMAGE);
            imageView.setFitWidth(DISPLAY_SIZE);
            imageView.setFitHeight(DISPLAY_SIZE);
            imageView.setPreserveRatio(true);
            imageView.setSmooth(true);
            return imageView;
        }

        // 打包的 Noto 集合覆盖标准 Unicode emoji。为可能在资源集升级前出现的新序列
        // 保留一个可见的文字回退。
        Text fallback = new Text(emoji);
        fallback.getStyleClass().add(StyleClasses.MARKDOWN_EMOJI_FALLBACK);
        fallback.setFont(Font.font(Font.getDefault().getFamily(), FALLBACK_FONT_SIZE));
        fallback.setFontSmoothingType(FontSmoothingType.GRAY);
        return fallback;
    }

    private static Image imageFor(String emoji) {
        String resourceName = resourceName(emoji);
        synchronized (IMAGE_CACHE) {
            Image cached = IMAGE_CACHE.get(resourceName);
            if (cached != null) {
                return cached;
            }
            Image loaded = loadImage(resourceName);
            if (loaded != null) {
                IMAGE_CACHE.put(resourceName, loaded);
            }
            return loaded;
        }
    }

    private static Image loadImage(String resourceName) {
        byte[] bytes = EmojiAssetStore.read(resourceName);
        return bytes == null ? null : new Image(new ByteArrayInputStream(bytes));
    }
}
