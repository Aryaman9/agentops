package dev.agentops.common.model;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class RepairProposal {
    private String incidentId;
    private String repairType;
    private String description;
    private String command;
    private double confidence;
    private RiskLevel risk;
    private List<String> steps;
    @Builder.Default
    private ApprovalStatus approvalStatus = ApprovalStatus.PENDING;
    @Builder.Default
    private Instant proposedAt = Instant.now();
    private Instant executedAt;

    public enum RiskLevel { LOW, MEDIUM, HIGH }
    public enum ApprovalStatus { PENDING, AUTO_APPROVED, HUMAN_APPROVED, REJECTED, EXECUTED, FAILED }
}
