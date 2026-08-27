package com.myagent.myagent.config;

import com.myagent.myagent.i18n.AppLanguage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigStoreTest {
    @TempDir
    Path tempDir;

    @Test
    void savesAndLoadsSettingsFromFile() {
        Path settingsFile = tempDir.resolve("my-agent.properties");
        ConfigStore configStore = new ConfigStore(settingsFile);
        AppSettings settings = new AppSettings(
                "https://example.com/v1",
                "test-key",
                "test-model",
                AppLanguage.EN_US,
                UiTheme.DARK,
                JvmMemoryProfile.LARGE,
                AppSettings.DEFAULT_UI_FONT,
                64_000,
                2_048);

        configStore.save(settings);

        assertTrue(Files.isRegularFile(settingsFile));
        assertEquals(settings, new ConfigStore(settingsFile).load());
    }

    @Test
    void usesDefaultsWhenSettingsFileDoesNotExist() {
        AppSettings settings = new ConfigStore(tempDir.resolve("missing.properties")).load();

        assertEquals("https://api.openai.com/v1", settings.baseUrl());
        assertEquals("", settings.apiKey());
        assertEquals("", settings.modelName());
        assertEquals(AppLanguage.ZH_CN, settings.language());
        assertEquals(UiTheme.SYSTEM, settings.theme());
        assertEquals(JvmMemoryProfile.UNLIMITED, settings.jvmMemoryProfile());
        assertEquals(AppSettings.DEFAULT_UI_FONT, settings.uiFont());
        assertEquals(AppSettings.DEFAULT_MAX_CONTEXT_TOKENS, settings.maxContextTokens());
        assertEquals(AppSettings.DEFAULT_MAX_OUTPUT_TOKENS, settings.maxOutputTokens());
    }

    @Test
    void migratesLegacyFontEnumNamesToBundledDefault() throws Exception {
        Path settingsFile = tempDir.resolve("legacy-font.properties");
        Files.writeString(settingsFile, """
                baseUrl=https://api.openai.com/v1
                apiKey=
                modelName=
                language=ZH_CN
                theme=SYSTEM
                jvmMemoryProfile=UNLIMITED
                uiFont=JETBRAINS_SANS
                """);

        AppSettings settings = new ConfigStore(settingsFile).load();

        assertEquals(AppSettings.DEFAULT_UI_FONT, settings.uiFont());
    }

    @Test
    void foldsNonCjkUiFontChoicesToNotoSansSC() throws Exception {
        Path settingsFile = tempDir.resolve("legacy-jetbrains-font.properties");
        Files.writeString(settingsFile, "uiFont=JetBrains Mono\n");

        AppSettings settings = new ConfigStore(settingsFile).load();

        assertEquals(AppSettings.DEFAULT_UI_FONT, settings.uiFont());

        Files.writeString(settingsFile, "uiFont=Maple Mono Normal CN\n");
        assertEquals(AppSettings.DEFAULT_UI_FONT, new ConfigStore(settingsFile).load().uiFont());
    }
}
