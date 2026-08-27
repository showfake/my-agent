package com.myagent.myagent.llm.tools;

import com.myagent.myagent.config.AppSettings;
import com.myagent.myagent.settings.AllowedSetting;
import com.myagent.myagent.settings.SettingChange;
import com.myagent.myagent.settings.SettingsChangeProposal;
import com.myagent.myagent.settings.SettingsOption;
import com.myagent.myagent.settings.SettingsQuestion;
import com.myagent.myagent.llm.interaction.UiInteractionPublisher;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Logger;

public final class SettingsTools {
    public static final String PROPOSE_CHANGE_TOOL = "propose_settings_change";
    public static final String ASK_QUESTION_TOOL = "ask_settings_question";
    public static final String INSPECT_TOOL = "inspect_current_settings";

    private static final Logger LOGGER = Logger.getLogger(SettingsTools.class.getName());
    private static final int MAX_QUESTION_PROMPT_CHARS = 80;

    private final AppSettings settings;
    // handler 由 UI 层传入；工具层只负责构造结构化结果，不直接触碰 JavaFX 控件。
    private final Consumer<SettingsChangeProposal> proposalHandler;
    private final Consumer<SettingsQuestion> questionHandler;
    private final UiInteractionPublisher interactionPublisher;
    private final AtomicBoolean uiCardShown = new AtomicBoolean(false);

    public SettingsTools(
            AppSettings settings,
            Consumer<SettingsChangeProposal> proposalHandler,
            Consumer<SettingsQuestion> questionHandler) {
        this(settings, proposalHandler, questionHandler, UiInteractionPublisher.immediate());
    }

    public SettingsTools(
            AppSettings settings,
            Consumer<SettingsChangeProposal> proposalHandler,
            Consumer<SettingsQuestion> questionHandler,
            UiInteractionPublisher interactionPublisher) {
        this.settings = settings;
        this.proposalHandler = proposalHandler;
        this.questionHandler = questionHandler;
        this.interactionPublisher = interactionPublisher == null
                ? UiInteractionPublisher.immediate() : interactionPublisher;
    }

    /**
     * 面向模型的路由说明应和工具定义放在一起；宿主层只需把说明附加到当前请求，
     * 不应再由 UI Controller 重复维护设置契约。
     */
    public static String instructions() {
        return """
                设置工具仅处理用户明确提出的 My Agent 应用设置请求：修改用 propose_settings_change，
                缺少值或存在歧义时用 ask_settings_question，查看或核对时用 inspect_current_settings。
                必须围绕用户点名的同一个设置处理，不能跨设置猜测；例如“字体大小”只能对应 UI_FONT_SIZE，
                不能替换成 JVM_MEMORY_PROFILE。澄清问题必须只用一句简短问句（不超过 80 个字符），
                只询问一个设置，不要在 prompt 中列出选项、解释背景或追加第二个问题；选项放在 options 中。
                工具显示卡片后等待用户操作，不要重复调用或声称已生效。
                """;
    }

    @Tool(
            name = PROPOSE_CHANGE_TOOL,
            strict = true,
            description = """
                    为 My Agent 创建设置变更提案。仅当用户明确要求修改应用设置时使用。
                    此工具不会保存任何设置，只会显示审核卡片，供用户选择应用或取消。
                    允许修改的设置键包括 BASE_URL、API_KEY、MODEL_NAME、LANGUAGE、THEME、UI_FONT、
                    UI_FONT_SIZE、JVM_MEMORY_PROFILE、MAX_CONTEXT_TOKENS 和 MAX_OUTPUT_TOKENS。
                    """)
    public ToolResultBlock proposeSettingsChange(
            @ToolParam(
                    name = "changes",
                    description = "一个或多个请求修改的设置。settingKey 必须使用枚举值。")
            List<ChangeRequest> changes,
            @ToolParam(
                    name = "summary",
                    required = false,
                    description = "面向用户的简短变更摘要。")
            String summary) {
        LOGGER.info(() -> "设置工具调用：propose_settings_change，请求变更数="
                + (changes == null ? 0 : changes.size())
                + ", summaryChars=" + safeLength(summary));
        try {
            SettingsChangeProposal proposal = proposalFrom(changes, summary);
            if (!reserveUiCard()) {
                LOGGER.info("设置提案已抑制：本轮已经显示设置界面卡片");
                return alreadyShownResult();
            }
            // 这里展示的是待确认提案，不保存设置；保存动作必须由用户在 UI 卡片上明确触发。
            LOGGER.info(() -> "设置提案已交给界面显示：变更数=" + proposal.changes().size());
            // middleware 校验通过后才交付 UI，避免无效领域对象先进入 JavaFX 队列。
            interactionPublisher.publish(PROPOSE_CHANGE_TOOL, proposal, () -> proposalHandler.accept(proposal));
            return ToolResultBlock.text("""
                    设置变更提案已显示给用户。不要声称设置已经生效。
                    请告知用户审核提案，并选择“应用”或“取消”。
                    在用户响应前不要再次调用设置工具。
                    """);
        } catch (IllegalArgumentException exception) {
            String rejectionReason = proposalRejectionReason(changes, exception);
            LOGGER.info(() -> "设置提案被拒绝：" + rejectionReason);
            // 构造领域对象前失败时也要通知 middleware，避免把明确的约束错误误报为“没有发布对象”。
            interactionPublisher.reject(PROPOSE_CHANGE_TOOL, rejectionReason);
            return ToolResultBlock.error(exception.getMessage());
        }
    }

