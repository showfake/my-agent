package com.myagent.myagent.config;

public enum UiTheme {
    SYSTEM,
    LIGHT,
    DARK;

    public static UiTheme fromName(String value) {
        for (UiTheme theme : values()) {
            if (theme.name().equals(value)) {
                return theme;
            }
        }
        return SYSTEM;
    }
}
