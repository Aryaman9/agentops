package dev.agentops.orchestrator.agent;

import dev.agentops.common.model.AgentDecision;
import dev.agentops.common.model.CostRecord;
import lombok.Getter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Getter
public class AgentContext {
    private final String incidentId;
    private final List<AgentDecision> decisions = new ArrayList<>();
    private final List<CostRecord> costs = new ArrayList<>();
    private final Map<String, Object> memory = new HashMap<>();

    public AgentContext(String incidentId) {
        this.incidentId = incidentId;
    }

    public void recordDecision(AgentDecision decision) {
        decisions.add(decision);
    }

    public void recordCost(CostRecord cost) {
        costs.add(cost);
    }

    public double getTotalCost() {
        return costs.stream().mapToDouble(CostRecord::getCostUsd).sum();
    }

    public int getTotalTokens() {
        return costs.stream().mapToInt(c -> c.getInputTokens() + c.getOutputTokens()).sum();
    }

    public void remember(String key, Object value) {
        memory.put(key, value);
    }

    @SuppressWarnings("unchecked")
    public <T> T recall(String key) {
        return (T) memory.get(key);
    }
}
