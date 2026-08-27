package com.myagent.myagent.ui;

import com.myagent.myagent.settings.SettingsOption;
import com.myagent.myagent.settings.SettingsQuestion;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsAssistantResponseFilterTest {
    @Test
    void compactsAssistantTextThatRepeatsQuestionOptions() {
        SettingsQuestion question = jvmMemoryQuestion();

        String answer = """
                好的，我已经准备好了。请选择 JVM 内存级别：
                - Small (小)：适合轻量级任务。
                - Medium (中)：标准配置。
                - Large (大)：适合高性能需求。
                - Unlimited (无限制)：最大化内存使用。
                """;

        assertEquals(
                "请在设置卡片中确认。",
                SettingsAssistantResponseFilter.compactRepeatedOptions(answer, question, "请在设置卡片中确认。"));
    }

    @Test
    void keepsNonRedundantAssistantText() {
        SettingsQuestion question = jvmMemoryQuestion();
        String answer = "我建议选择 Medium (中)，它比较适合大多数日常任务。";

        assertEquals(
                answer,
                SettingsAssistantResponseFilter.compactRepeatedOptions(answer, question, "请在设置卡片中确认。"));
    }

    private SettingsQuestion jvmMemoryQuestion() {
        return new SettingsQuestion(
                "您希望将 JVM 内存配置修改为哪个级别？",
                List.of(
                        new SettingsOption("small", "Small (小)", "SMALL"),
                        new SettingsOption("medium", "Medium (中)", "MEDIUM"),
                        new SettingsOption("large", "Large (大)", "LARGE"),
                        new SettingsOption("unlimited", "Unlimited (无限制)", "UNLIMITED")),
                false,
                "");
    }
}
