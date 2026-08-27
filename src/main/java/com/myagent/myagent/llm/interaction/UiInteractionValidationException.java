package com.myagent.myagent.llm.interaction;

/** UI 交互对象缺失或不满足领域约束；上层可据此安全地自动重试一次。 */
public final class UiInteractionValidationException extends RuntimeException {
    private final String toolName;
    private final String retrySystemContent;

    public UiInteractionValidationException(String toolName, String message, String retrySystemContent) {
        super(message);
        this.toolName = toolName == null ? "" : toolName;
        this.retrySystemContent = retrySystemContent == null ? "" : retrySystemContent.trim();
    }

    public UiInteractionValidationException(
            String toolName,
            String message,
            String retrySystemContent,
            Throwable cause) {
        super(message, cause);
        this.toolName = toolName == null ? "" : toolName;
        this.retrySystemContent = retrySystemContent == null ? "" : retrySystemContent.trim();
    }

    public String toolName() {
        return toolName;
    }

    public String retrySystemContent() {
        return retrySystemContent;
    }
}
