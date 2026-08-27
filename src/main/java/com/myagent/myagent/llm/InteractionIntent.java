package com.myagent.myagent.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/** 一次聊天调用期望产生的结构化交互；只负责路由，不携带或执行任何业务参数。 */
public enum InteractionIntent {
    NONE,
    SETTINGS_ACTION,
    SETTINGS_INSPECT,
    RECENT_CONVERSATION_DELETE;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    static InteractionIntent fromJson(String rawJson) throws IOException {
        JsonNode root = OBJECT_MAPPER.readTree(rawJson == null ? "" : rawJson.trim());
        JsonNode intent = root == null ? null : root.get("intent");
        if (intent == null || !intent.isTextual()) {
            throw new IOException("结构化意图缺少 intent 字段");
        }
        try {
            return valueOf(intent.textValue());
        } catch (IllegalArgumentException invalidIntent) {
            throw new IOException("未知的结构化意图：" + intent.textValue(), invalidIntent);
        }
    }

    public boolean activatesSettingsTools() {
        return this == SETTINGS_ACTION || this == SETTINGS_INSPECT;
    }

    public boolean activatesRecentConversationTools() {
        return this == RECENT_CONVERSATION_DELETE;
    }
}
