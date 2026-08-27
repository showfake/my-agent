package com.myagent.myagent.chat;

/**
 * 针对聊天存储的集中式 DDL 与架构迁移 SQL。
 *
 * <p>DDL 使用 {@link java.sql.Statement}（无可绑定参数），因此这些都是供
 * {@code connection.createStatement().executeUpdate(...)} 消费的普通字符串常量。
 * 参数化的迁移语句也放在此处，使所有架构文本集中在一处。
 */
final class SchemaSql {

    private SchemaSql() {
    }

    static final String CREATE_WORKSPACES =
            "create table if not exists workspaces (\n" +
            "  id text primary key,\n" +
            "  name text not null,\n" +
            "  archived_at text,\n" +
            "  created_at text not null,\n" +
            "  updated_at text not null\n" +
            ")";

    static final String CREATE_WORK_DIRECTORIES =
            "create table if not exists work_directories (\n" +
            "  id text primary key,\n" +
            "  workspace_id text not null,\n" +
            "  name text not null,\n" +
            "  path text,\n" +
            "  pinned integer not null default 0,\n" +
            "  virtual integer not null default 0,\n" +
            "  archived_at text,\n" +
            "  created_at text not null,\n" +
            "  updated_at text not null,\n" +
            "  foreign key(workspace_id) references workspaces(id) on delete cascade\n" +
            ")";

    static final String CREATE_CONVERSATIONS =
            "create table if not exists conversations (\n" +
            "  id text primary key,\n" +
            "  workspace_id text,\n" +
            "  work_directory_id text,\n" +
            "  title text not null,\n" +
            "  title_generated integer not null default 0,\n" +
            "  pinned integer not null default 0,\n" +
            "  archived_at text,\n" +
            "  created_at text not null,\n" +
            "  updated_at text not null\n" +
            ")";

    static final String CREATE_MESSAGES =
            "create table if not exists messages (\n" +
            "  id integer primary key autoincrement,\n" +
            "  conversation_id text not null,\n" +
            "  role text not null,\n" +
            "  model_text text not null,\n" +
            "  visible_text text not null,\n" +
            "  created_at text not null,\n" +
            "  foreign key(conversation_id) references conversations(id) on delete cascade\n" +
            ")";

    static final String CREATE_IDX_CONVERSATIONS_UPDATED_AT =
            "create index if not exists idx_conversations_updated_at on conversations(updated_at desc)";

    static final String CREATE_IDX_CONVERSATIONS_WORK_DIRECTORY =
            "create index if not exists idx_conversations_work_directory on conversations(work_directory_id, updated_at desc)";

    static final String CREATE_IDX_CONVERSATIONS_RECENT =
            "create index if not exists idx_conversations_recent on conversations(work_directory_id, pinned desc, updated_at desc)";

    static final String CREATE_IDX_WORK_DIRECTORIES_WORKSPACE =
            "create index if not exists idx_work_directories_workspace on work_directories(workspace_id, pinned desc, updated_at desc)";

    static final String CREATE_IDX_MESSAGES_CONVERSATION_ORDER =
            "create index if not exists idx_messages_conversation_order on messages(conversation_id, created_at, id)";

    static final String ADD_CONVERSATION_COLUMN =
            "alter table conversations add column ";

    static final String ADD_WORKSPACE_COLUMN =
            "alter table workspaces add column ";

    static final String MIGRATE_LEGACY_CONVERSATIONS =
            "update conversations\n" +
            "set workspace_id = coalesce(nullif(workspace_id, ''), ?),\n" +
            "    work_directory_id = coalesce(nullif(work_directory_id, ''), ?)\n" +
            "where workspace_id is null or workspace_id = ''\n" +
            "   or work_directory_id is null or work_directory_id = ''";
}
