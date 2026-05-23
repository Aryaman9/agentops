package dev.agentops.orchestrator.agent;

import dev.agentops.common.model.AgentDecision;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;

/**
 * Template Method pattern for agent execution.
 * Each agent implements: sense -> think -> act -> reflect
 */
@Slf4j
public abstract class AgentLoop<I, O> {

    public final AgentResult<O> execute(AgentContext ctx, I input) {
        log.info("[{}] Starting execution for incident={}", getAgentName(), ctx.getIncidentId());

        var observations = sense(ctx, input);
        var reasoning = think(ctx, observations);
        var result = act(ctx, reasoning);
        reflect(ctx, input, result);

        ctx.recordDecision(AgentDecision.builder()
                .incidentId(ctx.getIncidentId())
                .agentName(getAgentName())
                .action("execute_complete")
                .reasoning(result.getReasoning())
                .tokensUsed(ctx.getTotalTokens())
                .cost(ctx.getTotalCost())
                .timestamp(Instant.now())
                .build());

        log.info("[{}] Completed: confidence={}, cost=${}, tokens={}",
                getAgentName(), result.getConfidence(), ctx.getTotalCost(), ctx.getTotalTokens());

        return result;
    }

    protected abstract String getAgentName();

    protected abstract Observations sense(AgentContext ctx, I input);

    protected abstract Reasoning think(AgentContext ctx, Observations observations);

    protected abstract AgentResult<O> act(AgentContext ctx, Reasoning reasoning);

    protected void reflect(AgentContext ctx, I input, AgentResult<O> result) {
        // Override for post-execution learning/logging
    }

    public record Observations(java.util.Map<String, Object> data) {
        public <T> T get(String key) {
            @SuppressWarnings("unchecked")
            T value = (T) data.get(key);
            return value;
        }
    }

    public record Reasoning(String conclusion, double confidence, java.util.List<String> steps) {}
}
