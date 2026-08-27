package com.myagent.myagent.chat;

/**
 * 针对 {@code work_directories} 表的集中式 SQL。
 *
 * <p>将 DML 集中放在此处（而非内联在 {@link ChatStore} 中）可使架构变更
 * 只需改动单个文件，并让数据访问方法专注于流程而非字面量。
 */
final class WorkDirectorySql {

    private WorkDirectorySql() {
    }

    // 目录列表的共享投影：conversation_count / activity_at
    // 这两个聚合来自与 conversations 的连接，因此需让使用它的两处 select 保持一致。
    static final String DIRECTORY_PROJECTION =
            "d.id, d.workspace_id, d.name, d.path, d.pinned, d.virtual, d.archived_at,\n" +
            "       d.created_at, d.updated_at,\n" +
            "       count(c.id) as conversation_count,\n" +
            "       coalesce(max(c.updated_at), d.updated_at) as activity_at";

    static final String INSERT_DFLT =
            "insert into work_directories(id, workspace_id, name, path, pinned, virtual, archived_at, created_at, updated_at)\n" +
            "values (?, ?, ?, null, 0, 1, null, ?, ?)";

    static final String INSERT_IGNORE_DEFAULT =
            "insert or ignore into work_directories(id, workspace_id, name, path, pinned, virtual, archived_at, created_at, updated_at)\n" +
            "values (?, ?, ?, null, 0, 1, null, ?, ?)";

    static final String INSERT =
            "insert into work_directories(id, workspace_id, name, path, pinned, virtual, archived_at, created_at, updated_at)\n" +
            "values (?, ?, ?, ?, 0, 0, null, ?, ?)";

    static final String SELECT_BY_ID =
            "select " + DIRECTORY_PROJECTION + "\n" +
            "from work_directories d\n" +
            "left join conversations c on c.work_directory_id = d.id and c.archived_at is null\n" +
            "where d.id = ?\n" +
            "group by d.id";

    static final String LIST_BY_WORKSPACE =
            "select " + DIRECTORY_PROJECTION + "\n" +
            "from work_directories d\n" +
            "left join conversations c on c.work_directory_id = d.id and c.archived_at is null\n" +
            "where d.workspace_id = ? and d.archived_at is null\n" +
            "group by d.id\n" +
            "order by d.pinned desc, activity_at desc, d.created_at desc";

    static final String SELECT_BY_PATH =
            "select " + DIRECTORY_PROJECTION + "\n" +
            "from work_directories d\n" +
            "left join conversations c on c.work_directory_id = d.id and c.archived_at is null\n" +
            "where d.workspace_id = ? and d.path = ?\n" +
            "group by d.id";

    static final String UPDATE_NAME =
            "update work_directories set name = ?, updated_at = ? where id = ?";

    static final String UPDATE_PINNED =
            "update work_directories set pinned = ?, updated_at = ? where id = ?";

    static final String ARCHIVE =
            "update work_directories set archived_at = ?, updated_at = ? where id = ?";

    static final String ARCHIVE_BY_WORKSPACE =
            "update work_directories set archived_at = ?, updated_at = ? " +
            "where workspace_id = ? and archived_at is null";

    static final String UNARCHIVE =
            "update work_directories set archived_at = null, updated_at = ? where id = ?";

    static final String UNARCHIVE_CONVERSATIONS =
            "update conversations set archived_at = null, updated_at = ? where work_directory_id = ?";

    static final String UPDATE_TOUCH =
            "update work_directories set updated_at = ? where id = ?";
}
