package com.myagent.myagent.llm.middleware;

import com.myagent.myagent.llm.interaction.UiInteractionCheck;
import com.myagent.myagent.llm.interaction.UiInteractionValidationContext;
import com.myagent.myagent.llm.interaction.UiInteractionValidationException;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.middleware.ActingInput;
import io.agentscope.core.middleware.MiddlewareBase;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 仅包裹会生成 UI 的工具调用，执行后找到对应检查器并校验领域对象。
 */
public final class UiInteractionValidationMiddleware implements MiddlewareBase {
    private static final Logger LOGGER = Logger.getLogger(UiInteractionValidationMiddleware.class.getName());

    private final List<UiInteractionCheck> checks;

    public UiInteractionValidationMiddleware(List<UiInteractionCheck> checks) {
        this.checks = List.copyOf(checks == null ? List.of() : checks);
    }

    @Override
    public Flux<AgentEvent> onActing(
            Agent agent,
            RuntimeContext ctx,
            ActingInput input,
            Function<ActingInput, Flux<AgentEvent>> next) {
        UiInteractionValidationContext validation = ctx.get(UiInteractionValidationContext.class);
        if (validation == null || input.toolCalls().stream().noneMatch(this::requiresCheck)) {
            return next.apply(input);
        }
        // concatWith 的 defer 在工具批次完全执行后运行；这里抛出的专用异常会沿 Reactor 链进入 onError，
        // 不需要额外模型调用，也不会把校验提示写入当前会话。
        return next.apply(input).concatWith(Flux.defer(() -> {
            validateGeneratedInteractions(validation, input.toolCalls());
            return Flux.empty();
        }));
    }

    @Override
    public Mono<String> onSystemPrompt(Agent agent, RuntimeContext ctx, String currentPrompt) {
        UiInteractionValidationContext validation = ctx.get(UiInteractionValidationContext.class);
        if (validation == null || validation.retrySystemContent().isBlank()) {
            return Mono.just(currentPrompt);
        }
        String base = currentPrompt == null ? "" : currentPrompt.trim();
        return Mono.just(base.isEmpty()
                ? validation.retrySystemContent()
                : base + "\n\n" + validation.retrySystemContent());
    }

    private boolean requiresCheck(ToolUseBlock toolCall) {
        return toolCall != null && checks.stream().anyMatch(check -> check.supports(toolCall.getName()));
    }

    private void validateGeneratedInteractions(
            UiInteractionValidationContext validation,
            List<ToolUseBlock> toolCalls) {
        for (ToolUseBlock toolCall : toolCalls) {
            if (toolCall == null) {
                continue;
            }
            for (UiInteractionCheck check : checks) {
                if (!check.supports(toolCall.getName())) {
                    continue;
                }
                Object interaction = validation.interactionFor(toolCall.getName());
                if (interaction == null) {
                    String rejectionReason = validation.rejectionReasonFor(toolCall.getName());
                    throw validationFailure(
                            check,
                            toolCall.getName(),
                            rejectionReason == null
                                    ? "工具执行后没有发布可校验的 UI 交互对象"
                                    : rejectionReason,
                            null);
                }
                try {
                    check.check(toolCall.getName(), interaction);
                    validation.deliver(toolCall.getName());
                } catch (RuntimeException exception) {
                    throw validationFailure(
                            check,
                            toolCall.getName(),
                            exception.getMessage(),
                            exception);
                }
            }
        }
    }

    private UiInteractionValidationException validationFailure(
            UiInteractionCheck check,
            String toolName,
            String reason,
            RuntimeException cause) {
        String message = "UI 交互校验失败：tool=" + toolName + ", reason=" + reason;
        LOGGER.log(Level.WARNING, message, cause);
        if (cause == null) {
            return new UiInteractionValidationException(
                    toolName,
                    message,
                    check.retrySystemContent(toolName, reason));
        }
        return new UiInteractionValidationException(
                toolName,
                message,
                check.retrySystemContent(toolName, reason),
                cause);
    }
}
