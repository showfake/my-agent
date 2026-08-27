package com.myagent.myagent.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Handler;
import java.util.logging.LogManager;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LoggingConfigTest {
    @TempDir
    Path tempDir;

    @AfterEach
    void resetLogging() {
        // Windows 在处理器关闭前会一直锁定 FileHandler 的目标文件。
        // 在 @TempDir 清理之前重置，以便临时日志目录能够被删除。
        LogManager.getLogManager().reset();
    }

    @Test
    void writesLogFileToConfiguredDirectory() throws IOException {
        Path logDirectory = tempDir.resolve("resource").resolve("logs");
        LoggingConfig.configure(logDirectory);

        Logger.getLogger(LoggingConfigTest.class.getName()).info("test log message");
        for (Handler handler : Logger.getLogger("").getHandlers()) {
            handler.flush();
        }

        boolean logCreated;
        try (var files = Files.list(logDirectory)) {
            logCreated = files.anyMatch(path -> path.getFileName().toString().matches("my-agent-\\d+\\.log"));
        }

        assertTrue(logCreated);
    }
}
