import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public final class PackageWindowsExe {
    private static final String EMOJI_JAR_ENTRY = "com/myagent/myagent/emoji/noto/noto-emoji.zip";
    private static final Path EMOJI_EXTERNAL_PATH = Path.of("emoji", "noto-emoji.zip");
    // 让 macOS 与 Windows 使用同一份经过测试的运行时约定。额外的
    // 插件专用 JDK 模块可通过 RUNTIME_MODULES 提供。
    private static final String DEFAULT_RUNTIME_MODULES = String.join(",",
            "java.base",
            "java.desktop",
            "java.management",
            "java.net.http",
            "java.sql",
            "jdk.crypto.ec",
            "jdk.jfr",
            "jdk.localedata",
            "jdk.unsupported");
    private static final String TRIMMED_JLINK_OPTIONS =
            "--strip-native-commands --strip-debug --no-man-pages --no-header-files --compress zip-6";
    private static final String FULL_RUNTIME_MODULES = "ALL-MODULE-PATH";
    // 一旦提供任何显式的 jlink 选项，就会取代 jpackage 隐式的裁剪默认值。
    // --verbose 对运行时镜像而言刻意保持行为中立。
    private static final String UNTRIMMED_JLINK_OPTIONS = "--verbose";

    private static final Color ACCENT = new Color(0x35, 0x74, 0xf0);
    private static final Color ICON_SURFACE = new Color(0x2b, 0x2d, 0x30);
    private static final Color ICON_BORDER = new Color(0x55, 0x5a, 0x62);

    private static final int[] ICO_SIZES = {16, 24, 32, 48, 64, 128, 256};

    private final Map<String, String> env;
    private final Path scriptPath;
    private final Path scriptDir;
    private final Path rootDir;

    private PackageWindowsExe() {
        this.env = System.getenv();
        // 作为 source-file 脚本运行：`java scripts\PackageWindowsExe.java`。
        // sourcefile 属性使该脚本与 shell 当前工作目录无关。
        String sourceFile = System.getProperty("jdk.launcher.sourcefile");
        if (sourceFile == null || sourceFile.isBlank()) {
            throw new IllegalStateException("Run this script with: java scripts\\PackageWindowsExe.java");
        }
        this.scriptPath = Path.of(sourceFile).toAbsolutePath().normalize();
        this.scriptDir = scriptPath.getParent();
        this.rootDir = scriptDir.getParent();
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && ("--help".equals(args[0]) || "-h".equals(args[0]))) {
            printUsage();
            return;
        }
        if (args.length != 0) {
            throw new IllegalArgumentException("Unknown arguments: " + String.join(" ", args));
        }
        new PackageWindowsExe().run();
    }

    private static void printUsage() {
        System.out.println("""
                Usage:
                  java -Djava.awt.headless=true scripts\\PackageWindowsExe.java

                Requirements:
                  Windows
                  JDK 25 with jpackage
                  WiX Toolset installed and available on PATH
                
                Environment:
                  JDK_HOME=C:\\Users\\12439\\.jdks\\jbr-25.0.4
                  MAVEN_CMD=mvn
                  APP_NAME=My Agent
                  APP_VERSION=1.0.0
                  PROJECT_VERSION=1.0-SNAPSHOT
                  APP_ICON=C:\\path\\to\\MyAgent.ico
                  VENDOR=My Agent
                  JLINK_TRIM=true|false
                  RUNTIME_MODULES=java.base,...

                Defaults:
                  PROJECT_VERSION is read from pom.xml.
                  APP_VERSION defaults to a Windows-safe version derived from PROJECT_VERSION.
                  JLINK_TRIM defaults to true. Set it to false to bundle all JDK modules
                  without stripping native commands, debug data, man pages, or headers.
                """);
    }

    private void run() throws Exception {
        validateWindows();

        String appName = value("APP_NAME", "My Agent");
        String projectVersion = value("PROJECT_VERSION", readProjectVersion());
        String appVersion = value("APP_VERSION", windowsInstallerVersion(projectVersion));
        String vendor = value("VENDOR", appName);
        String jdkHome = jdkHome();
        String appIcon = value("APP_ICON", "");
        boolean trimRuntime = booleanValue("JLINK_TRIM", true);
        String runtimeModules = value("RUNTIME_MODULES", DEFAULT_RUNTIME_MODULES);

        String mainJar = "my-agent-" + projectVersion + ".jar";
        Path targetDir = rootDir.resolve("target");
        Path inputDir = targetDir.resolve("windows-jpackage-input");
        Path packageDir = targetDir.resolve("windows-jpackage");
        Path appImage = packageDir.resolve(appName);
        Path appCfg = appImage.resolve("app").resolve(appName + ".cfg");
        Path windowsAssetsDir = targetDir.resolve("windows-assets");
        Path generatedAppIcon = windowsAssetsDir.resolve("MyAgent.ico");

        runCommand(mavenCommand("clean", "package"), Map.of("JAVA_HOME", jdkHome));

        // 刻意保持 jpackage 输入目录精简：应用 jar、运行时依赖，
        // 以及一个供应用填充的空 plugins 目录。
        deleteIfExists(inputDir);
        deleteIfExists(packageDir);
        deleteIfExists(windowsAssetsDir);
        Files.createDirectories(inputDir.resolve("plugins"));
        Files.createDirectories(packageDir);
        Files.createDirectories(windowsAssetsDir);
        Path packagedMainJar = inputDir.resolve(mainJar);
        Files.copy(targetDir.resolve(mainJar), packagedMainJar, StandardCopyOption.REPLACE_EXISTING);
        externalizeEmojiArchive(packagedMainJar, inputDir.resolve(EMOJI_EXTERNAL_PATH));
        copyRecursive(targetDir.resolve("lib"), inputDir.resolve("lib"));
        trimSqliteJdbcNativeLibraries(inputDir.resolve("lib"), windowsSqliteArchitecture());
        copyRecursive(rootDir.resolve("src/main/dist/config"), inputDir.resolve("config"));

        if (appIcon.isBlank()) {
            writeIco(generatedAppIcon);
            appIcon = generatedAppIcon.toString();
        }
        Path appIconPath = Path.of(appIcon);
        validateIcon(appIconPath);

        List<String> appImageCommand = new ArrayList<>(List.of(
                jpackage(jdkHome),
                "--type", "app-image",
                "--name", appName,
                "--app-version", appVersion,
                "--vendor", vendor,
                "--dest", packageDir.toString(),
                "--input", inputDir.toString(),
                "--main-jar", mainJar,
                "--main-class", "com.myagent.myagent.Launcher"));
        addRuntimeImageOptions(appImageCommand, trimRuntime, runtimeModules);
        appImageCommand.addAll(List.of(
                "--icon", appIconPath.toString()));
        runCommand(appImageCommand, Map.of());

        patchJavaFxModulePath(inputDir, appCfg);

        Files.deleteIfExists(packageDir.resolve(appName + "-" + appVersion + ".exe"));
        List<String> exeCommand = new ArrayList<>(List.of(
                jpackage(jdkHome),
                "--type", "exe",
                "--name", appName,
                "--app-version", appVersion,
                "--vendor", vendor,
                "--dest", packageDir.toString(),
                "--app-image", appImage.toString(),
                "--win-menu",
                "--win-menu-group", appName,
                "--win-shortcut",
                "--win-dir-chooser"));
        runCommand(exeCommand, Map.of());

        System.out.println("Created Windows installer in " + packageDir);
    }

    private String value(String name, String fallback) {
        String value = env.get(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    private boolean booleanValue(String name, boolean fallback) {
        String configured = env.get(name);
        if (configured == null || configured.isBlank()) {
            return fallback;
        }
        return switch (configured.trim().toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "on" -> true;
            case "false", "0", "no", "off" -> false;
            default -> throw new IllegalArgumentException(
                    name + " must be true or false, but was: " + configured);
        };
    }

    private static void addRuntimeImageOptions(
            List<String> command, boolean trimRuntime, String runtimeModules) {
        if (trimRuntime) {
            // 这个紧凑的默认镜像是通过测试的生产发行版。
            command.addAll(List.of(
                    "--add-modules", runtimeModules,
                    "--jlink-options", TRIMMED_JLINK_OPTIONS));
            return;
        }

        // ALL-MODULE-PATH 保留插件可访问的 JDK 模块。一个显式的中立选项
        // 也能阻止 jpackage 静默恢复其裁剪默认值。
        command.addAll(List.of(
                "--add-modules", FULL_RUNTIME_MODULES,
                "--jlink-options", UNTRIMMED_JLINK_OPTIONS));
    }

    private String readProjectVersion() throws IOException {
        Path pom = rootDir.resolve("pom.xml");
        if (!Files.isRegularFile(pom)) {
            throw new IOException("Cannot find pom.xml under " + rootDir);
        }

        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Element project = factory.newDocumentBuilder().parse(pom.toFile()).getDocumentElement();
            String version = directChildText(project, "version");
            if (version != null && !version.isBlank()) {
                return version.trim();
            }

            Element parent = directChild(project, "parent");
            version = parent == null ? null : directChildText(parent, "version");
            if (version != null && !version.isBlank()) {
                return version.trim();
            }
            throw new IOException("Cannot find project version in " + pom);
        } catch (Exception e) {
            if (e instanceof IOException ioException) {
                throw ioException;
            }
            throw new IOException("Cannot read project version from " + pom, e);
        }
    }

    private static Element directChild(Element parent, String name) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element element && name.equals(element.getTagName())) {
                return element;
            }
        }
        return null;
    }

    private static String directChildText(Element parent, String name) {
        Element child = directChild(parent, name);
        return child == null ? null : child.getTextContent();
    }

    private static String windowsInstallerVersion(String projectVersion) {
        // Windows 安装包元数据必须为纯数字。保留形如 1.0-SNAPSHOT 的
        // Maven 版本中的发布部分，再补齐到三个组成部分。
        String releasePart = projectVersion.split("-", 2)[0];
        String[] rawParts = releasePart.split("\\.");
        List<String> numericParts = new ArrayList<>();
        for (String rawPart : rawParts) {
            if (!rawPart.matches("\\d+")) {
                break;
            }
            numericParts.add(rawPart);
            if (numericParts.size() == 3) {
                break;
            }
        }
        while (numericParts.size() < 3) {
            numericParts.add("0");
        }
        if (numericParts.stream().allMatch("0"::equals)) {
            return "1.0.0";
        }
        return String.join(".", numericParts);
    }

    private String jdkHome() {
        String configured = value("JDK_HOME", "");
        if (!configured.isBlank()) {
            return configured;
        }
        configured = value("JAVA_HOME", "");
        if (!configured.isBlank()) {
            return configured;
        }
        return System.getProperty("java.home");
    }

    private List<String> mavenCommand(String... goals) {
        String configured = value("MAVEN_CMD", "");
        Path wrapper = rootDir.resolve("mvnw.cmd");
        String executable = !configured.isBlank()
                ? configured
                : Files.isRegularFile(wrapper) ? wrapper.toString() : "mvn";
        List<String> command = new ArrayList<>(List.of("cmd.exe", "/d", "/c", executable));
        command.addAll(List.of(goals));
        return command;
    }

    private String jpackage(String jdkHome) throws IOException {
        Path executable = Path.of(jdkHome, "bin", "jpackage.exe");
        if (!Files.isRegularFile(executable)) {
            throw new IOException("Cannot find jpackage.exe under JDK_HOME: " + jdkHome);
        }
        return executable.toString();
    }

    private void validateWindows() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (!os.contains("win")) {
            throw new IllegalStateException("Windows .exe packages must be built on Windows with jpackage.");
        }
    }

    private void validateIcon(Path iconPath) throws IOException {
        if (!Files.isRegularFile(iconPath)) {
            throw new IOException("APP_ICON does not exist: " + iconPath);
        }
        if (!iconPath.getFileName().toString().toLowerCase().endsWith(".ico")) {
            throw new IOException("APP_ICON must point to a Windows .ico file: " + iconPath);
        }
    }

    private static String windowsSqliteArchitecture() {
        return switch (System.getProperty("os.arch", "").toLowerCase(Locale.ROOT)) {
            case "aarch64", "arm64" -> "aarch64";
            case "amd64", "x86_64" -> "x86_64";
            case "x86", "i386", "i486", "i586", "i686" -> "x86";
            case "arm", "arm32", "armv7", "armv7l" -> "armv7";
            default -> throw new IllegalStateException(
                    "Unsupported Windows architecture for sqlite-jdbc: " + System.getProperty("os.arch"));
        };
    }

    private static void trimSqliteJdbcNativeLibraries(Path libDir, String architecture) throws IOException {
        Path sqliteJar = findSingleSqliteJdbcJar(libDir);
        Path trimmedJar = sqliteJar.resolveSibling(sqliteJar.getFileName() + ".trimmed");
        String nativeRoot = "org/sqlite/native/";
        String retainedPrefix = nativeRoot + "Windows/" + architecture + "/";
        long originalSize = Files.size(sqliteJar);

        // Windows 安装包是针对其 JDK 的架构构建的。保留完整的 Maven 产物，
        // 只裁剪这一份私有输入副本。
        try (JarFile source = new JarFile(sqliteJar.toFile());
             JarOutputStream target = new JarOutputStream(Files.newOutputStream(trimmedJar))) {
            Enumeration<JarEntry> entries = source.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (isJarSignature(name)) {
                    throw new IOException("Cannot trim signed sqlite-jdbc artifact: " + sqliteJar);
                }
                if (name.startsWith(nativeRoot)
                        && !retainedPrefix.startsWith(name)
                        && !name.startsWith(retainedPrefix)) {
                    continue;
                }

                JarEntry copy = copyEntryMetadata(entry);
                target.putNextEntry(copy);
                if (!entry.isDirectory()) {
                    try (var entryInput = source.getInputStream(entry)) {
                        entryInput.transferTo(target);
                    }
                }
                target.closeEntry();
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(trimmedJar);
            throw e;
        }

        Files.move(trimmedJar, sqliteJar, StandardCopyOption.REPLACE_EXISTING);
        System.out.printf("Trimmed %s for Windows/%s: %.1f MB -> %.1f MB%n",
                sqliteJar.getFileName(), architecture,
                originalSize / 1024.0 / 1024.0,
                Files.size(sqliteJar) / 1024.0 / 1024.0);
    }

    private static Path findSingleSqliteJdbcJar(Path libDir) throws IOException {
        List<Path> matches = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(libDir, "sqlite-jdbc-*.jar")) {
            stream.forEach(matches::add);
        }
        if (matches.size() != 1) {
            throw new IOException("Expected exactly one sqlite-jdbc jar under " + libDir + ", found " + matches.size());
        }
        return matches.getFirst();
    }

    private static boolean isJarSignature(String name) {
        String upper = name.toUpperCase(Locale.ROOT);
        return upper.startsWith("META-INF/")
                && (upper.endsWith(".SF") || upper.endsWith(".RSA")
                || upper.endsWith(".DSA") || upper.endsWith(".EC"));
    }

    /**
     * Moves the large emoji ZIP beside the application jar so installed builds can use
     * ZipFile random access instead of repeatedly scanning a nested archive.
     */
    private static void externalizeEmojiArchive(Path appJar, Path externalArchive) throws IOException {
        Path rewrittenJar = appJar.resolveSibling(appJar.getFileName() + ".without-emoji");
        Files.createDirectories(externalArchive.getParent());
        try (JarFile source = new JarFile(appJar.toFile())) {
            JarEntry emojiEntry = source.getJarEntry(EMOJI_JAR_ENTRY);
            if (emojiEntry == null) {
                throw new IOException("Missing bundled emoji archive in " + appJar);
            }
            try (var in = source.getInputStream(emojiEntry)) {
                Files.copy(in, externalArchive, StandardCopyOption.REPLACE_EXISTING);
            }

            try (JarOutputStream target = new JarOutputStream(Files.newOutputStream(rewrittenJar))) {
                Enumeration<JarEntry> entries = source.entries();
                while (entries.hasMoreElements()) {
                    JarEntry entry = entries.nextElement();
                    if (entry.getName().equals(EMOJI_JAR_ENTRY) || isJarSignature(entry.getName())) {
                        continue;
                    }
                    target.putNextEntry(copyEntryMetadata(entry));
                    if (!entry.isDirectory()) {
                        try (var entryInput = source.getInputStream(entry)) {
                            entryInput.transferTo(target);
                        }
                    }
                    target.closeEntry();
                }
            }
        } catch (IOException | RuntimeException exception) {
            Files.deleteIfExists(rewrittenJar);
            throw exception;
        }
        Files.move(rewrittenJar, appJar, StandardCopyOption.REPLACE_EXISTING);
        System.out.printf("Externalized emoji archive: %s (%.1f MB)%n",
                externalArchive, Files.size(externalArchive) / 1024.0 / 1024.0);
    }

    private static JarEntry copyEntryMetadata(JarEntry source) {
        JarEntry copy = new JarEntry(source.getName());
        copy.setTime(source.getTime());
        if (source.getComment() != null) {
            copy.setComment(source.getComment());
        }
        if (source.getExtra() != null) {
            copy.setExtra(source.getExtra());
        }
        if (source.getMethod() == JarEntry.STORED) {
            copy.setMethod(JarEntry.STORED);
            copy.setSize(source.getSize());
            copy.setCompressedSize(source.getSize());
            copy.setCrc(source.getCrc());
        }
        return copy;
    }

    private void patchJavaFxModulePath(Path inputDir, Path appCfg) throws IOException {
        // jpackage 默认生成 classpath 应用。JavaFX 平台 jar 需要位于
        // module path 上，而应用的其余部分仍基于 classpath。
        List<Path> jars = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(inputDir.resolve("lib"), "javafx-*-*-*.jar")) {
            for (Path jar : stream) {
                jars.add(jar);
            }
        }
        jars.sort(Comparator.comparing(path -> path.getFileName().toString()));
        if (jars.isEmpty()) {
            return;
        }

        List<String> moduleEntries = jars.stream()
                .map(jar -> "$APPDIR/lib/" + jar.getFileName())
                .toList();
        List<String> lines = new ArrayList<>(Files.readAllLines(appCfg, StandardCharsets.UTF_8));
        lines.removeIf(line -> line.startsWith("app.classpath=$APPDIR/lib/javafx-"));
        lines.addAll(javaOptions(commonJvmOptions(rootDir)));
        lines.add("java-options=--module-path");
        lines.add("java-options=" + String.join(";", moduleEntries));
        lines.add("java-options=--add-modules");
        lines.add("java-options=javafx.base,javafx.controls,javafx.graphics");
        lines.add("java-options=--enable-native-access=javafx.graphics");
        Files.write(appCfg, lines, StandardCharsets.UTF_8);
    }

    private static List<String> commonJvmOptions(Path rootDir) throws IOException {
        return jvmOptions(rootDir, "common");
    }

    private static List<String> jvmOptions(Path rootDir, String key) throws IOException {
        Path optionsFile = rootDir.resolve("src/main/dist/config/jvm-options.properties");
        if (!Files.isRegularFile(optionsFile)) {
            throw new IOException("Cannot find JVM options config: " + optionsFile);
        }
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(optionsFile, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        String value = properties.getProperty(key, "").trim();
        if (value.isEmpty()) {
            return List.of();
        }
        return List.of(value.split("\\s+"));
    }

    private static List<String> javaOptions(List<String> options) {
        return options.stream()
                .map(option -> "java-options=" + option)
                .toList();
    }

    private void runCommand(List<String> command, Map<String, String> extraEnv) throws IOException, InterruptedException {
        System.out.println("$ " + String.join(" ", command));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(rootDir.toFile());
        builder.inheritIO();
        Map<String, String> processEnv = builder.environment();
        processEnv.putAll(extraEnv);
        int exitCode = builder.start().waitFor();
        if (exitCode != 0) {
            throw new IOException("Command exited with " + exitCode + ": " + String.join(" ", command));
        }
    }

    private static void copyRecursive(Path source, Path target) throws IOException {
        try (Stream<Path> stream = Files.walk(source)) {
            for (Path path : stream.sorted().toList()) {
                Path destination = target.resolve(source.relativize(path).toString());
                if (Files.isDirectory(path)) {
                    Files.createDirectories(destination);
                } else {
                    Files.createDirectories(destination.getParent());
                    Files.copy(path, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                }
            }
        }
    }

    private static void deleteIfExists(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(path)) {
            for (Path child : stream.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(child);
            }
        }
    }

    private static BufferedImage renderAppIcon(int size) {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        configure(g);

        int padding = Math.max(1, Math.round(size * 0.08f));
        int arc = Math.max(4, Math.round(size * 0.22f));
        RoundRectangle2D.Float outer = new RoundRectangle2D.Float(
                padding,
                padding,
                size - padding * 2f,
                size - padding * 2f,
                arc,
                arc);

        g.setComposite(AlphaComposite.SrcOver.derive(0.18f));
        g.setColor(Color.BLACK);
        g.fill(new RoundRectangle2D.Float(
                padding,
                padding + Math.max(1, size * 0.02f),
                size - padding * 2f,
                size - padding * 2f,
                arc,
                arc));

        g.setComposite(AlphaComposite.SrcOver);
        g.setColor(ICON_SURFACE);
        g.fill(outer);
        g.setColor(ICON_BORDER);
        g.setStroke(new BasicStroke(Math.max(1f, size * 0.01f)));
        g.draw(outer);

        int stripeWidth = Math.max(3, Math.round(size * 0.08f));
        g.setColor(ACCENT);
        g.fillRoundRect(
                Math.round(size * 0.18f),
                Math.round(size * 0.22f),
                stripeWidth,
                Math.round(size * 0.56f),
                stripeWidth,
                stripeWidth);

        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(8, Math.round(size * 0.34f))));
        FontMetrics metrics = g.getFontMetrics();
        String text = "MA";
        int x = Math.round(size * 0.29f);
        int y = Math.round((size - metrics.getHeight()) / 2f + metrics.getAscent() + size * 0.02f);
        g.drawString(text, x, y);
        g.dispose();
        return image;
    }

    private static void configure(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    private static void writeIco(Path path) throws IOException {
        Files.createDirectories(path.getParent());
        List<byte[]> payloads = new ArrayList<>();
        for (int size : ICO_SIZES) {
            payloads.add(toPng(renderAppIcon(size)));
        }

        int imageOffset = 6 + payloads.size() * 16;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        writeShortLE(out, 0);
        writeShortLE(out, 1);
        writeShortLE(out, payloads.size());

        int offset = imageOffset;
        for (int i = 0; i < payloads.size(); i++) {
            int size = ICO_SIZES[i];
            byte[] payload = payloads.get(i);
            out.writeByte(size >= 256 ? 0 : size);
            out.writeByte(size >= 256 ? 0 : size);
            out.writeByte(0);
            out.writeByte(0);
            writeShortLE(out, 1);
            writeShortLE(out, 32);
            writeIntLE(out, payload.length);
            writeIntLE(out, offset);
            offset += payload.length;
        }
        for (byte[] payload : payloads) {
            out.write(payload);
        }
        out.flush();
        Files.write(path, bytes.toByteArray());
    }

    private static byte[] toPng(BufferedImage image) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "PNG", bytes)) {
            throw new IOException("No PNG writer available");
        }
        return bytes.toByteArray();
    }

    private static void writeShortLE(DataOutputStream out, int value) throws IOException {
        out.writeByte(value & 0xff);
        out.writeByte((value >>> 8) & 0xff);
    }

    private static void writeIntLE(DataOutputStream out, int value) throws IOException {
        out.writeByte(value & 0xff);
        out.writeByte((value >>> 8) & 0xff);
        out.writeByte((value >>> 16) & 0xff);
        out.writeByte((value >>> 24) & 0xff);
    }
}
