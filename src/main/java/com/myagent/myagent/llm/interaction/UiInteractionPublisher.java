package com.myagent.myagent.llm.interaction;

/** UI 工具把待校验对象及其交付动作发布给调用级 middleware。 */
@FunctionalInterface
public interface UiInteractionPublisher {
    void publish(String toolName, Object interaction, Runnable delivery);

    /**
     * 工具在领域对象构造阶段就拒绝了模型参数时，保留具体原因供 onActing 做定向重试。
     * 默认实现保持普通单元测试和非 middleware 调用方的兼容性。
     */
    default void reject(String toolName, String reason) {
    }

    static UiInteractionPublisher immediate() {
        return (toolName, interaction, delivery) -> {
            if (delivery != null) {
                delivery.run();
            }
        };
    }
}
