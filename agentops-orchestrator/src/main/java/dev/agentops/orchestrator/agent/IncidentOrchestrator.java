package dev.agentops.orchestrator.agent;

import dev.agentops.common.event.AnomalyDetectedEvent;
import dev.agentops.common.event.DiagnosisCompleteEvent;
import dev.agentops.common.model.AgentState;
import dev.agentops.common.model.Incident;
import dev.agentops.common.model.RepairProposal;
import dev.agentops.orchestrator.approval.ApprovalController;
import dev.agentops.orchestrator.approval.ApprovalGate;
import dev.agentops.orchestrator.approval.RepairExecutor;
import dev.agentops.orchestrator.websocket.DashboardEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
@RequiredArgsConstructor
public class IncidentOrchestrator {

    private final DiagnosisAgent diagnosisAgent;
    private final RepairAgent repairAgent;
    private final ApprovalGate approvalGate;
    private final RepairExecutor repairExecutor;
    private final ApprovalController approvalController;
    private final ApplicationEventPublisher eventPublisher;
    private final DashboardEventPublisher dashboardPublisher;
    private final Map<String, Incident> activeIncidents = new ConcurrentHashMap<>();

    @EventListener
    @Async
    public void onAnomalyDetected(AnomalyDetectedEvent event) {
        Incident incident = event.getIncident();
        log.info("Incident orchestrator received anomaly: id={}, type={}", incident.getId(), incident.getDetectedFaultType());

        activeIncidents.put(incident.getId(), incident);
        incident.setState(AgentState.DIAGNOSING);

        dashboardPublisher.publishAgentTrace("IncidentOrchestrator", "diagnosis_started",
                "Starting diagnosis for " + incident.getDetectedFaultType() + " (id=" + incident.getId() + ")");

        // Phase 1: Diagnosis
        AgentContext diagCtx = new AgentContext(incident.getId());
        AgentResult<DiagnosisAgent.DiagnosisResult> diagResult = diagnosisAgent.execute(diagCtx, incident);

        if (diagResult.getOutput() == null) {
            incident.setState(AgentState.FAILED);
            dashboardPublisher.publishAgentTrace("DiagnosisAgent", "diagnosis_failed",
                    "Could not determine root cause for incident " + incident.getId());
            return;
        }

        var diagnosis = diagResult.getOutput();
        incident.setState(AgentState.DIAGNOSIS_COMPLETE);

        log.info("Diagnosis complete: root_cause={}, confidence={}, fix={}",
                diagnosis.rootCause(), diagnosis.confidence(), diagnosis.recommendedFix());

        dashboardPublisher.publishAgentTrace("DiagnosisAgent", "diagnosis_complete",
                String.format("Root cause: %s | Confidence: %.0f%% | Fix: %s",
                        diagnosis.rootCause(), diagnosis.confidence() * 100, diagnosis.recommendedFix()));

        eventPublisher.publishEvent(new DiagnosisCompleteEvent(
                this, incident, diagnosis.rootCause(), diagnosis.confidence()));

        // Phase 2: Repair proposal
        var repairInput = new RepairAgent.RepairInput(
                incident.getId(),
                incident.getDetectedFaultType().name(),
                diagnosis.rootCause(),
                diagnosis.confidence(),
                diagnosis.recommendedFix()
        );

        AgentContext repairCtx = new AgentContext(incident.getId());
        AgentResult<RepairProposal> repairResult = repairAgent.execute(repairCtx, repairInput);

        if (repairResult.getOutput() == null) {
            dashboardPublisher.publishAgentTrace("RepairAgent", "repair_failed",
                    "Could not generate repair proposal for incident " + incident.getId());
            return;
        }

        RepairProposal proposal = repairResult.getOutput();
        dashboardPublisher.publishAgentTrace("RepairAgent", "repair_proposed",
                String.format("Proposed: %s (confidence=%.0f%%, risk=%s) — %s",
                        proposal.getRepairType(), proposal.getConfidence() * 100,
                        proposal.getRisk(), proposal.getDescription()));

        // Phase 3: Approval gate
        var decision = approvalGate.evaluate(proposal);
        log.info("Approval decision: action={}, reason={}", decision.action(), decision.reason());

        switch (decision.action()) {
            case AUTO_EXECUTE, EXECUTE_WITH_NOTIFICATION -> {
                incident.setState(AgentState.REPAIRING);
                boolean success = repairExecutor.execute(proposal);
                incident.setState(success ? AgentState.REPAIRED : AgentState.FAILED);
                dashboardPublisher.publishAgentTrace("RepairExecutor",
                        success ? "repair_auto_executed" : "repair_auto_failed",
                        String.format("Auto-%s: %s — %s",
                                success ? "executed" : "failed", proposal.getRepairType(), decision.reason()));
            }
            case AWAIT_HUMAN_APPROVAL -> {
                incident.setState(AgentState.AWAITING_APPROVAL);
                approvalController.addPendingApproval(proposal);
            }
        }
    }

    public Map<String, Incident> getActiveIncidents() {
        return Map.copyOf(activeIncidents);
    }
}
