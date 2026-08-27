package com.myagent.myagent.llm.middleware;

import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.middleware.ModelCallInput;
import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ToolSchema;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * 计时中间件
 */
public class TimingMiddleware implements MiddlewareBase {
    private static final Logger LOGGER = Logger.getLogger(TimingMiddleware.class.getName());

    @Override
    public Flux<AgentEvent> onModelCall(Agent agent, RuntimeContext ctx, ModelCallInput input, Function<ModelCallInput, Flux<AgentEvent>> next) {
        // ModelCallInput 是 AgentScope 已经完成 system prompt、历史消息和工具 schema
        // 组装后的边界；在这里记录比在 MainController 里打印请求参数更接近
        // 真正交给模型适配器的内容。API Key 等敏感值只做最小脱敏，避免调试日志泄露凭据。
        LOGGER.info(() -> """
                [model-call] agent=%s
                --- messages ---
                %s
                --- tools ---
                %s
                """.formatted(
                agent.getName(),
                formatMessages(input.messages()),
                formatTools(input.tools())));
        long startTime = System.currentTimeMillis();
        return next.apply(input).doFinally(_ -> {
            long endTime = System.currentTimeMillis();
            LOGGER.info("[timing] " + agent.getName() + ": " + (endTime - startTime) + "ms");
        });
    }

    private String formatMessages(List<Msg> messages) {
        if (messages == null || messages.isEmpty()) {
            return "(none)";
        }
        StringBuilder output = new StringBuilder();
        for (int index = 0; index < messages.size(); index++) {
            Msg message = messages.get(index);
            output.append('#').append(index + 1)
                    .append(" role=").append(message.getRole())
                    .append('\n')
                    .append(redact(message.getTextContent()))
                    .append('\n');
        }
        return output.toString();
    }

    private String formatTools(List<ToolSchema> tools) {
        if (tools == null || tools.isEmpty()) {
            return "(none)";
        }
        StringBuilder output = new StringBuilder();
        for (ToolSchema tool : tools) {
            output.append("- ").append(tool.getName())
                    .append("\n  description: ").append(redact(tool.getDescription()))
                    .append("\n  parameters: ").append(redact(String.valueOf(tool.getParameters())))
                    .append("\n");
        }
        return output.toString();
    }

    private String redact(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        // 只遮盖常见配置键后的值；工具描述和普通提示词不应因此被整体截断。
        return value.replaceAll("(?i)(api[_-]?key\\s*[:=]\\s*)([^,\\n} ]+)", "$1<redacted>");
    }
}
