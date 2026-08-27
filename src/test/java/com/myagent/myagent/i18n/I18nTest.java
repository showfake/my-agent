package com.myagent.myagent.i18n;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class I18nTest {

    @Test
    void textReturnsLocalizedValue() {
        I18n i18n = new I18n(AppLanguage.EN_US);
        assertEquals("Projects", i18n.text("workspace.title"));
    }

    @Test
    void setLanguageSwitchesBundle() {
        I18n i18n = new I18n(AppLanguage.EN_US);
        assertEquals("Projects", i18n.text("workspace.title"));

        i18n.setLanguage(AppLanguage.ZH_CN);
        assertEquals("项目", i18n.text("workspace.title"));
    }

    @Test
    void setLanguageRejectsNull() {
        I18n i18n = new I18n(AppLanguage.EN_US);
        assertThrows(IllegalArgumentException.class, () -> i18n.setLanguage(null));
    }
}
