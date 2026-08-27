package com.myagent.myagent.llm.tools;

import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 受限的项目验证工具。
 *
 * <p>这里刻意不用 {@code sh -c}，模型只能选择固定动作和经过校验的单个参数，因而无法
 * 使用管道、重定向、命令连接符或任意 Maven 插件扩展执行范围。
 */
public final class ProjectCheckTools implements AutoCloseable {
    private static final int MAX_OUTPUT_CHARS = 100_000;
    private static final Duration TIMEOUT = Duration.ofMinutes(5);
    private final Path projectRoot;
    // 模型可能并行发起多个工具调用；停止聊天时必须终止本轮仍在运行的全部检查。
    private final Set<Process> runningProcesses = ConcurrentHashMap.newKeySet();

    public ProjectCheckTools(Path projectRoot) {
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
    }

    public String instructions() {
        return """
                当前项目允许执行受限的 Maven 构建/测试和 Git 只读检查。
                需要验证代码时调用 run_project_check；不要尝试拼接 shell 命令。
                """;
    }

    @Tool(name = "run_project_check", strict = true, description = """
            在当前项目内执行受限验证。action 仅允许：maven_compile、maven_test、
            maven_package、git_status、git_diff、git_log、git_show。
            Maven test 的 target 可传测试类名；git_diff 可传项目相对路径；git_log 可传 1-50；
            git_show 可传安全的提交引用。工具不经过 shell，不能执行任意命令。
            """)
    public String runProjectCheck(
            @ToolParam(name = "action", description = "固定检查动作。") Action action,
            @ToolParam(name = "target", description = "动作的可选受限参数。", required = false)
            String target) {
        CommandSpec spec;
        try {
            spec = buildCommand(action, target);
        } catch (IllegalArgumentException exception) {
            return "Error: " + exception.getMessage();
        }

        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(spec.command());
            builder.directory(projectRoot.toFile());
            builder.redirectErrorStream(true);
            configureMinimalEnvironment(builder.environment());
            process = builder.start();
            runningProcesses.add(process);

            Process activeProcess = process;
            try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
                Future<String> output = executor.submit(() -> readOutput(activeProcess));
                boolean completed = process.waitFor(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
                if (!completed) {
                    terminate(process);
                    return "Error: 项目检查超时（" + TIMEOUT.toMinutes() + " 分钟）";
                }
                String text = getOutput(output);
                return "action=" + spec.action() + ", exitCode=" + process.exitValue()
                        + "\n" + (text.isBlank() ? "(no output)" : text);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            if (process != null) {
                terminate(process);
            }
            return "Error: 项目检查已取消";
        } catch (IOException exception) {
            return "Error: 无法启动项目检查：" + exception.getMessage();
        } finally {
            if (process != null) {
                runningProcesses.remove(process);
            }
        }
    }

    /** 直接进入工具 JSON Schema 的稳定动作枚举，避免模型提交任意命令名。 */
    @SuppressWarnings("java:S115") // 工具 schema 必须保持既定的小写 snake_case 枚举值。
    public enum Action {
        maven_compile,
        maven_test,
        maven_package,
        git_status,
        git_diff,
        git_log,
        git_show
    }

    CommandSpec buildCommand(String rawAction, String rawTarget) {
        String normalized = rawAction == null ? "" : rawAction.trim().toLowerCase(Locale.ROOT);
        for (Action action : Action.values()) {
            if (action.name().equals(normalized)) {
                return buildCommand(action, rawTarget);
            }
        }
        throw new IllegalArgumentException("不支持的检查动作：" + rawAction);
    }

    CommandSpec buildCommand(Action requestedAction, String rawTarget) {
        if (requestedAction == null) {
            throw new IllegalArgumentException("检查动作不能为空");
        }
        String action = requestedAction.name();
        String target = rawTarget == null ? "" : rawTarget.trim();
        List<String> command = new ArrayList<>();
        switch (action) {
            case "maven_compile" -> {
                requireEmptyTarget(action, target);
                requireFile("pom.xml", "当前项目不是 Maven 项目");
                command.add(resolveExecutable("mvn"));
                command.add("compile");
            }
            case "maven_test" -> {
                requireFile("pom.xml", "当前项目不是 Maven 项目");
                command.add(resolveExecutable("mvn"));
                if (!target.isEmpty()) {
                    if (!target.matches("[A-Za-z_$][A-Za-z0-9_.$]*(#[A-Za-z_$][A-Za-z0-9_$]*)?")) {
                        throw new IllegalArgumentException("测试目标格式无效");
                    }
                    command.add("-Dtest=" + target);
                }
                command.add("test");
            }
            case "maven_package" -> {
                requireEmptyTarget(action, target);
                requireFile("pom.xml", "当前项目不是 Maven 项目");
                command.add(resolveExecutable("mvn"));
                command.add("package");
            }
            case "git_status" -> {
                requireEmptyTarget(action, target);
                requireGitProject();
                command.add(resolveExecutable("git"));
                addSafeGitPrefix(command);
                command.addAll(List.of("status", "--short"));
            }
            case "git_diff" -> {
                requireGitProject();
                command.add(resolveExecutable("git"));
                addSafeGitPrefix(command);
                command.addAll(List.of("diff", "--no-ext-diff", "--no-textconv"));
                if (!target.isEmpty()) {
                    command.add("--");
                    command.add(validateRelativePath(target));
                }
            }
            case "git_log" -> {
                requireGitProject();
                int count = target.isEmpty() ? 10 : parseLogCount(target);
                command.add(resolveExecutable("git"));
                addSafeGitPrefix(command);
                command.addAll(List.of("log", "-" + count, "--oneline", "--decorate"));
            }
            case "git_show" -> {
                requireGitProject();
                String ref = target.isEmpty() ? "HEAD" : target;
                if (!ref.matches("[A-Za-z0-9][A-Za-z0-9._/@{}~^+\\-]{0,99}")) {
                    throw new IllegalArgumentException("Git 引用格式无效");
                }
                command.add(resolveExecutable("git"));
                addSafeGitPrefix(command);
                command.addAll(List.of(
                        "show", "--no-ext-diff", "--no-textconv", "--stat", "--oneline", ref));
            }
            default -> throw new IllegalArgumentException("不支持的检查动作");
        }
        return new CommandSpec(action, List.copyOf(command));
    }

