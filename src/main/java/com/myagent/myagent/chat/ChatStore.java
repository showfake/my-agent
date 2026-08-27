package com.myagent.myagent.chat;

import com.myagent.myagent.config.AppPaths;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 基于单个 SQLite 文件的持久化聊天存储。
 *
 * <p>连接策略：在构造器中打开一个长期存活的 {@link Connection}，并在每个方法中复用。
 * SQLite 以文件为后端，本就会串行化写入者，因此每次调用都新建连接只会在每次查询之上
 * 额外叠加驱动/原生类库的预热以及
 * {@code pragma foreign_keys = on} 的往返开销。
 *
 * <p>并发控制：使用单个 {@link ReentrantLock} 保护每个涉及数据库访问的方法。我们
 * 选择它而非 {@code synchronized}，是因为入口方法会以有界的
 * {@code tryLock} 超时（见 {@link LockGuard}）去获取锁，并在获取失败时立即抛出异常，而不是
 * 让 JavaFX 线程无限期阻塞。该锁是可重入的，因此一个调用另一个公共方法（或私有辅助方法）的
 * 公共方法只需重新进入同一个监视器即可。
 */
public class ChatStore implements AutoCloseable, ConversationRepository {
    private static final Logger LOGGER = Logger.getLogger(ChatStore.class.getName());

    /** 入口方法在放弃前等待存储锁的最长时间。 */
    private static final long LOCK_TIMEOUT_SECONDS = 5;

    public static final String DEFAULT_WORKSPACE_ID = "default-workspace";
    public static final String DEFAULT_WORK_DIRECTORY_ID = "default-history-directory";

    private static final String DEFAULT_WORKSPACE_NAME = "My Agent";
    private static final String DEFAULT_WORK_DIRECTORY_NAME = "My Agent";

    private final Path databaseFile;

    /**
     * 由所有方法共享的单个连接。在构造器中打开一次，并在
     * {@link #close()} 中关闭。
     */
    private final Connection connection;

    /**
     * 串行化所有数据库访问。使用 {@link ReentrantLock}（而非 {@code synchronized}），使入口方法
     * 可以超时而非永远阻塞 UI 线程。
     */
    private final ReentrantLock lock = new ReentrantLock();

    public ChatStore() {
        this(AppPaths.storageDirectory().resolve("my-agent.db"));
    }

    public ChatStore(Path databaseFile) {
        this.databaseFile = databaseFile;
        ensureStorageDirectory(databaseFile);
        this.connection = openConnection();
        initialize();
    }

    public Path databaseFile() {
        return databaseFile;
    }

    /**
     * 关闭共享连接。必须在应用关闭时恰好调用一次。
     */
    @Override
    public void close() {
        try {
            connection.close();
        } catch (SQLException exception) {
            LOGGER.log(Level.WARNING, "Unable to close chat database", exception);
        }
    }

    /**
     * 在构造时获取存储锁，并在 {@link #close()} 中释放。通过
     * try-with-resources 使用，以确保锁始终会被释放，即使方法抛出异常。若锁
     * 无法在 {@link #LOCK_TIMEOUT_SECONDS} 内获取（例如另一个线程被卡住），
     * 则构造会抛出异常，而非无限期阻塞调用方。
     */
    private final class LockGuard implements AutoCloseable {
        LockGuard() {
            try {
                if (!lock.tryLock(LOCK_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out acquiring chat database lock");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while acquiring chat database lock", exception);
            }
        }

        @Override
        public void close() {
            lock.unlock();
        }
    }

    public WorkspaceSummary defaultWorkspace() {
        try (LockGuard ignored = new LockGuard()) {
            return findWorkspace(DEFAULT_WORKSPACE_ID)
                    .orElseGet(() -> listWorkspaces().getFirst());
        }
    }

    public WorkDirectorySummary defaultWorkDirectory(String workspaceId) {
        try (LockGuard ignored = new LockGuard()) {
            String effectiveWorkspaceId = normalizeId(workspaceId, DEFAULT_WORKSPACE_ID);
            return findWorkDirectory(DEFAULT_WORK_DIRECTORY_ID)
                    .filter(directory -> effectiveWorkspaceId.equals(directory.workspaceId()))
                    .orElseGet(() -> listWorkDirectories(effectiveWorkspaceId).getFirst());
        }
    }

