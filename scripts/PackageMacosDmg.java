import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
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
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.stream.Collectors;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public final class PackageMacosDmg {
    private static final String EMOJI_JAR_ENTRY = "com/myagent/myagent/emoji/noto/noto-emoji.zip";
    private static final Path EMOJI_EXTERNAL_PATH = Path.of("emoji", "noto-emoji.zip");
    // 让打包镜像专注于桌面应用已验证的运行时需求。
    // jdk.crypto.ec 保障 HTTPS 兼容性，jdk.localedata 则在 java.base 内置的
    // 小语种集合之外保留区域敏感的格式化能力。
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
    private static final Color BACKGROUND = new Color(0xf5, 0xf6, 0xf8);
    private static final Color BACKGROUND_LINE = new Color(0xdc, 0xe0, 0xe7);

    private static final IcnsImage[] ICNS_IMAGES = {
            new IcnsImage("icp4", 16),
            new IcnsImage("icp5", 32),
            new IcnsImage("icp6", 64),
            new IcnsImage("ic07", 128),
            new IcnsImage("ic08", 256),
            new IcnsImage("ic09", 512),
            new IcnsImage("ic10", 1024)
    };

    private final Map<String, String> env;
    private final Path scriptPath;
    private final Path scriptDir;
    private final Path rootDir;

    private PackageMacosDmg() {
        this.env = System.getenv();
        // 脚本通过 `java scripts/PackageMacosDmg.java` 直接运行；source-file
        // 属性可以让我们在不保留 shell 包装脚本的情况下定位仓库根目录。
        this.scriptPath = Path.of(System.getProperty("jdk.launcher.sourcefile")).toAbsolutePath().normalize();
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
        new PackageMacosDmg().run();
    }

    private static void printUsage() {
        System.out.println("""
                Usage:
                  java -Djava.awt.headless=true scripts/PackageMacosDmg.java

                Environment:
                  JDK_HOME=/path/to/jdk-25
                  APP_VERSION=1.0.0
                  PROJECT_VERSION=1.0-SNAPSHOT
                  APP_ICON=/path/to/MyAgent.icns
                  JLINK_TRIM=true|false
                  RUNTIME_MODULES=java.base,...

                Defaults:
                  PROJECT_VERSION is read from pom.xml.
                  APP_VERSION defaults to a package-safe version derived from PROJECT_VERSION.
                  JLINK_TRIM defaults to true. Set it to false to bundle all JDK modules
                  without stripping native commands, debug data, man pages, or headers.
                """);
    }

    private void run() throws Exception {
        String appName = value("APP_NAME", "My Agent");
        String projectVersion = value("PROJECT_VERSION", readProjectVersion());
        String appVersion = value("APP_VERSION", packageVersion(projectVersion));
        String packageId = value("PACKAGE_ID", "com.myagent.myagent");
        // 项目面向 JDK 25。默认使用启动此 source-file 脚本的 JVM，
        // 而不是写死某台机器上的 JDK 路径。
        String jdkHome = value("JDK_HOME", value("JAVA_HOME", System.getProperty("java.home")));
        String appIcon = value("APP_ICON", "");
        boolean trimRuntime = booleanValue("JLINK_TRIM", true);
        String runtimeModules = value("RUNTIME_MODULES", DEFAULT_RUNTIME_MODULES);

        String mainJar = "my-agent-" + projectVersion + ".jar";
        Path targetDir = rootDir.resolve("target");
        Path inputDir = targetDir.resolve("jpackage-input");
        Path packageDir = targetDir.resolve("jpackage");
        Path appImage = packageDir.resolve(appName + ".app");
        Path dmgFile = packageDir.resolve(appName + "-" + appVersion + ".dmg");
        Path macosAssetsDir = targetDir.resolve("macos-assets");
        Path jpackageResourceDir = macosAssetsDir.resolve("jpackage-resources");
        Path generatedAppIcon = macosAssetsDir.resolve("MyAgent.icns");
        Path launcherSource = rootDir.resolve("src/main/dist/macos/my-agent-launcher");
        Path launcherTarget = appImage.resolve("Contents/MacOS/" + appName);
        Path originalLauncher = appImage.resolve("Contents/MacOS/" + appName + ".bin");
        Path appCfg = appImage.resolve("Contents/app/" + appName + ".cfg");
        Path originalLauncherCfg = appImage.resolve("Contents/app/" + appName + ".bin.cfg");

        runCommand(List.of("mvn", "clean", "package"), Map.of("JAVA_HOME", jdkHome));

        // 保持 jpackage 输入目录可预期：只放应用 jar、依赖 jar，以及一个
        // 供应用首次启动后自行填充的空 plugins 目录。
        deleteIfExists(inputDir);
        deleteIfExists(packageDir);
        deleteIfExists(macosAssetsDir);
        Files.createDirectories(inputDir.resolve("plugins"));
        Files.createDirectories(packageDir);
        Path packagedMainJar = inputDir.resolve(mainJar);
        Files.copy(targetDir.resolve(mainJar), packagedMainJar, StandardCopyOption.REPLACE_EXISTING);
        externalizeEmojiArchive(packagedMainJar, inputDir.resolve(EMOJI_EXTERNAL_PATH));
        copyRecursive(targetDir.resolve("lib"), inputDir.resolve("lib"));
        trimSqliteJdbcNativeLibraries(inputDir.resolve("lib"), macSqliteArchitecture());
        copyRecursive(rootDir.resolve("src/main/dist/config"), inputDir.resolve("config"));

        Files.createDirectories(macosAssetsDir);
        writeTiff(renderDmgBackground(), macosAssetsDir.resolve("background.tiff"));
        writeIcns(generatedAppIcon);
        Files.createDirectories(jpackageResourceDir);
        Files.copy(
                macosAssetsDir.resolve("background.tiff"),
                jpackageResourceDir.resolve(appName + "-background.tiff"),
                StandardCopyOption.REPLACE_EXISTING);

        // 把中文本地化声明合进 bundle 的 Info.plist。jpackage 会在生成 app-image 时
        // 把 resource-dir 里的 Info.plist 与默认键合并，从而让原生 NSOpenPanel 这类
        // 系统面板跟随应用的“简体中文”本地化，而不是回退到英文。
        Path sourceInfoPlist = rootDir.resolve("src/main/dist/macos/Info.plist");
        if (Files.isRegularFile(sourceInfoPlist)) {
            Files.copy(sourceInfoPlist,
                    jpackageResourceDir.resolve("Info.plist"),
                    StandardCopyOption.REPLACE_EXISTING);
        }

        if (appIcon.isBlank()) {
            appIcon = generatedAppIcon.toString();
        }
        Path appIconPath = Path.of(appIcon);
        validateIcon(appIconPath);
        // jpackage 通过“应用名-资源名”的文件名约定发现 DMG 自定义资源。
        Files.copy(
                appIconPath,
                jpackageResourceDir.resolve(appName + "-volume.icns"),
                StandardCopyOption.REPLACE_EXISTING);

        List<String> appImageCommand = new ArrayList<>(List.of(
                jdkHome + "/bin/jpackage",
                "--type", "app-image",
                "--name", appName,
                "--app-version", appVersion,
                "--vendor", appName,
                "--dest", packageDir.toString(),
                "--input", inputDir.toString(),
                "--main-jar", mainJar,
                "--main-class", "com.myagent.myagent.Launcher"));
        addRuntimeImageOptions(appImageCommand, trimRuntime, runtimeModules);
        appImageCommand.addAll(List.of(
                "--icon", appIconPath.toString(),
                "--mac-package-identifier", packageId));
        runCommand(appImageCommand, Map.of());

        // jpackage 不会把 resource-dir 里的 .lproj 本地化目录自动放进 bundle，而 macOS
        // 需要 Contents/Resources/zh-Hans.lproj 实际存在（不止 Info.plist 键）才会把应用
        // 视为“已本地化到简体中文”。这里手动补齐，确保系统文件选择器渲染中文。
        Path sourceLproj = rootDir.resolve("src/main/dist/macos/zh-Hans.lproj");
        if (Files.isDirectory(sourceLproj)) {
            copyRecursive(sourceLproj, appImage.resolve("Contents/Resources/zh-Hans.lproj"));
        }

        patchJavaFxModulePath(inputDir, appCfg);

        // 保留 jpackage 生成的原生启动器，让包装脚本先应用用户级 JVM 参数，
        // 再把控制权交回原生二进制启动器。
        Files.move(launcherTarget, originalLauncher, StandardCopyOption.REPLACE_EXISTING);
        Files.copy(appCfg, originalLauncherCfg, StandardCopyOption.REPLACE_EXISTING);
        Files.copy(launcherSource, launcherTarget, StandardCopyOption.REPLACE_EXISTING);
        setExecutable(launcherTarget);
        setExecutable(originalLauncher);
        deleteIfExists(appImage.resolve("Contents/_CodeSignature"));

        Files.deleteIfExists(dmgFile);
        runCommand(List.of(
                jdkHome + "/bin/jpackage",
                "--type", "dmg",
                "--name", appName,
                "--app-version", appVersion,
                "--vendor", appName,
                "--dest", packageDir.toString(),
                "--app-image", appImage.toString(),
                "--resource-dir", jpackageResourceDir.toString(),
                "--mac-package-identifier", packageId), Map.of());

        System.out.println("Created " + dmgFile);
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

    private static String packageVersion(String projectVersion) {
        // 原生打包元数据比 Maven 版本号更严格。保留像 1.0-SNAPSHOT 这类值中的
        // 发布部分，再补齐到三个数字。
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

    private void validateIcon(Path iconPath) throws IOException {
        if (!Files.isRegularFile(iconPath)) {
            throw new IOException("APP_ICON does not exist: " + iconPath);
        }
        if (!iconPath.getFileName().toString().endsWith(".icns")) {
            throw new IOException("APP_ICON must point to a macOS .icns file: " + iconPath);
        }
    }

    private static String macSqliteArchitecture() {
        return switch (System.getProperty("os.arch", "").toLowerCase(Locale.ROOT)) {
            case "aarch64", "arm64" -> "aarch64";
            case "amd64", "x86_64" -> "x86_64";
            default -> throw new IllegalStateException(
                    "Unsupported macOS architecture for sqlite-jdbc: " + System.getProperty("os.arch"));
        };
    }

    private static void trimSqliteJdbcNativeLibraries(Path libDir, String architecture) throws IOException {
        Path sqliteJar = findSingleSqliteJdbcJar(libDir);
        Path trimmedJar = sqliteJar.resolveSibling(sqliteJar.getFileName() + ".trimmed");
        String nativeRoot = "org/sqlite/native/";
        String retainedPrefix = nativeRoot + "Mac/" + architecture + "/";
        long originalSize = Files.size(sqliteJar);

        // sqlite-jdbc 是一个跨平台构件，其体积几乎全部来自原生二进制文件。
        // 原生安装包是架构相关的，因此它的私有输入副本只需要能在本 JDK 上
        // 运行的 dylib 即可。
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
        System.out.printf("Trimmed %s for macOS/%s: %.1f MB -> %.1f MB%n",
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
     * Moves the large emoji ZIP beside the application jar. Runtime ZipFile lookup can then
     * use its central directory directly instead of inflating a ZIP nested inside another ZIP.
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
        // jpackage 默认生成 classpath 应用。JavaFX 平台 jar 必须放到 module path，
        // 其余第三方依赖则应继续留在 classpath，避免被当成自动模块处理。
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
        List<String> lines = new ArrayList<>(Files.readAllLines(appCfg));
        lines.removeIf(line -> line.startsWith("app.classpath=$APPDIR/lib/javafx-"));
        lines.addAll(javaOptions(commonJvmOptions(rootDir)));
        lines.add("java-options=--module-path");
        lines.add("java-options=" + String.join(":", moduleEntries));
        lines.add("java-options=--add-modules");
        lines.add("java-options=javafx.base,javafx.controls,javafx.graphics");
        lines.add("java-options=--enable-native-access=javafx.graphics");
        Files.write(appCfg, lines);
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

    private static void setExecutable(Path path) throws IOException {
        Set<PosixFilePermission> permissions = Set.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.OWNER_EXECUTE,
                PosixFilePermission.GROUP_READ,
                PosixFilePermission.GROUP_EXECUTE,
                PosixFilePermission.OTHERS_READ,
                PosixFilePermission.OTHERS_EXECUTE);
        Files.setPosixFilePermissions(path, permissions);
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

        // 使用与 JavaFX 侧栏相同的几何 M，而不是字体字形；字体在不同平台和尺寸
        // 下的 hinting 会改变轮廓，导致安装包图标与应用内标记不一致。
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(Math.max(2f, size * 0.075f), BasicStroke.CAP_ROUND,
                BasicStroke.JOIN_ROUND));
        Path2D mark = new Path2D.Float();
        mark.moveTo(size * 0.42, size * 0.69);
        mark.lineTo(size * 0.42, size * 0.31);
        mark.lineTo(size * 0.50, size * 0.54);
        mark.lineTo(size * 0.58, size * 0.31);
        mark.lineTo(size * 0.58, size * 0.69);
        g.draw(mark);
        g.dispose();
        return image;
    }

    private static BufferedImage renderDmgBackground() {
        BufferedImage image = new BufferedImage(520, 340, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        configure(g);

        g.setColor(BACKGROUND);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        g.setColor(BACKGROUND_LINE);
        g.drawLine(0, 0, image.getWidth(), 0);

        // jpackage 默认会把应用和 Applications 图标放在这些中心点附近。
        int startX = 205;
        int endX = 305;
        int y = 130;
        g.setColor(ACCENT);
        g.setStroke(new BasicStroke(4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(startX, y, endX, y);

        Path2D arrowHead = new Path2D.Float();
        arrowHead.moveTo(endX, y);
        arrowHead.lineTo(endX - 16, y - 11);
        arrowHead.lineTo(endX - 16, y + 11);
        arrowHead.closePath();
        g.fill(arrowHead);

        g.dispose();
        return image;
    }

    private static void configure(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    private static void writeIcns(Path path) throws IOException {
        // 这里避免调用 iconutil：它在沙盒自动化环境里不稳定。ICNS 可以直接
        // 容纳 PNG 负载，这已经足够供 jpackage 和 Finder 使用。
        List<IcnsPayload> payloads = new ArrayList<>();
        int totalLength = 8;
        for (IcnsImage image : ICNS_IMAGES) {
            byte[] png = toPng(renderAppIcon(image.size()));
            payloads.add(new IcnsPayload(image.type(), png));
            totalLength += 8 + png.length;
        }

        ByteArrayOutputStream bytes = new ByteArrayOutputStream(totalLength);
        DataOutputStream out = new DataOutputStream(bytes);
        out.write("icns".getBytes(StandardCharsets.US_ASCII));
        out.writeInt(totalLength);
        for (IcnsPayload payload : payloads) {
            out.write(payload.type().getBytes(StandardCharsets.US_ASCII));
            out.writeInt(8 + payload.data().length);
            out.write(payload.data());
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

    private static void writeTiff(BufferedImage image, Path path) throws IOException {
        Files.createDirectories(path.getParent());
        if (!ImageIO.write(image, "TIFF", path.toFile())) {
            throw new IOException("No TIFF writer available");
        }
    }

    private record IcnsImage(String type, int size) {
    }

    private record IcnsPayload(String type, byte[] data) {
    }
}
