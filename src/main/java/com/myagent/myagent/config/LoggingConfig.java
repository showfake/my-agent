package com.myagent.myagent.config;

import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.FileHandler;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

public final class LoggingConfig {
    private static final int LOG_FILE_LIMIT_BYTES = 5 * 1024 * 1024;
    private static final int LOG_FILE_COUNT = 5;

    private LoggingConfig() {
    }

    public static void configure() {
        configure(AppPaths.logDirectory());
    }

    static void configure(Path logDirectory) {
        try {
            Files.createDirectories(logDirectory);
            LogManager.getLogManager().reset();

            // 控制台按日志等级分流着色：INFO 及更轻量级别走 stdout（IDEA 默认黑色），
            // WARNING 及以上走 stderr（IDEA 默认红色），避免所有日志都被当成错误显示为红色。
            Formatter fileFormatter = new AppLogFormatter(false);
            Logger root = Logger.getLogger("");
            root.setLevel(Level.INFO);
            root.addHandler(new ColoredConsoleHandler());
            root.addHandler(fileHandler(logDirectory, fileFormatter));

            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) ->
                    Logger.getLogger(LoggingConfig.class.getName())
                            .log(Level.SEVERE, "Uncaught exception in " + thread.getName(), throwable));
        } catch (IOException exception) {
            Logger.getLogger(LoggingConfig.class.getName())
                    .log(Level.SEVERE, "Unable to initialize file logging in " + logDirectory, exception);
        }
    }

    /**
     * 按日志等级把输出分流到 stdout / stderr 并注入 ANSI 颜色的控制台 Handler。
     * 这样在 IDEA 控制台里：INFO 显示为常规颜色、WARNING 黄色、SEVERE 红色，而不是全部红色。
     * 当运行环境不支持 ANSI（如某些纯文本终端）时自动降级为无色输出。
     */
    private static final class ColoredConsoleHandler extends Handler {
        // 经 stderr 输出的级别下限：WARNING 及更严重走 stderr（IDEA 默认红色），其余走 stdout。
        private static final Level STDERR_THRESHOLD = Level.WARNING;

        private final Formatter formatter = new AppLogFormatter(true);
        private final boolean ansiEnabled = supportsAnsi();

        @Override
        public void publish(LogRecord record) {
            if (!isLoggable(record)) {
                return;
            }
            PrintStream stream = record.getLevel().intValue() >= STDERR_THRESHOLD.intValue()
                    ? System.err
                    : System.out;
            stream.print(formatter.format(record));
        }

        @Override
        public void flush() {
            System.out.flush();
            System.err.flush();
        }

        @Override
        public void close() {
            flush();
        }

        private boolean supportsAnsi() {
            // IDEA 运行配置默认解析 ANSI 转义序列；只有明确非 TTY 且非 IDEA 时才降级。
            // 保守策略：仅当 stdout 是字符终端且未被标记为不支持时才启用。
            try {
                String term = System.getenv("TERM");
                String noColor = System.getenv("NO_COLOR");
                if (noColor != null && !noColor.isEmpty()) {
                    return false;
                }
                if (term != null && term.contains("dumb")) {
                    return false;
                }
                return System.console() != null || Boolean.getBoolean("idea.active");
            } catch (SecurityException ignore) {
                return false;
            }
        }
    }

    private static Handler fileHandler(Path logDirectory, Formatter formatter) throws IOException {
        Path pattern = logDirectory.resolve("my-agent-%g.log");
        FileHandler handler = new FileHandler(pattern.toString(), LOG_FILE_LIMIT_BYTES, LOG_FILE_COUNT, true);
        handler.setLevel(Level.INFO);
        handler.setFormatter(formatter);
        return handler;
    }

    private static final class AppLogFormatter extends Formatter {
        private static final DateTimeFormatter DATE_TIME_FORMATTER =
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
                        .withZone(ZoneId.systemDefault());

        // ANSI 转义序列（仅在控制台着色时注入，日志文件保持纯文本）。
        private static final String RESET = "\u001B[0m";
        private static final String GREEN = "\u001B[32m";   // INFO / CONFIG：常规信息用绿色突出
        private static final String YELLOW = "\u001B[33m";  // WARNING：黄色
        private static final String RED = "\u001B[31m";    // SEVERE：红色
        private static final String GRAY = "\u001B[90m";   // 时间戳等辅助信息用灰色

        private final boolean color;

        AppLogFormatter(boolean color) {
            this.color = color;
        }

        @Override
        public String format(LogRecord record) {
            StringBuilder builder = new StringBuilder();
            String levelName = record.getLevel().getName();
            String levelColor = colorForLevel(record.getLevel());

            // 时间戳
            if (color) {
                builder.append(GRAY);
            }
            builder.append(DATE_TIME_FORMATTER.format(record.getInstant()));
            if (color) {
                builder.append(RESET);
            }

            builder.append(' ');

            // 日志等级（着色）
            if (color) {
                builder.append(levelColor);
            }
            builder.append(levelName);
            if (color) {
                builder.append(RESET);
            }

            builder.append(' ')
                    .append(record.getLoggerName())
                    .append(" - ")
                    .append(formatMessage(record))
                    .append(System.lineSeparator());

            Throwable thrown = record.getThrown();
            if (thrown != null) {
                StringWriter stackTrace = new StringWriter();
                thrown.printStackTrace(new PrintWriter(stackTrace));
                builder.append(stackTrace);
            }
            return builder.toString();
        }

        private String colorForLevel(Level level) {
            if (!color) {
                return "";
            }
            int value = level.intValue();
            if (value >= Level.SEVERE.intValue()) {
                return RED;
            }
            if (value >= Level.WARNING.intValue()) {
                return YELLOW;
            }
            // INFO / CONFIG / FINE 等常规及更低级别
            return GREEN;
        }
    }
}
