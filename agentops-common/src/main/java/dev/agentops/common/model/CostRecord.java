package dev.agentops.common.model;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;

@Data
@Builder
public class CostRecord {
    private String incidentId;
    private String agentName;
    private String model;
    private int inputTokens;
    private int outputTokens;
    private double costUsd;
    @Builder.Default
    private Instant timestamp = Instant.now();
}
