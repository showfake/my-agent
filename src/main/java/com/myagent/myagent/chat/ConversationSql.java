package com.myagent.myagent.chat;

/**
 * 针对 {@code conversations} 表的集中式 SQL。
 *
 * <p>将 DML 集中放在此处（而非内联在 {@link ChatStore} 中）可使架构变更
 * 只需改动单个文件，并让数据访问方法专注于流程而非字面量。
 */
final class ConversationSql {

    private ConversationSql() {
    }

    static final String INSERT =
            "insert into conversations(id, workspace_id, work_directory_id, title, title_generated, pinned, archived_at, created_at, updated_at)\n" +
            "values (?, ?, ?, ?, 0, 0, null, ?, ?)";

    static final String SELECT_BY_ID =
            "select id, workspace_id, work_directory_id, title, title_generated, pinned, archived_at, created_at, updated_at\n" +
            "from conversations\n" +
            "where id = ?";

    static final String LIST_ALL =
            "select id, workspace_id, work_directory_id, title, title_generated, pinned, archived_at, created_at, updated_at\n" +
            "from conversations\n" +
            "where archived_at is null\n" +
            "order by updated_at desc, created_at desc";

    static final String LIST_BY_DIRECTORY =
            "select id, workspace_id, work_directory_id, title, title_generated, pinned, archived_at, created_at, updated_at\n" +
            "from conversations\n" +
            "where work_directory_id = ? and archived_at is null\n" +
            "order by updated_at desc, created_at desc";

    static final String LIST_BY_WORKSPACE =
            "select id, workspace_id, work_directory_id, title, title_generated, pinned, archived_at, created_at, updated_at\n" +
            "from conversations\n" +
            "where workspace_id = ? and archived_at is null\n" +
            "order by updated_at desc, created_at desc";

    static final String LIST_RECENT =
            "select id, workspace_id, work_directory_id, title, title_generated, pinned, archived_at, created_at, updated_at\n" +
            "from conversations c\n" +
            "where c.archived_at is null\n" +
            "  and c.work_directory_id = ?\n" +
            "order by c.pinned desc, c.updated_at desc, c.created_at desc";

    static final String UPDATE_PINNED =
            "update conversations set pinned = ?, updated_at = ? where id = ? and archived_at is null";

    static final String ARCHIVE =
            "update conversations set archived_at = ?, updated_at = ? where id = ?";

    static final String DELETE_RECENT_BY_ID =
            "delete from conversations where id = ? and work_directory_id = ? and archived_at is null";

    static final String ARCHIVE_BY_WORKSPACE =
            "update conversations set archived_at = ?, updated_at = ? " +
            "where workspace_id = ? and archived_at is null";

    static final String ARCHIVE_BY_DIRECTORY =
            "update conversations set archived_at = ?, updated_at = ? " +
            "where work_directory_id = ? and archived_at is null";

    static final String UPDATE_TITLE =
            "update conversations set title = ?, title_generated = 1, updated_at = ? where id = ?";

    static final String TOUCH =
            "update conversations set updated_at = ? where id = ?";

    static final String SELECT_PARENT_KEYS =
            "select workspace_id, work_directory_id from conversations where id = ?";
}
