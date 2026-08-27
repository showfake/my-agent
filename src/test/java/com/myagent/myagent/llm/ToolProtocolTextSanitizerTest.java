package com.myagent.myagent.llm;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ToolProtocolTextSanitizerTest {
    @Test
    void removesInlineToolProtocol() {
        ToolProtocolTextSanitizer sanitizer = new ToolProtocolTextSanitizer();

        assertEquals("前置后置", sanitizer.accept("前置<tool_call>ksg_use_tool</tool_call>后置"));
    }

    @Test
    void removesProtocolAcrossStreamingDeltas() {
        ToolProtocolTextSanitizer sanitizer = new ToolProtocolTextSanitizer();

        assertEquals("", sanitizer.accept("<tool_"));
        assertEquals("", sanitizer.accept("call>{\"name\":"));
        assertEquals("", sanitizer.accept("\"use_default_agent\"}</tool_call>"));
        assertEquals("正常回答", sanitizer.accept("正常回答"));
    }

    @Test
    void keepsOrdinaryTextWithoutProtocol() {
        ToolProtocolTextSanitizer sanitizer = new ToolProtocolTextSanitizer();

        assertEquals("请解释 <tool> 标签", sanitizer.accept("请解释 <tool> 标签"));
    }
}
