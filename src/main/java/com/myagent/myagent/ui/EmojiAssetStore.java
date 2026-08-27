package com.myagent.myagent.ui;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Provides random access to the bundled Noto emoji archive.
 *
 * <p>Development runs normally expose the archive as a regular classpath file,
 * while native packages place it beside the application jar. Older packages may
 * still contain the archive inside the jar; that layout is materialized once to
 * a temporary file so individual emoji never trigger another sequential scan.
 */
final class EmojiAssetStore {
    static final String CLASSPATH_ARCHIVE = "/com/myagent/myagent/emoji/noto/noto-emoji.zip";
    static final String EXTERNAL_ARCHIVE = "emoji/noto-emoji.zip";

    private static final EmojiAssetStore INSTANCE = open();

    private final ZipFile archive;

    private EmojiAssetStore(ZipFile archive) {
        this.archive = archive;
    }

    static boolean contains(String resourceName) {
        return INSTANCE.archive.getEntry(resourceName) != null;
    }

    static byte[] read(String resourceName) {
        ZipEntry entry = INSTANCE.archive.getEntry(resourceName);
        if (entry == null) {
            return null;
        }
        try (InputStream in = INSTANCE.archive.getInputStream(entry)) {
            return in.readAllBytes();
        } catch (IOException exception) {
            return null;
        }
    }

    private static EmojiAssetStore open() {
        try {
            Path externalArchive = externalArchivePath();
            if (externalArchive != null && Files.isRegularFile(externalArchive)) {
                return new EmojiAssetStore(new ZipFile(externalArchive.toFile()));
            }

            URL resource = EmojiAssetStore.class.getResource(CLASSPATH_ARCHIVE);
            if (resource == null) {
                return emptyStore();
            }
            if ("file".equalsIgnoreCase(resource.getProtocol())) {
                return new EmojiAssetStore(new ZipFile(Path.of(resource.toURI()).toFile()));
            }

            // A nested ZIP cannot be opened with ZipFile directly. Pay the extraction
            // cost once for legacy/portable jars, then keep central-directory lookup.
            Path temporaryArchive = Files.createTempFile("my-agent-emoji-", ".zip");
            temporaryArchive.toFile().deleteOnExit();
            try (InputStream in = resource.openStream()) {
                Files.copy(in, temporaryArchive, StandardCopyOption.REPLACE_EXISTING);
            }
            return new EmojiAssetStore(new ZipFile(temporaryArchive.toFile()));
        } catch (Exception exception) {
            return emptyStore();
        }
    }

    private static Path externalArchivePath() {
        try {
            URI location = EmojiAssetStore.class.getProtectionDomain()
                    .getCodeSource()
                    .getLocation()
                    .toURI();
            Path codeSource = Path.of(location).toAbsolutePath().normalize();
            Path appDirectory = Files.isRegularFile(codeSource) ? codeSource.getParent() : codeSource;
            return appDirectory == null ? null : appDirectory.resolve(EXTERNAL_ARCHIVE);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static EmojiAssetStore emptyStore() {
        try {
            Path empty = Files.createTempFile("my-agent-empty-emoji-", ".zip");
            empty.toFile().deleteOnExit();
            try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(empty))) {
                // A valid empty ZIP keeps callers branch-free when resources are absent.
            }
            return new EmojiAssetStore(new ZipFile(empty.toFile()));
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
