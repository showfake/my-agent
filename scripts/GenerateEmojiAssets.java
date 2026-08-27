import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;

/**
 * 从上游源码重新生成捆绑打包的 Noto Color Emoji zip 归档。
 *
 * <p>理由：完整的 Noto Color Emoji 集合约有 3,700 个 PNG。若作为
 * 零散文件提交，会让 git 仓库和每次 diff 都变得臃肿。因此我们把它们
 * 放在一个独立的归档文件（noto-emoji.zip）中，由 EmojiAssetStore 通过
 * ZIP 中央目录按名称读取，既保持仓库精简，又保留 100% 的 emoji 覆盖。
 *
 * <p>体积优化：上游提供的是 128px 的 PNG，但聊天 emoji 渲染尺寸很小，
 * 128px 属于浪费。我们克隆 128px 集合，并在打包前将每个资源缩放到
 * {@value #TARGET_SIZE}px，使打包归档体积大致减半（21MB -> ~9MB），
 * 在 UI 缩放下几乎看不出画质损失。
 *
 * <p>作为 source-file 脚本运行：
 *   java scripts/GenerateEmojiAssets.java
 *
 * <p>这是此前 generate-emoji-assets.sh 脚本的忠实 Java 移植版：
 * 它将 noto-emoji 仓库（仅 png/128）稀疏克隆到临时目录，
 * 然后把每个 PNG 打包进捆绑的 zip 资源中。
 */
public final class GenerateEmojiAssets {
    // 上游 Noto Color Emoji 仓库。
    private static final String REPO_URL = "https://github.com/googlefonts/noto-emoji";
    // 克隆 128px 的 PNG 渲染图（最高质量），随后在本地进行缩小。
    private static final String PNG_DIR = "png/128";
    // Emoji 资源在打包前会被缩小到此边长。64px 在聊天尺寸下依然清晰，
    // 同时让捆绑归档的体积大致减半。
    private static final int TARGET_SIZE = 64;
    // zip 写入的相对资源路径（相对于仓库根目录）。
    private static final String ZIP_RESOURCE = "src/main/resources/com/myagent/myagent/emoji/noto";

    private final Path rootDir;

