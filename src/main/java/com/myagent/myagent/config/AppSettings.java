package com.myagent.myagent.config;

import com.myagent.myagent.i18n.AppLanguage;

public record AppSettings(
        String baseUrl,
        String apiKey,
        String modelName,
        AppLanguage language,
        UiTheme theme,
        JvmMemoryProfile jvmMemoryProfile,
        String uiFont,
        int maxContextTokens,
        int maxOutputTokens,
        int uiFontSize) {
    public static final int DEFAULT_MAX_CONTEXT_TOKENS = 128_000;
    public static final int DEFAULT_MAX_OUTPUT_TOKENS = 4_096;
    public static final String DEFAULT_UI_FONT = "Noto Sans SC";
    public static final int DEFAULT_UI_FONT_SIZE = 14;

    public AppSettings(
            String baseUrl,
            String apiKey,
            String modelName,
            AppLanguage language,
            UiTheme theme,
            JvmMemoryProfile jvmMemoryProfile) {
        this(baseUrl, apiKey, modelName, language, theme, jvmMemoryProfile,
                DEFAULT_UI_FONT, DEFAULT_MAX_CONTEXT_TOKENS, DEFAULT_MAX_OUTPUT_TOKENS, DEFAULT_UI_FONT_SIZE);
    }

    public AppSettings(
            String baseUrl,
            String apiKey,
            String modelName,
            AppLanguage language,
            UiTheme theme,
            JvmMemoryProfile jvmMemoryProfile,
            int maxContextTokens,
            int maxOutputTokens) {
        this(baseUrl, apiKey, modelName, language, theme, jvmMemoryProfile, DEFAULT_UI_FONT,
                maxContextTokens, maxOutputTokens, DEFAULT_UI_FONT_SIZE);
    }

    /** Compatibility constructor for settings files and callers created before font scaling existed. */
    public AppSettings(
            String baseUrl, String apiKey, String modelName, AppLanguage language, UiTheme theme,
            JvmMemoryProfile jvmMemoryProfile, String uiFont, int maxContextTokens, int maxOutputTokens) {
        this(baseUrl, apiKey, modelName, language, theme, jvmMemoryProfile, uiFont,
                maxContextTokens, maxOutputTokens, DEFAULT_UI_FONT_SIZE);
    }

    public AppSettings {
        uiFont = normalizeUiFont(uiFont);
        // Token 限制是可被用户编辑的文本字段，因此需在进入请求构造前
        // 对持久化的模型做保护，避免空值、零值或手改的非法值。
        maxContextTokens = positiveOrDefault(maxContextTokens, DEFAULT_MAX_CONTEXT_TOKENS);
        maxOutputTokens = positiveOrDefault(maxOutputTokens, DEFAULT_MAX_OUTPUT_TOKENS);
        uiFontSize = uiFontSize >= 12 && uiFontSize <= 18 ? uiFontSize : DEFAULT_UI_FONT_SIZE;
    }

    public AppSettings withBaseUrl(String value) {
        return copy(value, apiKey, modelName, language, theme, jvmMemoryProfile, uiFont);
    }

    public AppSettings withApiKey(String value) {
        return copy(baseUrl, value, modelName, language, theme, jvmMemoryProfile, uiFont);
    }

    public AppSettings withModelName(String value) {
        return copy(baseUrl, apiKey, value, language, theme, jvmMemoryProfile, uiFont);
    }

    public AppSettings withLanguage(AppLanguage value) {
        return copy(baseUrl, apiKey, modelName, value, theme, jvmMemoryProfile, uiFont);
    }

    public AppSettings withTheme(UiTheme value) {
        return copy(baseUrl, apiKey, modelName, language, value, jvmMemoryProfile, uiFont);
    }

    public AppSettings withJvmMemoryProfile(JvmMemoryProfile value) {
        return copy(baseUrl, apiKey, modelName, language, theme, value, uiFont);
    }

    public AppSettings withUiFont(String value) {
        return copy(baseUrl, apiKey, modelName, language, theme, jvmMemoryProfile, value);
    }

    public AppSettings withMaxContextTokens(int value) {
        return new AppSettings(baseUrl, apiKey, modelName, language, theme, jvmMemoryProfile, uiFont,
                value, maxOutputTokens, uiFontSize);
    }

    public AppSettings withMaxOutputTokens(int value) {
        return new AppSettings(baseUrl, apiKey, modelName, language, theme, jvmMemoryProfile, uiFont,
                maxContextTokens, value, uiFontSize);
    }

    public AppSettings withUiFontSize(int value) {
        return new AppSettings(baseUrl, apiKey, modelName, language, theme, jvmMemoryProfile, uiFont,
                maxContextTokens, maxOutputTokens, value);
    }

    private AppSettings copy(String baseUrl, String apiKey, String modelName, AppLanguage language,
                             UiTheme theme, JvmMemoryProfile memory, String font) {
        return new AppSettings(baseUrl, apiKey, modelName, language, theme, memory, font,
                maxContextTokens, maxOutputTokens, uiFontSize);
    }

    private static int positiveOrDefault(int value, int defaultValue) {
        return value > 0 ? value : defaultValue;
    }

    private static String normalizeUiFont(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            return DEFAULT_UI_FONT;
        }
        // 旧版本曾持久化固定的枚举值、JavaFX 平台的 "System" 别名，或较早
        // 内置的默认值。将不支持 CJK 的字体选择统一归入 Noto Sans SC，使升级后界面文字
        // 仍保持同一款支持 CJK 的比例字体。代码块通过 CSS 字体栈（.markdown-code-*）使用 JetBrains Mono，
        // 其中的中文注释会回退到 Noto Sans SC。
        return switch (trimmed) {
            case "System", "SYSTEM", "INTER", "JetBrains Mono", "Maple Mono Normal CN",
                    "JETBRAINS_SANS", "SEGOE_UI", "SF_PRO_TEXT", "PINGFANG_SC" ->
                    DEFAULT_UI_FONT;
            default -> trimmed;
        };
    }
}
