package dev.agentops.orchestrator.approval;

import dev.agentops.common.model.RepairProposal;
import dev.agentops.common.model.RepairProposal.ApprovalStatus;
import dev.agentops.common.model.RepairProposal.RiskLevel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ApprovalGate {

    @Value("${agentops.approval.auto-approve-threshold:0.85}")
    private double autoApproveThreshold;

    @Value("${agentops.approval.notify-threshold:0.70}")
    private double notifyThreshold;

    public ApprovalDecision evaluate(RepairProposal proposal) {
        double confidence = proposal.getConfidence();
        RiskLevel risk = proposal.getRisk();

        if (confidence >= autoApproveThreshold && risk == RiskLevel.LOW) {
            log.info("Auto-approving repair: confidence={}, risk={}", confidence, risk);
            proposal.setApprovalStatus(ApprovalStatus.AUTO_APPROVED);
            return new ApprovalDecision(Action.AUTO_EXECUTE, "High confidence, low risk — auto-approved");
        }

        if (confidence >= notifyThreshold && risk != RiskLevel.HIGH) {
            log.info("Notifying + executing repair: confidence={}, risk={}", confidence, risk);
            proposal.setApprovalStatus(ApprovalStatus.AUTO_APPROVED);
            return new ApprovalDecision(Action.EXECUTE_WITH_NOTIFICATION, "Moderate confidence — executing with notification");
        }

        log.info("Blocking repair for human approval: confidence={}, risk={}", confidence, risk);
        proposal.setApprovalStatus(ApprovalStatus.PENDING);
        return new ApprovalDecision(Action.AWAIT_HUMAN_APPROVAL, "Low confidence or high risk — requires human approval");
    }

    public enum Action {
        AUTO_EXECUTE,
        EXECUTE_WITH_NOTIFICATION,
        AWAIT_HUMAN_APPROVAL
    }

    public record ApprovalDecision(Action action, String reason) {}
}
