package com.myagent.myagent.llm.middleware;

import com.myagent.myagent.chat.ChatStore;
import com.myagent.myagent.chat.ConversationSummary;
import com.myagent.myagent.llm.interaction.UiInteractionValidationContext;
import com.myagent.myagent.llm.interaction.UiInteractionValidationException;
import com.myagent.myagent.llm.interaction.validation.RecentConversationDeletionUiInteractionCheck;
import com.myagent.myagent.llm.interaction.validation.SettingsUiInteractionCheck;
import com.myagent.myagent.llm.tools.RecentConversationDeletionProposal;
import com.myagent.myagent.llm.tools.RecentConversationDeletionTools;
import com.myagent.myagent.llm.tools.SettingsTools;
import com.myagent.myagent.settings.SettingsOption;
import com.myagent.myagent.settings.SettingsQuestion;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.middleware.ActingInput;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiInteractionValidationMiddlewareTest {
    @Test
    void onActingValidatesBeforeDeliveringGeneratedUi() {
        UiInteractionValidationMiddleware middleware = middleware();
        UiInteractionValidationContext validation = new UiInteractionValidationContext();
        AtomicInteger delivered = new AtomicInteger();
        validation.publish(
                SettingsTools.ASK_QUESTION_TOOL,
                new SettingsQuestion(
                        "请选择主题",
                        List.of(new SettingsOption("dark", "深色", "DARK")),
                        false,
                        ""),
                delivered::incrementAndGet);
        RuntimeContext context = RuntimeContext.builder()
                .put(UiInteractionValidationContext.class, validation)
                .build();

        middleware.onActing(
                        null,
                        context,
                        actingInput(SettingsTools.ASK_QUESTION_TOOL),
                        ignored -> Flux.empty())
                .blockLast();

        assertEquals(1, delivered.get());
    }

    @Test
    void onActingThrowsWhenUiToolDoesNotPublishInteraction() {
        UiInteractionValidationMiddleware middleware = middleware();
        RuntimeContext context = RuntimeContext.builder()
                .put(UiInteractionValidationContext.class, new UiInteractionValidationContext())
                .build();

        UiInteractionValidationException error = assertThrows(
                UiInteractionValidationException.class,
                () -> middleware.onActing(
                                null,
                                context,
                                actingInput(SettingsTools.PROPOSE_CHANGE_TOOL),
                                ignored -> Flux.empty())
                        .blockLast());

        assertEquals(SettingsTools.PROPOSE_CHANGE_TOOL, error.toolName());
        assertTrue(error.retrySystemContent().contains(SettingsTools.PROPOSE_CHANGE_TOOL));
    }

    @Test
    void rejectedProposalKeepsReasonAndAllowsQuestionOnRetry() {
        UiInteractionValidationMiddleware middleware = middleware();
        UiInteractionValidationContext validation = new UiInteractionValidationContext();
        validation.reject(
                SettingsTools.PROPOSE_CHANGE_TOOL,
                "UI_FONT_SIZE 仅支持 13-18 的整数，当前提案值不合法");
        RuntimeContext context = RuntimeContext.builder()
                .put(UiInteractionValidationContext.class, validation)
                .build();

        UiInteractionValidationException error = assertThrows(
                UiInteractionValidationException.class,
                () -> middleware.onActing(
                                null,
                                context,
                                actingInput(SettingsTools.PROPOSE_CHANGE_TOOL),
                                ignored -> Flux.empty())
                        .blockLast());

        assertTrue(error.getMessage().contains("13-18"));
        assertTrue(error.retrySystemContent().contains(SettingsTools.ASK_QUESTION_TOOL));
        assertTrue(error.retrySystemContent().contains("13-18"));
    }

    @Test
    void invalidUiIsNotDeliveredBeforeException() {
        UiInteractionValidationMiddleware middleware = middleware();
        UiInteractionValidationContext validation = new UiInteractionValidationContext();
        AtomicInteger delivered = new AtomicInteger();
        validation.publish(
                SettingsTools.ASK_QUESTION_TOOL,
                new SettingsQuestion("", List.of(), false, ""),
                delivered::incrementAndGet);
        RuntimeContext context = RuntimeContext.builder()
                .put(UiInteractionValidationContext.class, validation)
                .build();

        assertThrows(UiInteractionValidationException.class, () -> middleware.onActing(
                        null,
                        context,
                        actingInput(SettingsTools.ASK_QUESTION_TOOL),
                        ignored -> Flux.empty())
                .blockLast());

        assertEquals(0, delivered.get());
    }

    @Test
    void retryInstructionIsAddedBySystemPromptMiddleware() {
        UiInteractionValidationMiddleware middleware = middleware();
        RuntimeContext context = RuntimeContext.builder()
                .put(UiInteractionValidationContext.class,
                        new UiInteractionValidationContext("重新生成合法 UI"))
                .build();

        String prompt = middleware.onSystemPrompt(null, context, "base prompt").block();

        assertEquals("base prompt\n\n重新生成合法 UI", prompt);
    }

    @Test
    void deletionCheckRejectsConversationOutsideRecentScope() {
        RecentConversationDeletionUiInteractionCheck check =
                new RecentConversationDeletionUiInteractionCheck();
        ConversationSummary projectConversation = new ConversationSummary(
                "c1", "w1", "project-directory", "Project", false, false,
                null, Instant.now(), Instant.now());

        assertThrows(IllegalArgumentException.class, () -> check.check(
                RecentConversationDeletionTools.DELETE_TOOL,
                new RecentConversationDeletionProposal(List.of(projectConversation), "")));
        assertTrue(check.toolNames().contains(RecentConversationDeletionTools.DELETE_TOOL));
        assertTrue(!ChatStore.DEFAULT_WORK_DIRECTORY_ID.equals(projectConversation.workDirectoryId()));
    }

    private ActingInput actingInput(String toolName) {
        return new ActingInput(List.of(new ToolUseBlock("call-1", toolName, Map.of())));
    }

    private UiInteractionValidationMiddleware middleware() {
        return new UiInteractionValidationMiddleware(List.of(
                new SettingsUiInteractionCheck(),
                new RecentConversationDeletionUiInteractionCheck()));
    }
}
