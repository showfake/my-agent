package com.myagent.myagent.llm;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.harness.agent.filesystem.AbstractFilesystem;
import io.agentscope.harness.agent.filesystem.model.EditResult;
import io.agentscope.harness.agent.filesystem.model.FileDownloadResponse;
import io.agentscope.harness.agent.filesystem.model.FileUploadResponse;
import io.agentscope.harness.agent.filesystem.model.GlobResult;
import io.agentscope.harness.agent.filesystem.model.GrepResult;
import io.agentscope.harness.agent.filesystem.model.LsResult;
import io.agentscope.harness.agent.filesystem.model.ReadResult;
import io.agentscope.harness.agent.filesystem.model.WriteResult;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 给 Harness 本机文件系统补充真实路径边界。
 *
 * <p>AgentScope ROOTED 模式会阻止普通的 {@code ..} 越界，但规范化路径仍可能经过一个
 * 指向项目外部的符号链接。自动写入模式下宁可拒绝项目内符号链接，也不能让模型借此访问
 * 宿主机其它目录。
 */
final class ScopedProjectFilesystem implements AbstractFilesystem {
    private static final long MAX_READ_BYTES = 1024L * 1024L;
    private final AbstractFilesystem delegate;
    private final Path projectRoot;
    private final Path workspaceRoot;

    ScopedProjectFilesystem(AbstractFilesystem delegate, Path projectRoot, Path workspaceRoot) {
        this.delegate = delegate;
        this.projectRoot = projectRoot.toAbsolutePath().normalize();
        this.workspaceRoot = workspaceRoot.toAbsolutePath().normalize();
    }

    @Override
    public LsResult ls(RuntimeContext context, String path) {
        String error = validate(path);
        return error == null ? delegate.ls(context, path) : LsResult.fail(error);
    }

    @Override
    public ReadResult read(RuntimeContext context, String path, int offset, int limit) {
        String error = validate(path);
        if (error == null) {
            error = validateReadableText(path);
        }
        return error == null ? delegate.read(context, path, offset, limit) : ReadResult.fail(error);
    }

    @Override
    public WriteResult write(RuntimeContext context, String path, String content) {
        String error = validate(path);
        return error == null ? delegate.write(context, path, content) : WriteResult.fail(error);
    }

    @Override
    public EditResult edit(
            RuntimeContext context,
            String path,
            String oldString,
            String newString,
            boolean replaceAll) {
        String error = validate(path);
        return error == null
                ? delegate.edit(context, path, oldString, newString, replaceAll)
                : EditResult.fail(error);
    }

    @Override
    public GrepResult grep(RuntimeContext context, String pattern, String path, String glob) {
        String error = validate(path);
        return error == null ? delegate.grep(context, pattern, path, glob) : GrepResult.fail(error);
    }

    @Override
    public GlobResult glob(RuntimeContext context, String pattern, String path) {
        String error = validate(path);
        return error == null ? delegate.glob(context, pattern, path) : GlobResult.fail(error);
    }

    @Override
    public List<FileUploadResponse> uploadFiles(
            RuntimeContext context,
            List<Map.Entry<String, byte[]>> files) {
        List<FileUploadResponse> rejected = new ArrayList<>();
        for (Map.Entry<String, byte[]> file : files) {
            String error = validate(file.getKey());
            if (error != null) {
                rejected.add(FileUploadResponse.fail(file.getKey(), error));
            }
        }
        return rejected.isEmpty() ? delegate.uploadFiles(context, files) : rejected;
    }

    @Override
    public List<FileDownloadResponse> downloadFiles(RuntimeContext context, List<String> paths) {
        List<FileDownloadResponse> rejected = new ArrayList<>();
        for (String path : paths) {
            String error = validate(path);
            if (error != null) {
                rejected.add(FileDownloadResponse.fail(path, error));
            }
        }
        return rejected.isEmpty() ? delegate.downloadFiles(context, paths) : rejected;
    }

    @Override
    public WriteResult delete(RuntimeContext context, String path) {
        return WriteResult.fail("删除文件未开放");
    }

    @Override
    public WriteResult move(RuntimeContext context, String fromPath, String toPath) {
        return WriteResult.fail("移动或重命名文件未开放");
    }

    @Override
    public boolean exists(RuntimeContext context, String path) {
        return validate(path) == null && delegate.exists(context, path);
    }

    private String validate(String rawPath) {
        String value = rawPath == null || rawPath.isBlank() ? "." : rawPath.strip();
        final Path supplied;
        try {
            supplied = Path.of(value);
        } catch (RuntimeException exception) {
            return "路径格式无效";
        }

        for (Path candidate : candidatePaths(value, supplied)) {
            Path root = candidate.startsWith(workspaceRoot) ? workspaceRoot : projectRoot;
            if (!candidate.startsWith(root)) {
                return "路径超出当前项目范围";
            }

            Path relative = root.relativize(candidate);
            Path cursor = root;
            for (Path segment : relative) {
                cursor = cursor.resolve(segment);
                if (Files.isSymbolicLink(cursor)) {
                    return "为防止越界访问，不允许通过符号链接读写文件";
                }
                if (!Files.exists(cursor)) {
                    break;
                }
            }
        }
        return null;
    }

    private String validateReadableText(String rawPath) {
        Path candidate = candidateFor(rawPath);
        if (!Files.isRegularFile(candidate)) {
            return null;
        }
        try {
            long size = Files.size(candidate);
            if (size > MAX_READ_BYTES) {
                return "文件超过 1MB 读取上限，请读取更小的文件或使用搜索工具定位内容";
            }
            // 文件已经受 1MB 上限约束，因此完整校验不会造成无界内存占用；同时避免
            // 非 UTF-8 字节藏在文件后半段而绕过只检查文件头的实现。
            byte[] content = Files.readAllBytes(candidate);
            for (byte value : content) {
                if (value == 0) {
                    return "二进制文件不能作为文本读取";
                }
            }
            try {
                StandardCharsets.UTF_8.newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(content));
            } catch (CharacterCodingException exception) {
                return "文件不是有效的 UTF-8 文本";
            }
            return null;
        } catch (java.io.IOException exception) {
            return "无法检查文件：" + exception.getMessage();
        }
    }

    private Path candidateFor(String rawPath) {
        String value = rawPath == null || rawPath.isBlank() ? "." : rawPath.strip();
        Path supplied = Path.of(value);
        List<Path> candidates = candidatePaths(value, supplied);
        return candidates.stream().filter(Files::exists).findFirst().orElse(candidates.getFirst());
    }

    private List<Path> candidatePaths(String rawPath, Path supplied) {
        if (supplied.isAbsolute()) {
            Path absolute = supplied.toAbsolutePath().normalize();
            if (absolute.startsWith(workspaceRoot)) {
                return List.of(absolute);
            }
            return List.of(absolute);
        }
        Path workspaceCandidate = workspaceRoot.resolve(supplied).normalize();
        Path projectCandidate = projectRoot.resolve(supplied).normalize();
        // Overlay 读取始终先看 workspace；写入目标则由 ProjectAwareOverlay 根据前缀选择。
        return List.of(workspaceCandidate, projectCandidate);
    }
}
