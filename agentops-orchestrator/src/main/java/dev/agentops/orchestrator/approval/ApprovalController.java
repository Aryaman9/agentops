package dev.agentops.orchestrator.approval;

import dev.agentops.common.model.RepairProposal;
import dev.agentops.common.model.RepairProposal.ApprovalStatus;
import dev.agentops.orchestrator.websocket.DashboardEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/approvals")
@Slf4j
@RequiredArgsConstructor
public class ApprovalController {

    private final RepairExecutor repairExecutor;
    private final DashboardEventPublisher dashboardPublisher;
    private final Map<String, RepairProposal> pendingApprovals = new ConcurrentHashMap<>();

    public void addPendingApproval(RepairProposal proposal) {
        pendingApprovals.put(proposal.getIncidentId(), proposal);
        dashboardPublisher.publishAgentTrace("ApprovalGate", "awaiting_approval",
                String.format("Repair '%s' for incident %s needs human approval (confidence=%.0f%%, risk=%s)",
                        proposal.getRepairType(), proposal.getIncidentId(),
                        proposal.getConfidence() * 100, proposal.getRisk()));
    }

    @GetMapping
    public Collection<RepairProposal> getPendingApprovals() {
        return pendingApprovals.values();
    }

    @PostMapping("/{incidentId}/approve")
    public ResponseEntity<String> approve(@PathVariable String incidentId) {
        RepairProposal proposal = pendingApprovals.get(incidentId);
        if (proposal == null) {
            return ResponseEntity.notFound().build();
        }

        proposal.setApprovalStatus(ApprovalStatus.HUMAN_APPROVED);
        boolean success = repairExecutor.execute(proposal);
        pendingApprovals.remove(incidentId);

        dashboardPublisher.publishAgentTrace("RepairExecutor",
                success ? "repair_executed" : "repair_failed",
                String.format("Repair '%s' %s for incident %s",
                        proposal.getRepairType(), success ? "executed successfully" : "FAILED", incidentId));

        return ResponseEntity.ok(success ? "Repair executed" : "Repair failed");
    }

    @PostMapping("/{incidentId}/reject")
    public ResponseEntity<String> reject(@PathVariable String incidentId) {
        RepairProposal proposal = pendingApprovals.remove(incidentId);
        if (proposal == null) {
            return ResponseEntity.notFound().build();
        }

        proposal.setApprovalStatus(ApprovalStatus.REJECTED);
        dashboardPublisher.publishAgentTrace("ApprovalGate", "repair_rejected",
                "Human rejected repair for incident " + incidentId);

        return ResponseEntity.ok("Repair rejected");
    }
}
