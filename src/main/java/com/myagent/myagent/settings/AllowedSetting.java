package com.myagent.myagent.settings;

import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.config.JvmMemoryProfile;
import com.myagent.myagent.config.UiTheme;
import com.myagent.myagent.i18n.AppLanguage;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

// 这个枚举是设置助手的安全边界：模型只能修改这里列出的键，并且每个值都必须先归一化。
public enum AllowedSetting {
    BASE_URL("baseUrl", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return settings.baseUrl();
        }

        @Override
        String normalize(String value) {
            String trimmed = requireText(value);
            try {
                // baseUrl 必须是可请求的 HTTP(S) 根地址，避免把文件路径或任意 schema 写进配置。
                URI uri = new URI(trimmed);
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
                if (!("http".equals(scheme) || "https".equals(scheme)) || uri.getHost() == null) {
                    throw new IllegalArgumentException("settingsAssistant.errorInvalidValue");
                }
            } catch (URISyntaxException exception) {
                throw new IllegalArgumentException("settingsAssistant.errorInvalidValue", exception);
            }
            return trimmed;
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withBaseUrl(normalizedValue);
        }
    },
    API_KEY("apiKey", true, false) {
        @Override
        String currentValue(AppSettings settings) {
            return settings.apiKey();
        }

        @Override
        String normalize(String value) {
            return requireText(value);
        }

        @Override
        String displayValue(String value) {
            if (value == null || value.isBlank()) {
                return "";
            }
            // API Key 只在审阅卡片里露出末尾几位，方便用户确认但不把完整密钥写到界面日志里。
            int visible = Math.min(4, value.length());
            return "****" + value.substring(value.length() - visible);
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withApiKey(normalizedValue);
        }
    },
    MODEL_NAME("modelName", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return settings.modelName();
        }

        @Override
        String normalize(String value) {
            return requireText(value);
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withModelName(normalizedValue);
        }
    },
    LANGUAGE("language", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return settings.language().name();
        }

        @Override
        String normalize(String value) {
            String normalized = requireText(value).toLowerCase(Locale.ROOT).replace('-', '_');
            // 用户和模型可能混用中文、英文、缩写，归一化到枚举名后再进入 AppSettings。
            if (normalized.equals("zh_cn") || normalized.equals("zh") || normalized.contains("中文")
                    || normalized.contains("chinese")) {
                return AppLanguage.ZH_CN.name();
            }
            if (normalized.equals("en_us") || normalized.equals("en") || normalized.contains("english")
                    || normalized.contains("英文")) {
                return AppLanguage.EN_US.name();
            }
            throw new IllegalArgumentException("settingsAssistant.errorInvalidValue");
        }

        @Override
        String displayValue(String value) {
            return AppLanguage.fromName(value).label();
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withLanguage(AppLanguage.fromName(normalizedValue));
        }
    },
    THEME("theme", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return settings.theme().name();
        }

        @Override
        String normalize(String value) {
            String normalized = requireText(value).toLowerCase(Locale.ROOT);
            // 主题词兼容自然语言表达，最终仍只落到 SYSTEM/LIGHT/DARK 三个稳定值。
            if (normalized.equals("system") || normalized.contains("系统") || normalized.contains("auto")) {
                return UiTheme.SYSTEM.name();
            }
            if (normalized.equals("light") || normalized.contains("浅") || normalized.contains("亮")) {
                return UiTheme.LIGHT.name();
            }
            if (normalized.equals("dark") || normalized.contains("深") || normalized.contains("暗")) {
                return UiTheme.DARK.name();
            }
            throw new IllegalArgumentException("settingsAssistant.errorInvalidValue");
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withTheme(UiTheme.fromName(normalizedValue));
        }
    },
    UI_FONT("uiFont", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return settings.uiFont();
        }

        @Override
        String normalize(String value) {
            return requireText(value);
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withUiFont(normalizedValue);
        }
    },
    UI_FONT_SIZE("uiFontSize", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return Integer.toString(settings.uiFontSize());
        }

        @Override
        String normalize(String value) {
            int fontSize = parsePositiveInteger(value);
            // 设置页当前只向用户提供 13-18px；工具沿用同一范围，避免 AI 写入界面无法回显的值。
            if (fontSize < 13 || fontSize > 18) {
                throw new IllegalArgumentException("settingsAssistant.errorInvalidValue");
            }
            return Integer.toString(fontSize);
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withUiFontSize(Integer.parseInt(normalizedValue));
        }
    },
    JVM_MEMORY_PROFILE("jvmMemoryProfile", false, true) {
        @Override
        String currentValue(AppSettings settings) {
            return settings.jvmMemoryProfile().name();
        }

        @Override
        String normalize(String value) {
            String normalized = requireText(value).toLowerCase(Locale.ROOT);
            // JVM 内存设置会影响启动参数，所以只能选择预设档位，并在提案里提示需要重启。
            if (normalized.equals("small") || normalized.contains("256") || normalized.contains("128")
                    || normalized.contains("小")
                    || normalized.contains("低")) {
                return JvmMemoryProfile.SMALL.name();
            }
            if (normalized.equals("medium") || normalized.equals("standard") || normalized.equals("balanced")
                    || normalized.equals("normal") || normalized.equals("default") || normalized.contains("512")
                    || normalized.contains("中") || normalized.contains("标准") || normalized.contains("均衡")
                    || normalized.contains("平衡") || normalized.contains("默认")) {
                return JvmMemoryProfile.MEDIUM.name();
            }
            if (normalized.equals("unlimited") || normalized.contains("不限") || normalized.contains("豪")
                    || normalized.contains("最大")) {
                return JvmMemoryProfile.UNLIMITED.name();
            }
            if (normalized.equals("large") || normalized.equals("performance") || normalized.contains("1g")
                    || normalized.contains("1024") || normalized.contains("2g") || normalized.contains("2048")
                    || normalized.contains("高性能") || normalized.contains("高") || normalized.contains("大")) {
                return JvmMemoryProfile.LARGE.name();
            }
            throw new IllegalArgumentException("settingsAssistant.errorInvalidValue");
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withJvmMemoryProfile(JvmMemoryProfile.fromName(normalizedValue));
        }
    },
    MAX_CONTEXT_TOKENS("maxContextTokens", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return Integer.toString(settings.maxContextTokens());
        }

        @Override
        String normalize(String value) {
            return normalizePositiveInteger(value);
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withMaxContextTokens(Integer.parseInt(normalizedValue));
        }
    },
    MAX_OUTPUT_TOKENS("maxOutputTokens", false, false) {
        @Override
        String currentValue(AppSettings settings) {
            return Integer.toString(settings.maxOutputTokens());
        }

        @Override
        String normalize(String value) {
            return normalizePositiveInteger(value);
        }

        @Override
        AppSettings applyNormalized(AppSettings settings, String normalizedValue) {
            return settings.withMaxOutputTokens(Integer.parseInt(normalizedValue));
        }
    };

    private final String key;
    private final boolean sensitive;
    private final boolean requiresRestart;

    AllowedSetting(String key, boolean sensitive, boolean requiresRestart) {
        this.key = key;
        this.sensitive = sensitive;
        this.requiresRestart = requiresRestart;
    }

    public String key() {
        return key;
    }

    public boolean sensitive() {
        return sensitive;
    }

    public boolean requiresRestart() {
        return requiresRestart;
    }

    public SettingChange change(AppSettings settings, String proposedValue) {
        String normalizedValue = normalize(proposedValue);
        String currentValue = currentValue(settings);
        // SettingChange 同时保留真实值和展示值，让 UI 可以脱敏显示但应用时仍使用真实配置。
        return new SettingChange(
                key,
                currentValue,
                normalizedValue,
                displayValue(currentValue),
                displayValue(normalizedValue),
                requiresRestart,
                sensitive);
    }

    public String currentDisplayValue(AppSettings settings) {
        // 只读设置工具必须使用与提案卡片相同的脱敏/标签规则，
        // 尤其是针对 API Key 这类敏感值。
        return displayValue(currentValue(settings));
    }

    public AppSettings apply(AppSettings settings, String proposedValue) {
        return applyNormalized(settings, normalize(proposedValue));
    }

    String displayValue(String value) {
        return value == null ? "" : value;
    }

    abstract String currentValue(AppSettings settings);

    abstract String normalize(String value);

    abstract AppSettings applyNormalized(AppSettings settings, String normalizedValue);

    public static AllowedSetting fromKey(String key) {
        for (AllowedSetting setting : values()) {
            if (setting.key.equals(key)) {
                return setting;
            }
        }
        throw new IllegalArgumentException("settingsAssistant.errorUnsupportedSetting");
    }

    public static AllowedSetting fromKey(Key key) {
        return switch (key) {
            case BASE_URL -> BASE_URL;
            case API_KEY -> API_KEY;
            case MODEL_NAME -> MODEL_NAME;
            case LANGUAGE -> LANGUAGE;
            case THEME -> THEME;
            case UI_FONT -> UI_FONT;
            case UI_FONT_SIZE -> UI_FONT_SIZE;
            case JVM_MEMORY_PROFILE -> JVM_MEMORY_PROFILE;
            case MAX_CONTEXT_TOKENS -> MAX_CONTEXT_TOKENS;
            case MAX_OUTPUT_TOKENS -> MAX_OUTPUT_TOKENS;
        };
    }

    public enum Key {
        BASE_URL,
        API_KEY,
        MODEL_NAME,
        LANGUAGE,
        THEME,
        UI_FONT,
        UI_FONT_SIZE,
        JVM_MEMORY_PROFILE,
        MAX_CONTEXT_TOKENS,
        MAX_OUTPUT_TOKENS
    }

    private static String requireText(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("settingsAssistant.errorInvalidValue");
        }
        return trimmed;
    }

    private static String normalizePositiveInteger(String value) {
        return Integer.toString(parsePositiveInteger(value));
    }

    private static int parsePositiveInteger(String value) {
        String trimmed = requireText(value).replace("_", "").replace(",", "");
        try {
            int parsed = Integer.parseInt(trimmed);
            if (parsed <= 0) {
                throw new IllegalArgumentException("settingsAssistant.errorInvalidValue");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("settingsAssistant.errorInvalidValue", exception);
        }
    }
}
