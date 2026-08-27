package com.myagent.myagent.ui;

import com.myagent.myagent.llm.AgentExecutionContext;
import com.myagent.myagent.llm.tools.RecentConversationDeletionProposal;
import com.myagent.myagent.settings.SettingsChangeProposal;
import com.myagent.myagent.settings.SettingsQuestion;
import com.myagent.myagent.ui.action.UiAction;
import io.agentscope.core.message.Msg;
import javafx.animation.Animation;
import javafx.animation.PauseTransition;
import javafx.util.Duration;
import reactor.core.Disposable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 一次正在运行的聊天请求及其界面恢复状态。
 * AgentRuntime 的回调会先由 MainController 切回 JavaFX 应用线程，因此这里刻意使用普通字段，
 * 不提供虚假的“部分线程安全”；跨线程入口必须继续在控制器边界统一调度。
 */
final class StreamSession {
    private static final Duration IDLE_TIMEOUT = Duration.seconds(45);
    private static final Duration RENDER_DELAY = Duration.millis(30);

    private ChatMessageBubble assistantBody;
    private final String conversationId;
    private final String firstUserText;
    private final boolean shouldGenerateTitle;
    private final List<Msg> requestMessages;
    private final AgentExecutionContext executionContext;
    private final StringBuilder assistantText = new StringBuilder();
    /** JavaFX 回调与工具事件都串行进入应用线程，用工具名保存本轮最新的结构化调用 ID。 */
    private final Map<String, String> toolCallIdsByName = new LinkedHashMap<>();
    private final PauseTransition watchdog = new PauseTransition(IDLE_TIMEOUT);
    /**
     * 将后台模型 delta 合并成约 30ms 一次的 UI 提交，接近一帧级别的反馈速度。
     * MarkdownTextView 自己只更新未完成的尾块，因此这里不需要更高频率地触发场景图布局。
     */
    private final PauseTransition renderDelay = new PauseTransition(RENDER_DELAY);
    private ChatMessageBubble attachmentsBoundBody;
    private UiAction<SettingsQuestion> settingsQuestion;
    private UiAction<SettingsChangeProposal> settingsProposal;
    private RecentConversationDeletionProposal recentDeletionProposal;
    private UiInteractionRetryState retryState = UiInteractionRetryState.NOT_ATTEMPTED;
    private int activeToolCount;
    private Disposable stream;

    StreamSession(
            ChatMessageBubble assistantBody,
            String conversationId,
            String firstUserText,
            boolean shouldGenerateTitle,
            List<Msg> requestMessages,
            AgentExecutionContext executionContext,
            Consumer<StreamSession> idleTimeoutHandler,
            Consumer<StreamSession> assistantRenderHandler) {
        this.assistantBody = assistantBody;
        this.conversationId = conversationId;
        this.firstUserText = firstUserText;
        this.shouldGenerateTitle = shouldGenerateTitle;
        this.requestMessages = List.copyOf(requestMessages);
        this.executionContext = executionContext;
        // StreamSession 只持有每轮流的状态和计时器；超时后的持久化、状态栏及消息渲染仍由控制器负责。
        // 通过显式回调解除原内部类对 MainController 私有方法作用域的隐式依赖。
        Consumer<StreamSession> timeoutHandler = Objects.requireNonNull(idleTimeoutHandler, "idleTimeoutHandler");
        Consumer<StreamSession> renderHandler = Objects.requireNonNull(assistantRenderHandler, "assistantRenderHandler");
        watchdog.setOnFinished(event -> timeoutHandler.accept(this));
        // 每个后台会话独立合并 token 和检测空闲，多个会话同时运行时互不覆盖计时器。
        renderDelay.setOnFinished(event -> renderHandler.accept(this));
    }

    ChatMessageBubble assistantBody() {
        return assistantBody;
    }

    void attachAssistantBody(ChatMessageBubble body) {
        assistantBody = body;
        attachmentsBoundBody = null;
    }

    String conversationId() {
        return conversationId;
    }

    String firstUserText() {
        return firstUserText;
    }

    boolean shouldGenerateTitle() {
        return shouldGenerateTitle;
    }

    List<Msg> requestMessages() {
        return requestMessages;
    }

    AgentExecutionContext executionContext() {
        return executionContext;
    }

    void appendAssistantText(String delta) {
        assistantText.append(delta);
    }

    String assistantText() {
        return assistantText.toString();
    }

    void bindStream(Disposable stream) {
        this.stream = stream;
    }

    Disposable stream() {
        return stream;
    }

    void restartWatchdog() {
        watchdog.stop();
        watchdog.playFromStart();
    }

    void stopWatchdog() {
        watchdog.stop();
    }

    void queueAssistantRender() {
        // 已排队时不重复重启 30ms 延迟，否则持续到达的 token 会让渲染一直被推迟。
        if (renderDelay.getStatus() != Animation.Status.RUNNING) {
            renderDelay.playFromStart();
        }
    }

    void stopAssistantRenderDelay() {
        renderDelay.stop();
    }

    void stopTimers() {
        watchdog.stop();
        renderDelay.stop();
    }

    boolean hasPendingInteraction() {
        return settingsQuestion != null || settingsProposal != null || recentDeletionProposal != null;
    }

    boolean tryBeginUiInteractionRetry() {
        if (retryState != UiInteractionRetryState.NOT_ATTEMPTED) {
            return false;
        }
        retryState = UiInteractionRetryState.IN_PROGRESS;
        return true;
    }

    boolean uiInteractionRetryAttempted() {
        return retryState != UiInteractionRetryState.NOT_ATTEMPTED;
    }

    boolean uiInteractionRetryInProgress() {
        return retryState == UiInteractionRetryState.IN_PROGRESS;
    }

    void completeUiInteractionRetry() {
        if (retryState == UiInteractionRetryState.IN_PROGRESS) {
            retryState = UiInteractionRetryState.COMPLETED;
        }
    }

    void prepareForUiInteractionRetry() {
        assistantText.setLength(0);
        activeToolCount = 0;
    }

    void toolStarted() {
        activeToolCount++;
    }

    int toolFinished() {
        activeToolCount = Math.max(0, activeToolCount - 1);
        return activeToolCount;
    }

    void rememberToolCall(String toolName, String toolCallId) {
        if (toolName == null || toolName.isBlank()) {
            return;
        }
        toolCallIdsByName.put(toolName, toolCallId == null ? "" : toolCallId);
    }

    String toolCallIdFor(String toolName) {
        return toolCallIdsByName.getOrDefault(toolName, "");
    }

    void rememberSettingsQuestion(UiAction<SettingsQuestion> question) {
        settingsQuestion = question;
    }

    UiAction<SettingsQuestion> attachedSettingsQuestion() {
        return settingsQuestion;
    }

    void rememberSettingsProposal(UiAction<SettingsChangeProposal> proposal) {
        settingsProposal = proposal;
    }

    UiAction<SettingsChangeProposal> attachedSettingsProposal() {
        return settingsProposal;
    }

    void rememberRecentDeletionProposal(RecentConversationDeletionProposal proposal) {
        recentDeletionProposal = proposal;
    }

    RecentConversationDeletionProposal attachedRecentDeletionProposal() {
        return recentDeletionProposal;
    }

    boolean markAttachmentsBound(ChatMessageBubble body) {
        if (attachmentsBoundBody == body) {
            return false;
        }
        attachmentsBoundBody = body;
        return true;
    }

    private enum UiInteractionRetryState {
        NOT_ATTEMPTED,
        IN_PROGRESS,
        COMPLETED
    }
}
