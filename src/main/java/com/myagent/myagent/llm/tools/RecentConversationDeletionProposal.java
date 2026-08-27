package com.myagent.myagent.llm.tools;

import com.myagent.myagent.chat.ConversationSummary;

import java.util.List;

/** 等待用户确认的最近会话永久删除提案。 */
public record RecentConversationDeletionProposal(List<ConversationSummary> conversations, String summary) {
    public RecentConversationDeletionProposal {
        conversations = conversations == null ? List.of() : List.copyOf(conversations);
        summary = summary == null ? "" : summary.trim();
    }
}