    public WorkspaceSummary createWorkspace(String name) {
        try (LockGuard ignored = new LockGuard()) {
            String id = UUID.randomUUID().toString();
            Instant now = Instant.now();
            String normalizedName = normalizeTitle(name, DEFAULT_WORKSPACE_NAME);
            try {
                Sql.executeUpdate(connection, WorkspaceSql.INSERT, id, normalizedName, now, now);
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to create workspace", exception);
            }
            ensureDefaultDirectory(id, DEFAULT_WORK_DIRECTORY_NAME);
            return new WorkspaceSummary(id, normalizedName, now, now);
        }
    }

    public Optional<WorkspaceSummary> findWorkspace(String workspaceId) {
        try (LockGuard ignored = new LockGuard()) {
            try {
                List<WorkspaceSummary> matches =
                        Sql.query(connection, WorkspaceSql.SELECT_BY_ID, rs -> readWorkspace(rs), workspaceId);
                if (!matches.isEmpty()) {
                    return Optional.of(matches.getFirst());
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to load workspace " + workspaceId, exception);
            }
            return Optional.empty();
        }
    }

    public List<WorkspaceSummary> listWorkspaces() {
        try (LockGuard ignored = new LockGuard()) {
            return Sql.query(connection, WorkspaceSql.LIST, rs -> readWorkspace(rs));
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to list workspaces", exception);
        }
    }

    public WorkDirectorySummary addWorkDirectory(String workspaceId, Path path, String displayName) {
        try (LockGuard ignored = new LockGuard()) {
            String effectiveWorkspaceId = normalizeId(workspaceId, DEFAULT_WORKSPACE_ID);
            String normalizedPath = normalizePath(path);
            String normalizedName = normalizeTitle(displayName, fileNameOrDefault(path, DEFAULT_WORK_DIRECTORY_NAME));
            Instant now = Instant.now();

            Optional<WorkDirectorySummary> existing = findWorkDirectoryByPath(effectiveWorkspaceId, normalizedPath);
            if (existing.isPresent()) {
                unarchiveWorkDirectory(existing.get().id());
                updateWorkDirectoryName(existing.get().id(), normalizedName);
                return findWorkDirectory(existing.get().id()).orElseThrow();
            }

            String id = UUID.randomUUID().toString();
            try {
                Sql.executeUpdate(connection, WorkDirectorySql.INSERT,
                        id, effectiveWorkspaceId, normalizedName, normalizedPath, now, now);
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to add work directory", exception);
            }
            touchWorkspace(effectiveWorkspaceId, now);
            return findWorkDirectory(id).orElseThrow();
        }
    }

    public Optional<WorkDirectorySummary> findWorkDirectory(String workDirectoryId) {
        try (LockGuard ignored = new LockGuard()) {
            List<WorkDirectorySummary> matches =
                    Sql.query(connection, WorkDirectorySql.SELECT_BY_ID, rs -> readWorkDirectory(rs), workDirectoryId);
            if (!matches.isEmpty()) {
                return Optional.of(matches.getFirst());
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to load work directory " + workDirectoryId, exception);
        }
        return Optional.empty();
    }

    public List<WorkDirectorySummary> listWorkDirectories(String workspaceId) {
        try (LockGuard ignored = new LockGuard()) {
            return Sql.query(connection, WorkDirectorySql.LIST_BY_WORKSPACE,
                    rs -> readWorkDirectory(rs), normalizeId(workspaceId, DEFAULT_WORKSPACE_ID));
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to list work directories", exception);
        }
    }

    public void updateWorkDirectoryName(String workDirectoryId, String name) {
        try (LockGuard ignored = new LockGuard()) {
            Sql.executeUpdate(connection, WorkDirectorySql.UPDATE_NAME,
                    normalizeTitle(name, DEFAULT_WORK_DIRECTORY_NAME), Instant.now(), workDirectoryId);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to rename work directory", exception);
        }
    }

    public void updateWorkspaceName(String workspaceId, String name) {
        try (LockGuard ignored = new LockGuard()) {
            Sql.executeUpdate(connection, WorkspaceSql.UPDATE_NAME,
                    normalizeTitle(name, DEFAULT_WORKSPACE_NAME), Instant.now(),
                    normalizeId(workspaceId, DEFAULT_WORKSPACE_ID));
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to rename workspace", exception);
        }
    }

    public void updateWorkDirectoryPinned(String workDirectoryId, boolean pinned) {
        try (LockGuard ignored = new LockGuard()) {
            Sql.executeUpdate(connection, WorkDirectorySql.UPDATE_PINNED,
                    pinned, Instant.now(), workDirectoryId);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to update work directory pin state", exception);
        }
    }

    public void archiveWorkDirectory(String workDirectoryId) {
        if (workDirectoryId == null || workDirectoryId.isBlank()) {
            return;
        }
        try (LockGuard ignored = new LockGuard()) {
            archiveWorkDirectoryLocked(workDirectoryId);
        }
    }

    public void archiveWorkspace(String workspaceId) {
        if (workspaceId == null || workspaceId.isBlank() || DEFAULT_WORKSPACE_ID.equals(workspaceId)) {
            return;
        }
        try (LockGuard ignored = new LockGuard()) {
            archiveWorkspaceLocked(workspaceId);
        }
    }

    public ConversationSummary createConversation(String defaultTitle) {
        WorkDirectorySummary directory = defaultWorkDirectory(DEFAULT_WORKSPACE_ID);
        return createConversation(defaultTitle, directory.workspaceId(), directory.id());
    }

    public ConversationSummary createConversation(String defaultTitle, String workspaceId, String workDirectoryId) {
        try (LockGuard ignored = new LockGuard()) {
            String id = UUID.randomUUID().toString();
            Instant now = Instant.now();
            String title = normalizeTitle(defaultTitle, "New Chat");
            WorkDirectorySummary directory = findWorkDirectory(workDirectoryId)
                    .filter(candidate -> candidate.archivedAt() == null)
                    .orElseGet(() -> defaultWorkDirectory(workspaceId));
            Sql.executeUpdate(connection, ConversationSql.INSERT,
                    id, directory.workspaceId(), directory.id(), title, now, now);
            touchDirectoryAndWorkspace(directory.id(), now);
            return new ConversationSummary(id, directory.workspaceId(), directory.id(), title, false, false, null, now, now);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to create conversation", exception);
        }
    }

    public Optional<ConversationSummary> findConversation(String conversationId) {
        try (LockGuard ignored = new LockGuard()) {
            List<ConversationSummary> matches =
                    Sql.query(connection, ConversationSql.SELECT_BY_ID, rs -> readConversation(rs), conversationId);
            if (!matches.isEmpty()) {
                return Optional.of(matches.getFirst());
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to load conversation " + conversationId, exception);
        }
        return Optional.empty();
    }

    public List<ConversationSummary> listConversations() {
        return listConversations(null);
    }

    public List<ConversationSummary> listConversations(String workDirectoryId) {
        try (LockGuard ignored = new LockGuard()) {
            if (workDirectoryId == null || workDirectoryId.isBlank()) {
                return Sql.query(connection, ConversationSql.LIST_ALL, rs -> readConversation(rs));
            }
            return Sql.query(connection, ConversationSql.LIST_BY_DIRECTORY,
                    rs -> readConversation(rs), workDirectoryId);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to list conversations", exception);
        }
    }

    public List<ConversationSummary> listConversationsByWorkspace(String workspaceId) {
        try (LockGuard ignored = new LockGuard()) {
            return Sql.query(connection, ConversationSql.LIST_BY_WORKSPACE,
                    rs -> readConversation(rs), normalizeId(workspaceId, DEFAULT_WORKSPACE_ID));
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to list workspace conversations", exception);
        }
    }

    /**
     * 列出从顶层聊天入口创建的普通聊天。默认的虚拟目录
     * 是其稳定的归属边界；项目和命名工作区的会话仍归属于
     * 项目，因此不会在“最近”中重复出现。
     */
    public List<ConversationSummary> listRecentConversations() {
        try (LockGuard ignored = new LockGuard()) {
            return Sql.query(connection, ConversationSql.LIST_RECENT,
                    rs -> readConversation(rs), DEFAULT_WORK_DIRECTORY_ID);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to list recent conversations", exception);
        }
    }

    public void updateConversationPinned(String conversationId, boolean pinned) {
        if (conversationId == null || conversationId.isBlank()) {
            return;
        }
        try (LockGuard ignored = new LockGuard()) {
            Instant now = Instant.now();
            try {
                connection.setAutoCommit(false);
                Sql.executeUpdate(connection, ConversationSql.UPDATE_PINNED, pinned, now, conversationId);
                touchConversationParents(connection, conversationId, now);
                connection.commit();
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to update conversation pin state", exception);
            } finally {
                restoreAutoCommit();
            }
        }
    }

    public void archiveConversation(String conversationId) {
        if (conversationId == null || conversationId.isBlank()) {
            return;
        }
        try (LockGuard ignored = new LockGuard()) {
            Instant now = Instant.now();
            try {
                connection.setAutoCommit(false);
                Sql.executeUpdate(connection, ConversationSql.ARCHIVE, now, now, conversationId);
                touchConversationParents(connection, conversationId, now);
                connection.commit();
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to archive conversation", exception);
            } finally {
                restoreAutoCommit();
            }
        }
    }

    /**
     * 永久删除默认“最近”目录中的会话及其消息。调用方必须先完成用户确认；
     * 这里再次限定目录和未归档状态，避免模型拿任意会话 ID 越权删除项目历史。
     */
    public int deleteRecentConversations(Collection<String> conversationIds) {
        if (conversationIds == null || conversationIds.isEmpty()) {
            return 0;
        }
        List<String> ids = conversationIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .toList();
        if (ids.isEmpty()) {
            return 0;
        }
        try (LockGuard ignored = new LockGuard()) {
            try {
                connection.setAutoCommit(false);
                int deleted = 0;
                for (String id : ids) {
                    deleted += Sql.executeUpdate(connection, ConversationSql.DELETE_RECENT_BY_ID,
                            id, DEFAULT_WORK_DIRECTORY_ID);
                }
                connection.commit();
                return deleted;
            } catch (SQLException exception) {
                rollbackQuietly();
                throw new IllegalStateException("Unable to permanently delete recent conversations", exception);
            } finally {
                restoreAutoCommit();
            }
        }
    }

    public StoredChatMessage addMessage(String conversationId, String role, String modelText, String visibleText) {
        try (LockGuard ignored = new LockGuard()) {
            Instant now = Instant.now();
            try {
                connection.setAutoCommit(false);
                long messageId;
                try (PreparedStatement statement = connection.prepareStatement(MessageSql.INSERT, Statement.RETURN_GENERATED_KEYS)) {
                    Sql.setParams(statement, conversationId, role, safeText(modelText), safeText(visibleText), now);
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("SQLite did not return a message id");
                        }
                        messageId = keys.getLong(1);
                    }
                }
                touchConversation(connection, conversationId, now);
                connection.commit();
                return new StoredChatMessage(
                        messageId,
                        conversationId,
                        role,
                        safeText(modelText),
                        safeText(visibleText),
                        now);
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to add chat message", exception);
            } finally {
                restoreAutoCommit();
            }
        }
    }

    public List<StoredChatMessage> listMessages(String conversationId) {
        try (LockGuard ignored = new LockGuard()) {
            return Sql.query(connection, MessageSql.LIST_BY_CONVERSATION, rs -> new StoredChatMessage(
                    rs.getLong("id"),
                    rs.getString("conversation_id"),
                    rs.getString("role"),
                    rs.getString("model_text"),
                    rs.getString("visible_text"),
                    Instant.parse(rs.getString("created_at"))), conversationId);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to list chat messages", exception);
        }
    }

    public void updateConversationTitle(String conversationId, String title) {
        try (LockGuard ignored = new LockGuard()) {
            Instant now = Instant.now();
            try {
                connection.setAutoCommit(false);
                Sql.executeUpdate(connection, ConversationSql.UPDATE_TITLE,
                        normalizeTitle(title, "New Chat"), now, conversationId);
                touchConversationParents(connection, conversationId, now);
                connection.commit();
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to update conversation title", exception);
            } finally {
                restoreAutoCommit();
            }
        }
    }

    // ----- 内部方法，调用入口方法时已持有锁 -----

    private void initialize() {
        try (LockGuard ignored = new LockGuard()) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("pragma foreign_keys = on");
                statement.executeUpdate(SchemaSql.CREATE_WORKSPACES);
                statement.executeUpdate(SchemaSql.CREATE_WORK_DIRECTORIES);
                statement.executeUpdate(SchemaSql.CREATE_CONVERSATIONS);
                addMissingConversationColumns();
                addMissingWorkspaceColumns();
                statement.executeUpdate(SchemaSql.CREATE_MESSAGES);
                statement.executeUpdate(SchemaSql.CREATE_IDX_CONVERSATIONS_UPDATED_AT);
                statement.executeUpdate(SchemaSql.CREATE_IDX_CONVERSATIONS_WORK_DIRECTORY);
                statement.executeUpdate(SchemaSql.CREATE_IDX_CONVERSATIONS_RECENT);
                statement.executeUpdate(SchemaSql.CREATE_IDX_WORK_DIRECTORIES_WORKSPACE);
                statement.executeUpdate(SchemaSql.CREATE_IDX_MESSAGES_CONVERSATION_ORDER);
                ensureDefaultRecords();
                // 旧版本只有一个扁平的 conversations 表。将这些行分配到
                // 默认工作区目录，使已有聊天在新层级结构下得以保留。
                migrateLegacyConversations();
            } catch (SQLException exception) {
                throw new IllegalStateException("Unable to initialize chat database", exception);
            }
        }
    }

