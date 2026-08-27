package com.myagent.myagent.i18n;

import java.util.Locale;

public enum AppLanguage {
    ZH_CN("zh-CN", Locale.forLanguageTag("zh-CN")),
    EN_US("en-US", Locale.forLanguageTag("en-US"));

    private final String label;
    private final Locale locale;

    AppLanguage(String label, Locale locale) {
        this.label = label;
        this.locale = locale;
    }

    public String label() {
        return label;
    }

    public Locale locale() {
        return locale;
    }

    public static AppLanguage fromName(String value) {
        for (AppLanguage language : values()) {
            if (language.name().equals(value)) {
                return language;
            }
        }
        return ZH_CN;
    }

    @Override
    public String toString() {
        return label;
    }
}
