package com.myagent.myagent.llm;

/** 宿主 UI 可展示的工具生命周期事件，不暴露模型生成的工具参数。 */
public record AgentActivity(Stage stage, String toolName, String toolCallId, boolean nestedAgent) {
    public AgentActivity {
        toolName = toolName == null ? "" : toolName;
        toolCallId = toolCallId == null ? "" : toolCallId;
    }

    public enum Stage {
        STARTED,
        FINISHED
    }
}
