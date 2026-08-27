package com.myagent.myagent.chat;

import java.util.List;
import java.util.Optional;

/**
 * 会话用例所需的最小存储边界。
 * 工具层依赖此接口而不是 SQLite 具体实现，便于替换存储和做纯内存测试。
 */
public interface ConversationRepository {
    List<ConversationSummary> listRecentConversations();

    Optional<ConversationSummary> findConversation(String conversationId);
}
