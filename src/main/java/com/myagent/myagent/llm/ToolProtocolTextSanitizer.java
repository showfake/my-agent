package com.myagent.myagent.llm;

/**
 * 拦截模型误把工具协议写进普通文本的情况。结构化 ToolCall 事件仍由 AgentScope 正常处理；
 * 这里只处理已经落到 TextBlock 的伪调用，避免内部 XML 泄漏到聊天气泡。
 */
final class ToolProtocolTextSanitizer {
    private static final String OPEN = "<tool_call>";
    private static final String CLOSE = "</tool_call>";

    private final StringBuilder pending = new StringBuilder();
    private boolean dropping;

    String accept(String delta) {
        if (delta == null || delta.isEmpty()) {
            return "";
        }
        pending.append(delta);
        StringBuilder visible = new StringBuilder();
        while (true) {
            if (dropping) {
                int end = pending.indexOf(CLOSE);
                if (end < 0) {
                    return visible.toString();
                }
                pending.delete(0, end + CLOSE.length());
                dropping = false;
                continue;
            }
            int start = pending.indexOf(OPEN);
            if (start < 0) {
                // 保留可能是标签前缀的尾部，防止 <tool_call> 被拆在两个流式 delta 中。
                int keep = partialOpenSuffixLength();
                int emit = pending.length() - keep;
                if (emit > 0) {
                    visible.append(pending, 0, emit);
                    pending.delete(0, emit);
                }
                return visible.toString();
            }
            visible.append(pending, 0, start);
            pending.delete(0, start + OPEN.length());
            dropping = true;
        }
    }

    private int partialOpenSuffixLength() {
        int max = Math.min(pending.length(), OPEN.length() - 1);
        for (int length = max; length > 0; length--) {
            int start = pending.length() - length;
            if (pending.substring(start).contentEquals(OPEN.substring(0, length))) {
                return length;
            }
        }
        return 0;
    }
}