    @Tool(
            name = ASK_QUESTION_TOOL,
            strict = true,
            description = """
                    向用户提出设置澄清问题，可提供选项按钮和自定义输入框。
                    当设置请求缺少必要值，或存在多个合理选项时使用。
                    问题和选项必须直接对应用户正在修改的同一个设置，禁止改问无关设置。
                    prompt 必须是一句不超过 80 个字符的简短问句；不要在其中重复 options、解释背景，
                    或连续提出多个问题。
                    """)
    public ToolResultBlock askSettingsQuestion(
            @ToolParam(
                    name = "prompt",
                    description = "要显示给用户的一句简短问句（不超过 80 个字符），必须明确指向用户原本要求的同一个设置。")
            String prompt,
            @ToolParam(name = "options", description = "同一目标设置的建议答案按钮，最多四个；不得混入其他设置的值。")
            List<OptionRequest> options,
            @ToolParam(name = "customInputAllowed", description = "是否显示自定义文本输入框。")
            Boolean customInputAllowed,
            @ToolParam(
                    name = "customInputPrompt",
                    required = false,
                    description = "自定义输入框的占位提示文字。")
            String customInputPrompt) {
        LOGGER.info(() -> "设置工具调用：ask_settings_question，问题字符数=" + safeLength(prompt)
                + ", options=" + (options == null ? 0 : options.size())
                + ", customInputAllowed=" + Boolean.TRUE.equals(customInputAllowed));
        try {
            SettingsQuestion question = questionFrom(prompt, options, customInputAllowed, customInputPrompt);
            if (!reserveUiCard()) {
                LOGGER.info("设置问题已抑制：本轮已经显示设置界面卡片");
                return alreadyShownResult();
            }
            LOGGER.info(() -> "设置问题已交给界面显示：选项数=" + question.options().size()
                    + ", customInputAllowed=" + question.customInputAllowed());
            interactionPublisher.publish(ASK_QUESTION_TOOL, question, () -> questionHandler.accept(question));
            return ToolResultBlock.text("""
                    设置澄清问题已显示给用户。
                    不要在最终文本中重复问题或列出选项，界面卡片已经展示这些内容。
                    在用户响应前不要再次调用设置工具。
                    """);
        } catch (IllegalArgumentException exception) {
            LOGGER.info(() -> "设置问题被拒绝：" + exception.getMessage());
            interactionPublisher.reject(ASK_QUESTION_TOOL, exception.getMessage());
            return ToolResultBlock.error(exception.getMessage());
        }
    }

    private String proposalRejectionReason(List<ChangeRequest> changes, IllegalArgumentException exception) {
        if (changes != null && changes.stream()
                .filter(java.util.Objects::nonNull)
                .anyMatch(change -> AllowedSetting.Key.UI_FONT_SIZE.equals(change.settingKey()))) {
            return "UI_FONT_SIZE 仅支持 13-18 的整数，当前提案值不合法";
        }
        return exception.getMessage() == null || exception.getMessage().isBlank()
                ? "设置提案参数未通过领域校验"
                : exception.getMessage();
    }

    @Tool(
            name = INSPECT_TOOL,
            strict = true,
            description = """
                    读取当前 My Agent 设置。当用户要求查看、展示、核对或排查设置，
                    或询问设置工具是否可用时使用。敏感值会被脱敏。
                    """)
    public ToolResultBlock inspectCurrentSettings() {
        LOGGER.info("设置工具调用：inspect_current_settings");
        return ToolResultBlock.text(currentSettingsSummary());
    }

    private boolean reserveUiCard() {
        // 一次聊天轮次最多只应创建一个设置 UI 卡片。部分较弱模型在成功调用后会循环调用
        // 澄清类工具，此守卫用于保护桌面 UI 不被重复卡片淹没。
        return uiCardShown.compareAndSet(false, true);
    }

