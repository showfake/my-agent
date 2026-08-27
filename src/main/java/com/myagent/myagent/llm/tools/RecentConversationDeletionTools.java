package com.myagent.myagent.llm.tools;

import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationRepository;
import com.myagent.myagent.llm.interaction.UiInteractionPublisher;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * 只创建删除审核卡片；物理删除只能由用户在卡片中确认后触发。
 */
public final class RecentConversationDeletionTools {
    public static final String LIST_TOOL = "list_recent_conversations";
    public static final String DELETE_TOOL = "delete_recent_conversations";
    public static final int MAX_BATCH_SIZE = 50;

    private static final Logger LOGGER = Logger.getLogger(RecentConversationDeletionTools.class.getName());

    private final ConversationRepository conversationRepository;
    private final Consumer<RecentConversationDeletionProposal> proposalHandler;
    private final UiInteractionPublisher interactionPublisher;
    private final AtomicBoolean proposalShown = new AtomicBoolean(false);

    public RecentConversationDeletionTools(
            ConversationRepository chatStore,
            Consumer<RecentConversationDeletionProposal> proposalHandler) {
        this(chatStore, proposalHandler, UiInteractionPublisher.immediate());
    }

    public RecentConversationDeletionTools(
            ConversationRepository chatStore,
            Consumer<RecentConversationDeletionProposal> proposalHandler,
            UiInteractionPublisher interactionPublisher) {
        this.conversationRepository = chatStore;
        this.proposalHandler = proposalHandler;
        this.interactionPublisher = interactionPublisher == null
                ? UiInteractionPublisher.immediate() : interactionPublisher;
    }

    /**
     * group 说明只保留规则；动态对话清单通过只读工具按需获取，避免污染每轮上下文。
     */
    public String instructions() {
        return """
                仅当用户明确要求删除最近历史对话时使用：先调用 list_recent_conversations 获取可选 ID，
                再调用 delete_recent_conversations 提交删除提案。工具只显示确认卡片；用户确认前不要删除、
                重复调用或声称已删除。
                """;
    }

    @Tool(name = LIST_TOOL, strict = true, readOnly = true,
            description = "读取可供删除的最近顶层对话及其 ID；不会修改任何数据。")
    public ToolResultBlock listRecentConversations(RuntimeContext context) {
        String userId = context.getUserId();
        LOGGER.info("用户id为:" + userId);

        String recent = conversationRepository.listRecentConversations().stream()
                .map(conversation -> conversation.id() + " | " + conversation.title())
                .collect(java.util.stream.Collectors.joining("\n"));
        return ToolResultBlock.text(recent.isBlank() ? "当前没有可删除的最近对话。" : recent);
    }

    @Tool(name = DELETE_TOOL, strict = true, description = """
            请求永久删除一个或多个“最近”历史对话。只处理顶层聊天产生的最近对话，不处理项目对话。
            conversationIds 必须来自 list_recent_conversations 返回的清单。此工具只显示删除确认卡片，不会立即删除；
            用户明确点击确认前，不能声称对话已删除，也不要重复调用此工具。
            """)
    public ToolResultBlock deleteRecentConversations(
            @ToolParam(name = "conversationIds", description = "要删除的最近对话 ID，可一次提供多个。")
            List<String> conversationIds,
            @ToolParam(name = "summary", required = false, description = "面向用户的简短删除摘要。")
            String summary) {
        Set<String> requested = new LinkedHashSet<>();
        if (conversationIds != null) {
            conversationIds.stream().filter(id -> id != null && !id.isBlank()).forEach(requested::add);
        }
        if (requested.isEmpty()) {
            return ToolResultBlock.error("conversationIds 不能为空。");
        }
        if (requested.size() > MAX_BATCH_SIZE) {
            return ToolResultBlock.error("一次最多删除 " + MAX_BATCH_SIZE + " 个最近对话。");
        }
        List<ConversationSummary> conversations = new ArrayList<>();
        for (String id : requested) {
            ConversationSummary conversation = conversationRepository.findConversation(id).orElse(null);
            if (conversation == null
                    || conversation.archivedAt() != null
                    || !ChatStore.DEFAULT_WORK_DIRECTORY_ID.equals(conversation.workDirectoryId())) {
                return ToolResultBlock.error("找不到可删除的最近对话：" + id);
            }
            conversations.add(conversation);
        }
        if (!proposalShown.compareAndSet(false, true)) {
            return ToolResultBlock.text("本轮已经显示删除确认卡片，请等待用户确认或取消。");
        }
        RecentConversationDeletionProposal proposal = new RecentConversationDeletionProposal(conversations, summary);
        LOGGER.info(() -> "最近对话删除提案已创建：数量=" + conversations.size());
        interactionPublisher.publish(DELETE_TOOL, proposal, () -> proposalHandler.accept(proposal));
        return ToolResultBlock.text("已显示最近对话永久删除确认卡片。等待用户明确确认；确认前不要声称已删除。");
    }
}
