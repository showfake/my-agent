package com.myagent.myagent.chat;

/**
 * 针对 {@code workspaces} 表的集中式 SQL。
 *
 * <p>将 DML 集中放在此处（而非内联在 {@link ChatStore} 中）可使架构变更
 * 只需改动单个文件，并让数据访问方法专注于流程而非字面量。
 */
final class WorkspaceSql {

    private WorkspaceSql() {
    }

    static final String INSERT =
            "insert into workspaces(id, name, created_at, updated_at) values (?, ?, ?, ?)";

    static final String SELECT_BY_ID =
            "select id, name, created_at, updated_at " +
            "from workspaces " +
            "where id = ? and archived_at is null";

    static final String LIST =
            "select id, name, created_at, updated_at " +
            "from workspaces " +
            "where archived_at is null " +
            "order by updated_at desc, created_at desc";

    static final String UPDATE_NAME =
            "update workspaces set name = ?, updated_at = ? " +
            "where id = ? and archived_at is null";

    static final String INSERT_IGNORE_DEFAULT =
            "insert or ignore into workspaces(id, name, created_at, updated_at) values (?, ?, ?, ?)";

    static final String ARCHIVE =
            "update workspaces set archived_at = ?, updated_at = ? where id = ?";

    static final String UPDATE_TOUCH =
            "update workspaces set updated_at = ? where id = ?";
}
