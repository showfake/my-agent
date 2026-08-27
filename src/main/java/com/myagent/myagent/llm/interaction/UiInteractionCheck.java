package com.myagent.myagent.llm.interaction;

import java.util.Set;

/** UI 工具产出对象的领域校验器；一个实现可以负责同一类交互的多个工具。 */
public interface UiInteractionCheck {
    Set<String> toolNames();

    void check(String toolName, Object interaction);

    String retrySystemContent(String toolName);

    default String retrySystemContent(String toolName, String reason) {
        return retrySystemContent(toolName);
    }

    default boolean supports(String toolName) {
        return toolName != null && toolNames().contains(toolName);
    }
}
