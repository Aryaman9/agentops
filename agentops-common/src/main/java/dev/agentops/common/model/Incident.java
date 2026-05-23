package dev.agentops.common.model;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class Incident {
    @Builder.Default
    private String id = UUID.randomUUID().toString();
    private FaultType detectedFaultType;
    private Severity severity;
    private String description;
    private double confidence;
    @Builder.Default
    private AgentState state = AgentState.MONITORING;
    @Builder.Default
    private Instant detectedAt = Instant.now();
    private Instant resolvedAt;
}
