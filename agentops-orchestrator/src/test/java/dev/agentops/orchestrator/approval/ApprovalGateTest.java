package dev.agentops.orchestrator.approval;

import dev.agentops.common.model.RepairProposal;
import dev.agentops.common.model.RepairProposal.ApprovalStatus;
import dev.agentops.common.model.RepairProposal.RiskLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApprovalGateTest {

    private ApprovalGate approvalGate;

    @BeforeEach
    void setUp() {
        approvalGate = new ApprovalGate();
        ReflectionTestUtils.setField(approvalGate, "autoApproveThreshold", 0.85);
        ReflectionTestUtils.setField(approvalGate, "notifyThreshold", 0.70);
    }

    private RepairProposal buildProposal(double confidence, RiskLevel risk) {
        return RepairProposal.builder()
                .incidentId("test-incident-1")
                .repairType("CLEAR_FAULT")
                .description("Clear injected fault")
                .command("DELETE /faults/clear")
                .confidence(confidence)
                .risk(risk)
                .steps(List.of("step 1"))
                .build();
    }

    @Nested
    @DisplayName("Auto-execute decisions")
    class AutoExecute {

        @Test
        @DisplayName("High confidence + LOW risk → AUTO_EXECUTE")
        void highConfidenceLowRisk_autoExecutes() {
            RepairProposal proposal = buildProposal(0.92, RiskLevel.LOW);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AUTO_EXECUTE);
            assertThat(proposal.getApprovalStatus()).isEqualTo(ApprovalStatus.AUTO_APPROVED);
        }

        @Test
        @DisplayName("Exactly at threshold (0.85) + LOW risk → AUTO_EXECUTE")
        void exactlyAtThreshold_autoExecutes() {
            RepairProposal proposal = buildProposal(0.85, RiskLevel.LOW);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AUTO_EXECUTE);
        }
    }

    @Nested
    @DisplayName("Execute with notification decisions")
    class NotifyAndExecute {

        @Test
        @DisplayName("High confidence + MEDIUM risk → EXECUTE_WITH_NOTIFICATION")
        void highConfidenceMediumRisk_notifiesAndExecutes() {
            RepairProposal proposal = buildProposal(0.90, RiskLevel.MEDIUM);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.EXECUTE_WITH_NOTIFICATION);
            assertThat(proposal.getApprovalStatus()).isEqualTo(ApprovalStatus.AUTO_APPROVED);
        }

        @Test
        @DisplayName("Moderate confidence (0.75) + LOW risk → EXECUTE_WITH_NOTIFICATION")
        void moderateConfidenceLowRisk_notifiesAndExecutes() {
            RepairProposal proposal = buildProposal(0.75, RiskLevel.LOW);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.EXECUTE_WITH_NOTIFICATION);
        }

        @Test
        @DisplayName("Exactly at notify threshold (0.70) + MEDIUM risk → EXECUTE_WITH_NOTIFICATION")
        void exactlyAtNotifyThreshold_notifies() {
            RepairProposal proposal = buildProposal(0.70, RiskLevel.MEDIUM);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.EXECUTE_WITH_NOTIFICATION);
        }
    }

    @Nested
    @DisplayName("Await human approval decisions")
    class AwaitHuman {

        @Test
        @DisplayName("Low confidence (0.50) → AWAIT_HUMAN_APPROVAL")
        void lowConfidence_requiresHumanApproval() {
            RepairProposal proposal = buildProposal(0.50, RiskLevel.LOW);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AWAIT_HUMAN_APPROVAL);
            assertThat(proposal.getApprovalStatus()).isEqualTo(ApprovalStatus.PENDING);
        }

        @Test
        @DisplayName("High confidence + HIGH risk → AWAIT_HUMAN_APPROVAL")
        void highConfidenceHighRisk_requiresHumanApproval() {
            RepairProposal proposal = buildProposal(0.95, RiskLevel.HIGH);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AWAIT_HUMAN_APPROVAL);
            assertThat(proposal.getApprovalStatus()).isEqualTo(ApprovalStatus.PENDING);
        }

        @Test
        @DisplayName("Moderate confidence (0.75) + HIGH risk → AWAIT_HUMAN_APPROVAL")
        void moderateConfidenceHighRisk_requiresHumanApproval() {
            RepairProposal proposal = buildProposal(0.75, RiskLevel.HIGH);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AWAIT_HUMAN_APPROVAL);
        }

        @Test
        @DisplayName("Just below notify threshold (0.69) → AWAIT_HUMAN_APPROVAL")
        void justBelowNotifyThreshold_requiresHumanApproval() {
            RepairProposal proposal = buildProposal(0.69, RiskLevel.LOW);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AWAIT_HUMAN_APPROVAL);
        }
    }

    @Nested
    @DisplayName("Edge cases")
    class EdgeCases {

        @Test
        @DisplayName("Zero confidence → AWAIT_HUMAN_APPROVAL")
        void zeroConfidence_requiresHumanApproval() {
            RepairProposal proposal = buildProposal(0.0, RiskLevel.LOW);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AWAIT_HUMAN_APPROVAL);
        }

        @Test
        @DisplayName("Perfect confidence (1.0) + LOW risk → AUTO_EXECUTE")
        void perfectConfidenceLowRisk_autoExecutes() {
            RepairProposal proposal = buildProposal(1.0, RiskLevel.LOW);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.action()).isEqualTo(ApprovalGate.Action.AUTO_EXECUTE);
        }

        @Test
        @DisplayName("Decision includes a reason")
        void decisionIncludesReason() {
            RepairProposal proposal = buildProposal(0.50, RiskLevel.HIGH);
            ApprovalGate.ApprovalDecision decision = approvalGate.evaluate(proposal);

            assertThat(decision.reason()).isNotNull().isNotBlank();
        }
    }
}