    private static void ensureStorageDirectory(Path databaseFile) {
        Path parent = databaseFile.getParent();
        if (parent == null) {
            return;
        }
        try {
            // SQLite 无法在缺失的父目录下打开数据库，因此在
            // DriverManager 尝试首次连接前先准备好存储路径。
            java.nio.file.Files.createDirectories(parent);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to create chat storage directory", exception);
        }
    }

    private Connection openConnection() {
        try {
            Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databaseFile);
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("pragma foreign_keys = on");
            }
            return connection;
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to open chat database", exception);
        }
    }

    private void addMissingConversationColumns() throws SQLException {
        Set<String> columns = tableColumns("conversations");
        try (Statement statement = connection.createStatement()) {
            if (!columns.contains("workspace_id")) {
                statement.executeUpdate(SchemaSql.ADD_CONVERSATION_COLUMN + "workspace_id text");
            }
            if (!columns.contains("work_directory_id")) {
                statement.executeUpdate(SchemaSql.ADD_CONVERSATION_COLUMN + "work_directory_id text");
            }
            if (!columns.contains("archived_at")) {
                statement.executeUpdate(SchemaSql.ADD_CONVERSATION_COLUMN + "archived_at text");
            }
            if (!columns.contains("pinned")) {
                statement.executeUpdate(SchemaSql.ADD_CONVERSATION_COLUMN + "pinned integer not null default 0");
            }
        }
    }

    private void addMissingWorkspaceColumns() throws SQLException {
        Set<String> columns = tableColumns("workspaces");
        if (!columns.contains("archived_at")) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate(SchemaSql.ADD_WORKSPACE_COLUMN + "archived_at text");
            }
        }
    }

    private Set<String> tableColumns(String tableName) throws SQLException {
        Set<String> columns = new HashSet<>();
        try (PreparedStatement statement = connection.prepareStatement("pragma table_info(" + tableName + ")");
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                columns.add(resultSet.getString("name").toLowerCase(Locale.ROOT));
            }
        }
        return columns;
    }

    private void ensureDefaultRecords() throws SQLException {
        Instant now = Instant.now();
        Sql.executeUpdate(connection, WorkspaceSql.INSERT_IGNORE_DEFAULT,
                DEFAULT_WORKSPACE_ID, DEFAULT_WORKSPACE_NAME, now, now);
        Sql.executeUpdate(connection, WorkDirectorySql.INSERT_IGNORE_DEFAULT,
                DEFAULT_WORK_DIRECTORY_ID, DEFAULT_WORKSPACE_ID, DEFAULT_WORK_DIRECTORY_NAME, now, now);
    }

    private void migrateLegacyConversations() throws SQLException {
        Sql.executeUpdate(connection, SchemaSql.MIGRATE_LEGACY_CONVERSATIONS,
                DEFAULT_WORKSPACE_ID, DEFAULT_WORK_DIRECTORY_ID);
    }

    private void ensureDefaultDirectory(String workspaceId, String name) {
        Instant now = Instant.now();
        String id = UUID.randomUUID().toString();
        try {
            Sql.executeUpdate(connection, WorkDirectorySql.INSERT_DFLT,
                    id, normalizeId(workspaceId, DEFAULT_WORKSPACE_ID),
                    normalizeTitle(name, DEFAULT_WORK_DIRECTORY_NAME), now, now);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to create default work directory", exception);
        }
    }

    private Optional<WorkDirectorySummary> findWorkDirectoryByPath(String workspaceId, String normalizedPath) {
        try {
            List<WorkDirectorySummary> matches =
                    Sql.query(connection, WorkDirectorySql.SELECT_BY_PATH, rs -> readWorkDirectory(rs), workspaceId, normalizedPath);
            if (!matches.isEmpty()) {
                return Optional.of(matches.getFirst());
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to find work directory by path", exception);
        }
        return Optional.empty();
    }

    private void unarchiveWorkDirectory(String workDirectoryId) {
        Instant now = Instant.now();
        try {
            connection.setAutoCommit(false);
            Sql.executeUpdate(connection, WorkDirectorySql.UNARCHIVE, now, workDirectoryId);
            Sql.executeUpdate(connection, WorkDirectorySql.UNARCHIVE_CONVERSATIONS, now, workDirectoryId);
            connection.commit();
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to restore work directory", exception);
        } finally {
            restoreAutoCommit();
        }
    }

    private void archiveWorkDirectoryLocked(String workDirectoryId) {
        Instant now = Instant.now();
        try {
            connection.setAutoCommit(false);
            // “移除”是有意为之的软归档：目录及其聊天会从
            // 工作区树中消失，但若再次添加同一文件夹仍可恢复。
            Sql.executeUpdate(connection, WorkDirectorySql.ARCHIVE, now, now, workDirectoryId);
            Sql.executeUpdate(connection, ConversationSql.ARCHIVE_BY_DIRECTORY, now, now, workDirectoryId);
            connection.commit();
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to archive work directory", exception);
        } finally {
            restoreAutoCommit();
        }
    }

    private void archiveWorkspaceLocked(String workspaceId) {
        Instant now = Instant.now();
        try {
            connection.setAutoCommit(false);
            Sql.executeUpdate(connection, WorkspaceSql.ARCHIVE, now, now, workspaceId);
            Sql.executeUpdate(connection, WorkDirectorySql.ARCHIVE_BY_WORKSPACE, now, now, workspaceId);
            Sql.executeUpdate(connection, ConversationSql.ARCHIVE_BY_WORKSPACE, now, now, workspaceId);
            connection.commit();
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to archive workspace", exception);
        } finally {
            restoreAutoCommit();
        }
    }

    private WorkspaceSummary readWorkspace(ResultSet resultSet) throws SQLException {
        return new WorkspaceSummary(
                resultSet.getString("id"),
                resultSet.getString("name"),
                Instant.parse(resultSet.getString("created_at")),
                Instant.parse(resultSet.getString("updated_at")));
    }

    private WorkDirectorySummary readWorkDirectory(ResultSet resultSet) throws SQLException {
        return new WorkDirectorySummary(
                resultSet.getString("id"),
                resultSet.getString("workspace_id"),
                resultSet.getString("name"),
                resultSet.getString("path"),
                resultSet.getInt("pinned") != 0,
                resultSet.getInt("virtual") != 0,
                parseNullableInstant(resultSet.getString("archived_at")),
                Instant.parse(resultSet.getString("created_at")),
                Instant.parse(resultSet.getString("updated_at")),
                resultSet.getInt("conversation_count"),
                Instant.parse(resultSet.getString("activity_at")));
    }

    private ConversationSummary readConversation(ResultSet resultSet) throws SQLException {
        return new ConversationSummary(
                resultSet.getString("id"),
                resultSet.getString("workspace_id"),
                resultSet.getString("work_directory_id"),
                resultSet.getString("title"),
                resultSet.getInt("title_generated") != 0,
                resultSet.getInt("pinned") != 0,
                parseNullableInstant(resultSet.getString("archived_at")),
                Instant.parse(resultSet.getString("created_at")),
                Instant.parse(resultSet.getString("updated_at")));
    }

    private void touchConversation(Connection connection, String conversationId, Instant now) throws SQLException {
        Sql.executeUpdate(connection, ConversationSql.TOUCH, now, conversationId);
        touchConversationParents(connection, conversationId, now);
    }

    private void touchConversationParents(Connection connection, String conversationId, Instant now) throws SQLException {
        List<String[]> parents = Sql.query(connection, ConversationSql.SELECT_PARENT_KEYS,
                rs -> new String[]{rs.getString("work_directory_id"), rs.getString("workspace_id")}, conversationId);
        if (!parents.isEmpty()) {
            String[] keys = parents.getFirst();
            touchDirectory(connection, keys[0], now);
            touchWorkspace(connection, keys[1], now);
        }
    }

    private void touchDirectoryAndWorkspace(String workDirectoryId, Instant now) {
        try {
            touchDirectory(connection, workDirectoryId, now);
            Optional<WorkDirectorySummary> directory = findWorkDirectory(workDirectoryId);
            if (directory.isPresent()) {
                touchWorkspace(connection, directory.get().workspaceId(), now);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to touch work directory", exception);
        }
    }

    private void touchDirectory(Connection connection, String workDirectoryId, Instant now) throws SQLException {
        if (workDirectoryId == null || workDirectoryId.isBlank()) {
            return;
        }
        Sql.executeUpdate(connection, WorkDirectorySql.UPDATE_TOUCH, now, workDirectoryId);
    }

    private void touchWorkspace(String workspaceId, Instant now) {
        if (workspaceId == null || workspaceId.isBlank()) {
            return;
        }
        try {
            touchWorkspace(connection, workspaceId, now);
        } catch (SQLException exception) {
            throw new IllegalStateException("Unable to touch workspace", exception);
        }
    }

    private void touchWorkspace(Connection connection, String workspaceId, Instant now) throws SQLException {
        if (workspaceId == null || workspaceId.isBlank()) {
            return;
        }
        Sql.executeUpdate(connection, WorkspaceSql.UPDATE_TOUCH, now, workspaceId);
    }

    /**
     * 在事务块结束后恢复自动提交，吞掉失败是因为调用方的
     * 异常（若有）才是关键。若不恢复自动提交会污染之后
     * 的每条语句，因此我们仍会尽力将其重置。
     */
    private void restoreAutoCommit() {
        try {
            connection.setAutoCommit(true);
        } catch (SQLException ignored) {
            // 尽力而为：下一次加锁的方法会重新尝试并暴露真正的错误
        }
    }

    private void rollbackQuietly() {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // 保留原始删除异常；连接状态会在 finally 中恢复。
        }
    }

    private Instant parseNullableInstant(String value) {
        return value == null || value.isBlank() ? null : Instant.parse(value);
    }

    private String normalizeId(String id, String fallback) {
        return id == null || id.isBlank() ? fallback : id;
    }

    private String normalizeTitle(String title, String fallback) {
        String normalized = title == null ? "" : title.replace('\n', ' ').replace('\r', ' ').trim();
        return normalized.isEmpty() ? fallback : normalized;
    }

    private String normalizePath(Path path) {
        if (path == null) {
            return "";
        }
        return path.toAbsolutePath().normalize().toString();
    }

    private String fileNameOrDefault(Path path, String fallback) {
        if (path == null || path.getFileName() == null) {
            return fallback;
        }
        return path.getFileName().toString();
    }

    private String safeText(String text) {
        return text == null ? "" : text;
    }
}
