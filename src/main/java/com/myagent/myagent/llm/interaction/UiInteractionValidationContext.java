package com.myagent.myagent.llm.interaction;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** 本次 Agent 调用内由 UI 工具发布的领域对象，以及可选的单次重试系统约束。 */
public final class UiInteractionValidationContext implements UiInteractionPublisher {
    private final Map<String, PendingInteraction> interactionsByTool = new ConcurrentHashMap<>();
    private final Map<String, String> rejectionReasonsByTool = new ConcurrentHashMap<>();
    private final String retrySystemContent;

    public UiInteractionValidationContext() {
        this("");
    }

    public UiInteractionValidationContext(String retrySystemContent) {
        this.retrySystemContent = retrySystemContent == null ? "" : retrySystemContent.trim();
    }

    @Override
    public void publish(String toolName, Object interaction, Runnable delivery) {
        if (toolName != null && !toolName.isBlank() && interaction != null) {
            rejectionReasonsByTool.remove(toolName);
            interactionsByTool.put(toolName, new PendingInteraction(interaction, delivery));
        }
    }

    @Override
    public void reject(String toolName, String reason) {
        if (toolName == null || toolName.isBlank()) {
            return;
        }
        interactionsByTool.remove(toolName);
        rejectionReasonsByTool.put(
                toolName,
                reason == null || reason.isBlank() ? "工具参数未通过领域校验" : reason.trim());
    }

    /** middleware 在工具执行结束后读取本轮暂存的结构化交互对象。 */
    public Object interactionFor(String toolName) {
        PendingInteraction pending = interactionsByTool.get(toolName);
        return pending == null ? null : pending.interaction();
    }

    /** 返回工具在构造领域对象阶段记录的拒绝原因，供自动重试生成定向约束。 */
    public String rejectionReasonFor(String toolName) {
        return rejectionReasonsByTool.get(toolName);
    }

    /** 只有 middleware 完成领域校验后才执行一次真实 UI 交付。 */
    public void deliver(String toolName) {
        PendingInteraction pending = interactionsByTool.get(toolName);
        if (pending != null) {
            pending.deliver();
        }
    }

    public String retrySystemContent() {
        return retrySystemContent;
    }

    private record PendingInteraction(Object interaction, Runnable delivery, AtomicBoolean delivered) {
        private PendingInteraction(Object interaction, Runnable delivery) {
            this(interaction, delivery, new AtomicBoolean(false));
        }

        private void deliver() {
            if (delivery != null && delivered.compareAndSet(false, true)) {
                delivery.run();
            }
        }
    }
}