    private ToolResultBlock alreadyShownResult() {
        return ToolResultBlock.text("""
                本轮对话已经向用户显示了设置界面卡片。
                不要再次调用设置工具，请等待用户选择选项、“应用”或“取消”。
                """);
    }

    private SettingsChangeProposal proposalFrom(List<ChangeRequest> requests, String summary) {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalArgumentException("changes 不能为空。");
        }
        List<SettingChange> changes = new ArrayList<>();
        for (ChangeRequest request : requests) {
            if (request == null || request.settingKey() == null) {
                throw new IllegalArgumentException("settingKey 不能为空。");
            }
            // AllowedSetting 是模型可修改配置的白名单入口，顺便完成归一化、脱敏展示和重启标记。
            SettingChange change = AllowedSetting.fromKey(request.settingKey())
                    .change(settings, request.proposedValue());
            if (!change.currentValue().equals(change.proposedValue())) {
                changes.add(change);
            }
        }
        if (changes.isEmpty()) {
            throw new IllegalArgumentException("没有需要修改的设置。");
        }
        return new SettingsChangeProposal(summary, changes);
    }

    private SettingsQuestion questionFrom(
            String prompt,
            List<OptionRequest> optionRequests,
            Boolean customInputAllowed,
            String customInputPrompt) {
        if (prompt == null || prompt.isBlank()) {
            throw new IllegalArgumentException("prompt 不能为空。");
        }
        validateQuestionPrompt(prompt);
        List<SettingsOption> options = new ArrayList<>();
        if (optionRequests != null) {
            for (OptionRequest option : optionRequests) {
                if (options.size() >= 4) {
                    // 澄清问题保持轻量，避免模型一次给太多按钮导致卡片拥挤。
                    break;
                }
                if (option == null) {
                    continue;
                }
                options.add(new SettingsOption(option.id(), option.label(), option.value()));
            }
        }
        boolean allowCustomInput = Boolean.TRUE.equals(customInputAllowed);
        if (options.isEmpty() && !allowCustomInput) {
            throw new IllegalArgumentException("问题至少需要提供选项或允许自定义输入。");
        }
        return new SettingsQuestion(prompt, options, allowCustomInput, customInputPrompt);
    }

    /**
     * 问题卡是紧凑的交互控件，不应承载完整教程或多轮追问；将长度和句数约束放在工具边界，
     * 即使模型忽略了 schema 描述，也不会把大段解释直接塞进桌面 UI。
     */
    private void validateQuestionPrompt(String prompt) {
        String normalized = prompt.trim();
        if (normalized.length() > MAX_QUESTION_PROMPT_CHARS) {
            throw new IllegalArgumentException("设置问题必须控制在 80 个字符以内，并只询问一个问题。");
        }
        if (normalized.indexOf('\n') >= 0 || normalized.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("设置问题必须是一行简短问句，不得包含换行。");
        }
        int sentenceTerminators = 0;
        for (int index = 0; index < normalized.length(); index++) {
            char character = normalized.charAt(index);
            if (character == '。' || character == '！' || character == '!' || character == '？'
                    || character == '?' || character == '.') {
                sentenceTerminators++;
            }
        }
        if (sentenceTerminators > 1) {
            throw new IllegalArgumentException("设置问题只能包含一句问句，不要连续提出多个问题。");
        }
    }

    private String currentSettingsSummary() {
        StringBuilder summary = new StringBuilder("当前 My Agent 设置：\n");
        for (AllowedSetting setting : AllowedSetting.values()) {
            String value = setting.currentDisplayValue(settings);
            summary.append("- ")
                    .append(setting.key())
                    .append(": ")
                    .append(value == null || value.isBlank() ? "（未设置）" : value)
                    .append('\n');
        }
        return summary.toString();
    }

    private int safeLength(String text) {
        return text == null ? 0 : text.length();
    }

    public record ChangeRequest(
            // record 字段上的 ToolParam 会生成 AgentScope 工具 schema；字段名是外部契约，必须保持稳定。
            @ToolParam(name = "settingKey", description = "设置键枚举值。")
            AllowedSetting.Key settingKey,
            @ToolParam(name = "proposedValue", description = "请求设置的值。")
            String proposedValue) {
    }

    public record OptionRequest(
            @ToolParam(name = "id", description = "稳定的选项标识。")
            String id,
            @ToolParam(name = "label", description = "按钮显示文字。")
            String label,
            @ToolParam(name = "value", description = "选中后传回模型的值。")
            String value) {
    }
}
