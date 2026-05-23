package dev.agentops.orchestrator.agent;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class AgentResult<T> {
    private T output;
    private double confidence;
    private String reasoning;
    private List<String> evidence;
    private int totalTokensUsed;
    private double totalCostUsd;
    @Builder.Default
    private Instant completedAt = Instant.now();
}
