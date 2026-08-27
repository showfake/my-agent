package com.myagent.myagent.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AppPathsTest {
    @TempDir
    Path tempDir;

    @Test
    void appDirectoryCanBeConfiguredForPackagedLaunchers() {
        String previousValue = System.getProperty("myagent.app.dir");
        try {
            System.setProperty("myagent.app.dir", tempDir.toString());

            assertEquals(tempDir.toAbsolutePath().normalize(), AppPaths.appDirectory());
            assertEquals(tempDir.resolve("my-agent.properties").toAbsolutePath().normalize(), AppPaths.settingsFile());
            assertEquals(tempDir.resolve("fonts").toAbsolutePath().normalize(), AppPaths.fontsDirectory());
        } finally {
            if (previousValue == null) {
                System.clearProperty("myagent.app.dir");
            } else {
                System.setProperty("myagent.app.dir", previousValue);
            }
        }
    }
}