    private GenerateEmojiAssets(Path rootDir) {
        this.rootDir = rootDir;
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && ("--help".equals(args[0]) || "-h".equals(args[0]))) {
            printUsage();
            return;
        }
        if (args.length != 0) {
            throw new IllegalArgumentException("Unknown arguments: " + String.join(" ", args));
        }
        // 作为 source-file 脚本运行：`java scripts/GenerateEmojiAssets.java`。
        // sourcefile 属性使该脚本与 shell 当前工作目录无关。
        String sourceFile = System.getProperty("jdk.launcher.sourcefile");
        if (sourceFile == null || sourceFile.isBlank()) {
            throw new IllegalStateException("Run this script with: java scripts/GenerateEmojiAssets.java");
        }
        Path scriptDir = Path.of(sourceFile).toAbsolutePath().normalize().getParent();
        Path rootDir = scriptDir.getParent();
        new GenerateEmojiAssets(rootDir).run();
    }

    private static void printUsage() {
        System.out.println("""
                Usage:
                  java scripts/GenerateEmojiAssets.java

                Regenerates %s/noto-emoji.zip from the upstream noto-emoji
                repository (sparse clone, png/128 only). Requires git on PATH
                and network access to github.com.
                """.formatted(ZIP_RESOURCE));
    }

    private void run() throws Exception {
        Path tempDir = Files.createTempDirectory("emoji-assets-");
        // 无论以何种方式退出，都清理克隆的目录。
        Runtime.getRuntime().addShutdownHook(new Thread(() -> deleteRecursive(tempDir)));

        System.out.println("Cloning noto-emoji (sparse, " + PNG_DIR + " only)...");
        Path repoDir = tempDir.resolve("noto-emoji");
        runCommand(List.of(
                "git", "clone",
                "--filter=blob:none", "--sparse", "--depth", "1",
                REPO_URL, repoDir.toString()));
        runCommand(List.of(
                "git", "-C", repoDir.toString(), "sparse-checkout", "set", PNG_DIR));

        Path sourceDir = repoDir.resolve(PNG_DIR);
        Path outDir = rootDir.resolve(ZIP_RESOURCE);
        Files.createDirectories(outDir);
        Path zipPath = outDir.resolve("noto-emoji.zip");

        int count = zipPngs(sourceDir, zipPath);
        System.out.println("Wrote " + count + " emoji assets -> " + zipPath);
    }

    private int zipPngs(Path sourceDir, Path zipPath) throws IOException {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(sourceDir)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".png"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .forEach(files::add);
        }
        if (files.isEmpty()) {
            throw new IOException("No PNG assets found under " + sourceDir
                    + " - the sparse checkout may have failed.");
        }

        try (OutputStream out = Files.newOutputStream(zipPath);
             ZipOutputStream zip = new ZipOutputStream(out)) {
            // 保持生成结果的确定性。运行时会通过 ZipFile 中央目录定位
            // 单个条目，不再为每个表情重新顺序扫描整个归档。
            zip.setLevel(9);
            zip.setMethod(ZipOutputStream.DEFLATED);
            byte[] buffer = new byte[8192];
            for (Path file : files) {
                // 缩放到 TARGET_SIZE，同时保持透明度，然后存储较小的 PNG。
                // 条目名称仅保留文件名，以匹配 EmojiAssetStore 的查找方式。
                byte[] downscaled = downscalePng(file, TARGET_SIZE);
                ZipEntry entry = new ZipEntry(file.getFileName().toString());
                zip.putNextEntry(entry);
                try (InputStream in = new java.io.ByteArrayInputStream(downscaled)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        zip.write(buffer, 0, read);
                    }
                }
                zip.closeEntry();
            }
        }
        return files.size();
    }

    // 加载一个 PNG，将其缩放到至多 edge x edge（保持纵横比），并重新编码为
    // PNG。Noto Color Emoji 资源是正方形的，因此结果恰好为 TARGET_SIZE。
    private static byte[] downscalePng(Path file, int edge) throws IOException {
        BufferedImage source = ImageIO.read(file.toFile());
        if (source == null) {
            throw new IOException("Unable to decode PNG: " + file);
        }
        int width = source.getWidth();
        int height = source.getHeight();
        if (width <= edge && height <= edge) {
            // 已经足够小，直接原样返回，避免无谓的重新编码。
            try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                 InputStream in = Files.newInputStream(file)) {
                in.transferTo(bytes);
                return bytes.toByteArray();
            }
        }
        BufferedImage scaled = new BufferedImage(edge, edge, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(source.getScaledInstance(edge, edge, Image.SCALE_SMOOTH), 0, 0, null);
        g.dispose();
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (!ImageIO.write(scaled, "PNG", bytes)) {
                throw new IOException("No PNG writer available for " + file);
            }
            return bytes.toByteArray();
        }
    }

    private void runCommand(List<String> command) throws IOException, InterruptedException {
        System.out.println("$ " + String.join(" ", command));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(rootDir.toFile());
        builder.inheritIO();
        int exitCode = builder.start().waitFor();
        if (exitCode != 0) {
            throw new IOException("Command exited with " + exitCode + ": " + String.join(" ", command));
        }
    }

    private static void deleteRecursive(Path path) {
        if (!Files.exists(path)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(path)) {
            stream.sorted(Comparator.reverseOrder()).forEach(child -> {
                try {
                    Files.deleteIfExists(child);
                } catch (IOException ignored) {
                    // 尽力清理临时目录。
                }
            });
        } catch (IOException ignored) {
            // 尽力清理临时目录。
        }
    }
}
