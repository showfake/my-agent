package com.myagent.myagent.ui.action;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 一次可幂等重放的结构化 UI 指令。payload 必须是工具层已经校验过的业务对象；
 * actionId 在重放期间保持不变，防止 ACK 丢失时生成重复卡片。
 */
public final class UiAction<T> {
    private final String actionId;
    private final String toolCallId;
    private final String type;
    private final T payload;
    private final AtomicReference<UiActionStatus> status =
            new AtomicReference<>(UiActionStatus.MODEL_GENERATED);
    private final AtomicInteger uiDeliveryAttempts = new AtomicInteger(0);

    private UiAction(String actionId, String toolCallId, String type, T payload) {
        this.actionId = requireText(actionId, "actionId");
        this.toolCallId = toolCallId == null ? "" : toolCallId.trim();
        this.type = requireText(type, "type");
        this.payload = Objects.requireNonNull(payload, "payload");
    }

    public static <T> UiAction<T> create(String toolCallId, String type, T payload) {
        return new UiAction<>("ui_" + UUID.randomUUID(), toolCallId, type, payload);
    }

    static <T> UiAction<T> createForTest(String actionId, String toolCallId, String type, T payload) {
        return new UiAction<>(actionId, toolCallId, type, payload);
    }

    public String actionId() {
        return actionId;
    }

    public String toolCallId() {
        return toolCallId;
    }

    public String type() {
        return type;
    }

    public T payload() {
        return payload;
    }

    public UiActionStatus status() {
        return status.get();
    }

    public int uiDeliveryAttempts() {
        return uiDeliveryAttempts.get();
    }

    public void markValidated() {
        transition(UiActionStatus.MODEL_GENERATED, UiActionStatus.VALIDATED);
    }

    public void markSent() {
        UiActionStatus current = status.get();
        if (current != UiActionStatus.VALIDATED
                && current != UiActionStatus.SENT
                && current != UiActionStatus.RENDERED) {
            throw new IllegalStateException("UI Action 只有校验通过后才能发送，当前状态：" + current);
        }
        // RENDERED 后宿主气泡仍可能因会话切换而重建；此时允许同一 actionId 重新进入
        // 投递确认流程，但绝不重新生成模型动作或 payload。
        uiDeliveryAttempts.incrementAndGet();
        status.set(UiActionStatus.SENT);
    }

    public void markRendered() {
        transition(UiActionStatus.SENT, UiActionStatus.RENDERED);
    }

    public void markClicked() {
        transition(UiActionStatus.RENDERED, UiActionStatus.CLICKED);
    }

    public void markFailed() {
        status.set(UiActionStatus.FAILED);
    }

    public boolean canRetryUiDelivery(int maxAttempts) {
        return status.get() == UiActionStatus.SENT && uiDeliveryAttempts.get() < maxAttempts;
    }

    private void transition(UiActionStatus expected, UiActionStatus next) {
        if (!status.compareAndSet(expected, next)) {
            throw new IllegalStateException(
                    "非法 UI Action 状态转换：" + status.get() + " -> " + next);
        }
    }

    private static String requireText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
        return trimmed;
    }
}
