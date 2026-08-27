package com.myagent.myagent.chat;

/**
 * 针对 {@code messages} 表的集中式 SQL。
 *
 * <p>将 DML 集中放在此处（而非内联在 {@link ChatStore} 中）可使架构变更
 * 只需改动单个文件，并让数据访问方法专注于流程而非字面量。
 */
final class MessageSql {

    private MessageSql() {
    }

    static final String INSERT =
            "insert into messages(conversation_id, role, model_text, visible_text, created_at)\n" +
            "values (?, ?, ?, ?, ?)";

    static final String LIST_BY_CONVERSATION =
            "select id, conversation_id, role, model_text, visible_text, created_at\n" +
            "from messages\n" +
            "where conversation_id = ?\n" +
            "order by created_at asc, id asc";
}
