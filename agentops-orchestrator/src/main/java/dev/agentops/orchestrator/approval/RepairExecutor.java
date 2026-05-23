package dev.agentops.orchestrator.approval;

import dev.agentops.common.model.RepairProposal;
import dev.agentops.common.model.RepairProposal.ApprovalStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;

@Component
@Slf4j
public class RepairExecutor {

    @Value("${agentops.target-app.base-url:http://localhost:8081}")
    private String targetAppBaseUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    public boolean execute(RepairProposal proposal) {
        log.info("Executing repair: type={}, command={}", proposal.getRepairType(), proposal.getCommand());

        try {
            boolean success = switch (proposal.getRepairType()) {
                case "CLEAR_FAULT" -> executeClearFault();
                case "RESTART_SERVICE" -> executeRestart();
                case "SCALE_UP" -> executeScaleUp();
                case "CONFIG_CHANGE" -> executeConfigChange(proposal.getCommand());
                case "CIRCUIT_BREAK" -> executeCircuitBreak();
                default -> {
                    log.warn("Unknown repair type: {}", proposal.getRepairType());
                    yield false;
                }
            };

            if (success) {
                proposal.setApprovalStatus(ApprovalStatus.EXECUTED);
                proposal.setExecutedAt(Instant.now());
                log.info("Repair executed successfully: {}", proposal.getRepairType());
            } else {
                proposal.setApprovalStatus(ApprovalStatus.FAILED);
                log.error("Repair execution failed: {}", proposal.getRepairType());
            }
            return success;
        } catch (Exception e) {
            proposal.setApprovalStatus(ApprovalStatus.FAILED);
            log.error("Repair execution threw exception", e);
            return false;
        }
    }

    private boolean executeClearFault() {
        try {
            restTemplate.delete(targetAppBaseUrl + "/faults/clear");
            return true;
        } catch (Exception e) {
            log.error("Failed to clear faults: {}", e.getMessage());
            return false;
        }
    }

    private boolean executeRestart() {
        log.info("Service restart requested — in production this would trigger k8s rolling restart");
        return true;
    }

    private boolean executeScaleUp() {
        log.info("Scale-up requested — in production this would adjust HPA or add replicas");
        return true;
    }

    private boolean executeConfigChange(String command) {
        log.info("Config change: {}", command);
        return true;
    }

    private boolean executeCircuitBreak() {
        log.info("Circuit breaker enabled — in production this would toggle a feature flag");
        return true;
    }
}
