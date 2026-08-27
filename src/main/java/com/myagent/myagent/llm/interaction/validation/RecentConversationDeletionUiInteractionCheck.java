package com.myagent.myagent.llm.interaction.validation;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.llm.interaction.UiInteractionCheck;
import com.myagent.myagent.llm.tools.RecentConversationDeletionProposal;
import com.myagent.myagent.llm.tools.RecentConversationDeletionTools;

import java.util.HashSet;
import java.util.Set;

/** 最近对话删除确认卡的范围和完整性校验。 */
public final class RecentConversationDeletionUiInteractionCheck implements UiInteractionCheck {
    @Override
    public Set<String> toolNames() {
        return Set.of(RecentConversationDeletionTools.DELETE_TOOL);
    }

    @Override
    public void check(String toolName, Object interaction) {
        if (!(interaction instanceof RecentConversationDeletionProposal proposal)) {
            throw new IllegalArgumentException("删除工具未生成 RecentConversationDeletionProposal");
        }
        if (proposal.conversations().isEmpty()) {
            throw new IllegalArgumentException("删除确认提案没有包含任何最近对话");
        }
        if (proposal.conversations().size() > RecentConversationDeletionTools.MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("删除确认提案超过单次最大数量");
        }
        Set<String> ids = new HashSet<>();
        for (ConversationSummary conversation : proposal.conversations()) {
            if (conversation == null || conversation.id() == null || conversation.id().isBlank()) {
                throw new IllegalArgumentException("删除确认提案包含无效对话");
            }
            if (!ids.add(conversation.id())) {
                throw new IllegalArgumentException("删除确认提案包含重复对话：" + conversation.id());
            }
            if (conversation.archivedAt() != null
                    || !ChatStore.DEFAULT_WORK_DIRECTORY_ID.equals(conversation.workDirectoryId())) {
                throw new IllegalArgumentException("删除确认提案包含非 Recent 对话：" + conversation.id());
            }
        }
    }

    @Override
    public String retrySystemContent(String toolName) {
        return "上一次最近对话删除确认 UI 校验失败。重新调用 "
                + RecentConversationDeletionTools.DELETE_TOOL + "，conversationIds 必须来自 "
                + RecentConversationDeletionTools.LIST_TOOL + "，且只生成确认提案，不要声称已经删除。";
    }
}
