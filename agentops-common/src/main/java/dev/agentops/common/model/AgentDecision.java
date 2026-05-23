package dev.agentops.common.model;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class AgentDecision {
    private String incidentId;
    private String agentName;
    private String action;
    private String reasoning;
    private String modelUsed;
    private int tokensUsed;
    private double cost;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
