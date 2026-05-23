package dev.agentops.orchestrator.routing;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ModelRouter {
    private final OpenRouterClient openRouterClient;

    public enum TaskComplexity {
        TRIAGE,    // Haiku — fast, cheap classification
        ANALYSIS,  // Sonnet — balanced reasoning
        DEEP       // Opus — complex multi-step reasoning
    }

    public ModelClient route(TaskComplexity complexity) {
        return openRouterClient;
    }

    public String modelForComplexity(TaskComplexity complexity) {
        return switch (complexity) {
            case TRIAGE -> "anthropic/claude-3.5-haiku";
            case ANALYSIS -> "anthropic/claude-sonnet-4";
            case DEEP -> "anthropic/claude-sonnet-4";
        };
    }

    public OpenRouterClient getOpenRouterClient() {
        return openRouterClient;
    }
}
