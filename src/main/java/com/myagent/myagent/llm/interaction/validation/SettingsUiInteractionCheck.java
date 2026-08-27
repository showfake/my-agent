package com.myagent.myagent.llm.interaction.validation;

import com.myagent.myagent.llm.interaction.UiInteractionCheck;
import com.myagent.myagent.llm.tools.SettingsTools;
import com.myagent.myagent.settings.SettingChange;
import com.myagent.myagent.settings.SettingsChangeProposal;
import com.myagent.myagent.settings.SettingsOption;
import com.myagent.myagent.settings.SettingsQuestion;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/** 设置提案卡和设置问题卡的领域完整性校验。 */
public final class SettingsUiInteractionCheck implements UiInteractionCheck {
    @Override
    public Set<String> toolNames() {
        return Set.of(SettingsTools.PROPOSE_CHANGE_TOOL, SettingsTools.ASK_QUESTION_TOOL);
    }

    @Override
    public void check(String toolName, Object interaction) {
        if (SettingsTools.PROPOSE_CHANGE_TOOL.equals(toolName)) {
            checkProposal(interaction);
            return;
        }
        if (SettingsTools.ASK_QUESTION_TOOL.equals(toolName)) {
            checkQuestion(interaction);
            return;
        }
        throw new IllegalArgumentException("不支持的设置 UI 工具：" + toolName);
    }

    @Override
    public String retrySystemContent(String toolName) {
        return SettingsTools.PROPOSE_CHANGE_TOOL.equals(toolName)
                ? "上一次设置提案 UI 校验失败。若用户给出的值合法，重新调用 "
                        + SettingsTools.PROPOSE_CHANGE_TOOL + "；若值超出设置约束或仍需澄清，调用 "
                        + SettingsTools.ASK_QUESTION_TOOL + " 生成合法选项。必须生成结构化 UI，不要用自然语言替代。"
                : "上一次设置问题 UI 校验失败。重新调用 " + SettingsTools.ASK_QUESTION_TOOL
                        + "，prompt 必须是一句不超过 80 个字符的简短问句，不得换行或连续提问；"
                        + "并提供最多四个合法选项或允许自定义输入。";
    }

    @Override
    public String retrySystemContent(String toolName, String reason) {
        String constraint = reason == null || reason.isBlank() ? "" : "失败原因：" + reason + "。";
        return constraint + retrySystemContent(toolName);
    }

    private void checkProposal(Object interaction) {
        if (!(interaction instanceof SettingsChangeProposal proposal)) {
            throw new IllegalArgumentException("设置提案工具未生成 SettingsChangeProposal");
        }
        if (proposal.changes().isEmpty()) {
            throw new IllegalArgumentException("设置提案没有任何有效变更");
        }
        Set<String> keys = new HashSet<>();
        for (SettingChange change : proposal.changes()) {
            if (change == null || isBlank(change.settingKey()) || isBlank(change.proposedValue())) {
                throw new IllegalArgumentException("设置提案包含空的设置键或目标值");
            }
            if (!keys.add(change.settingKey())) {
                throw new IllegalArgumentException("设置提案包含重复设置键：" + change.settingKey());
            }
            if (Objects.equals(change.currentValue(), change.proposedValue())) {
                throw new IllegalArgumentException("设置提案包含未发生变化的设置：" + change.settingKey());
            }
        }
    }

    private void checkQuestion(Object interaction) {
        if (!(interaction instanceof SettingsQuestion question)) {
            throw new IllegalArgumentException("设置问题工具未生成 SettingsQuestion");
        }
        if (question.prompt().isBlank()) {
            throw new IllegalArgumentException("设置问题文本不能为空");
        }
        if (question.options().size() > 4) {
            throw new IllegalArgumentException("设置问题最多只能包含四个选项");
        }
        if (question.options().isEmpty() && !question.customInputAllowed()) {
            throw new IllegalArgumentException("设置问题必须提供选项或允许自定义输入");
        }
        Set<String> optionIds = new HashSet<>();
        for (SettingsOption option : question.options()) {
            if (option == null || isBlank(option.id()) || isBlank(option.label()) || isBlank(option.value())) {
                throw new IllegalArgumentException("设置问题包含不完整选项");
            }
            if (!optionIds.add(option.id())) {
                throw new IllegalArgumentException("设置问题包含重复选项 ID：" + option.id());
            }
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