    @Override
    public void close() {
        for (Process process : List.copyOf(runningProcesses)) {
            if (runningProcesses.remove(process)) {
                terminate(process);
            }
        }
    }

    private static void addSafeGitPrefix(List<String> command) {
        // 仓库本地配置可以声明 fsmonitor 钩子；项目检查是只读能力，不应借此启动额外进程。
        command.addAll(List.of("-c", "core.fsmonitor=false"));
    }

    private void requireGitProject() {
        requireFile(".git", "当前项目不是 Git 工作区");
    }

    private void requireFile(String relativePath, String message) {
        if (!Files.exists(projectRoot.resolve(relativePath))) {
            throw new IllegalArgumentException(message);
        }
    }

    private static void requireEmptyTarget(String action, String target) {
        if (!target.isEmpty()) {
            throw new IllegalArgumentException(action + " 不接受 target 参数");
        }
    }

    private String validateRelativePath(String target) {
        final Path supplied;
        try {
            supplied = Path.of(target);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Git 路径格式无效", exception);
        }
        if (supplied.isAbsolute()) {
            throw new IllegalArgumentException("Git 路径必须相对于当前项目");
        }
        Path resolved = projectRoot.resolve(supplied).normalize();
        if (!resolved.startsWith(projectRoot)) {
            throw new IllegalArgumentException("Git 路径超出当前项目");
        }
        Path cursor = projectRoot;
        for (Path segment : projectRoot.relativize(resolved)) {
            cursor = cursor.resolve(segment);
            if (Files.isSymbolicLink(cursor)) {
                throw new IllegalArgumentException("Git 路径不能经过符号链接");
            }
        }
        return projectRoot.relativize(resolved).toString();
    }

    private static int parseLogCount(String target) {
        try {
            int count = Integer.parseInt(target);
            if (count < 1 || count > 50) {
                throw new IllegalArgumentException("git_log target 必须在 1-50 之间");
            }
            return count;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("git_log target 必须是整数", exception);
        }
    }

    private static String resolveExecutable(String name) {
        String path = System.getenv("PATH");
        if (path != null) {
            for (String directory : path.split(java.io.File.pathSeparator)) {
                if (directory.isBlank()) {
                    continue;
                }
                Path candidate = Path.of(directory).resolve(name);
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return candidate.toString();
                }
            }
        }
        for (String directory : List.of("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin")) {
            Path candidate = Path.of(directory).resolve(name);
            if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                return candidate.toString();
            }
        }
        throw new IllegalArgumentException("未找到可执行程序：" + name);
    }

    private static void configureMinimalEnvironment(Map<String, String> environment) {
        String inheritedPath = System.getenv("PATH");
        String javaHome = System.getProperty("java.home");
        environment.clear();
        String javaBin = Path.of(javaHome, "bin").toString();
        if (inheritedPath != null && !inheritedPath.isBlank()) {
            environment.put("PATH", javaBin + java.io.File.pathSeparator + inheritedPath);
        } else {
            environment.put("PATH", javaBin);
        }
        // 使用当前 My Agent 运行时，避免 GUI 启动环境没有 JAVA_HOME 时落到错误 JDK。
        environment.put("JAVA_HOME", javaHome);
        environment.put("LANG", "C.UTF-8");
        environment.put("GIT_PAGER", "cat");
    }

    private static String readOutput(Process process) throws IOException {
        StringBuilder output = new StringBuilder();
        boolean truncated = false;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (output.length() < MAX_OUTPUT_CHARS) {
                    int remaining = MAX_OUTPUT_CHARS - output.length();
                    if (line.length() + 1 <= remaining) {
                        output.append(line).append('\n');
                    } else {
                        output.append(line, 0, Math.max(0, remaining));
                        truncated = true;
                    }
                } else {
                    truncated = true;
                }
            }
        }
        if (truncated) {
            output.append("\n...<output truncated>");
        }
        return output.toString().stripTrailing();
    }

    private static String getOutput(Future<String> output)
            throws InterruptedException, IOException {
        try {
            return output.get(10, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof IOException ioException) {
                throw ioException;
            }
            throw new IOException("读取命令输出失败", cause);
        } catch (TimeoutException exception) {
            output.cancel(true);
            throw new IOException("读取命令输出超时", exception);
        }
    }

    private static void terminate(Process process) {
        process.descendants().forEach(ProcessHandle::destroy);
        process.destroy();
        try {
            if (!process.waitFor(2, TimeUnit.SECONDS)) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        }
    }

    record CommandSpec(String action, List<String> command) {
    }
}
