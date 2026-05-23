package dev.agentops.orchestrator.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.agentops.common.model.RepairProposal;
import dev.agentops.orchestrator.routing.ModelClient.ChatRequest;
import dev.agentops.orchestrator.routing.ModelRouter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
@RequiredArgsConstructor
public class RepairAgent extends AgentLoop<RepairAgent.RepairInput, RepairProposal> {

    private final ModelRouter modelRouter;
    private final ObjectMapper objectMapper;

    private static final String SYSTEM_PROMPT = """
            You are an infrastructure repair agent. Given a diagnosis of an application issue,
            propose a concrete fix that can be executed automatically or with human approval.

            This is a fault-injection testing environment. The target application has a fault injection
            API at /faults/inject and /faults/clear. When the diagnosis indicates the issue was caused
            by an injected fault (latency spike, memory leak, etc.), the correct repair is CLEAR_FAULT.

            Available repair actions (choose exactly ONE):
            - CLEAR_FAULT: Clear injected faults via DELETE /faults/clear. Use for latency spikes, memory leaks, or any fault-injection scenario. Risk: LOW.
            - RESTART_SERVICE: Restart the affected service. Use for persistent state corruption or resource exhaustion not caused by injection. Risk: MEDIUM.
            - SCALE_UP: Increase resource allocation. Use for capacity issues. Risk: MEDIUM.
            - CONFIG_CHANGE: Modify application configuration. Use for misconfiguration issues. Risk: LOW.
            - ROLLBACK: Roll back a recent deployment. Use for regression bugs. Risk: HIGH.
            - CIRCUIT_BREAK: Enable circuit breaker. Use for cascading failures from dependencies. Risk: MEDIUM.

            IMPORTANT: For LATENCY_SPIKE and MEMORY_LEAK fault types, ALWAYS choose CLEAR_FAULT.

            Respond ONLY with this JSON (no other text):
            {
              "repair_type": "CLEAR_FAULT",
              "description": "Clear the injected latency fault",
              "command": "DELETE /faults/clear",
              "confidence": 0.9,
              "risk": "LOW",
              "steps": ["step 1", "step 2"],
              "reasoning": "The fault was injected for testing"
            }
            """;

    @Override
    protected String getAgentName() {
        return "RepairAgent";
    }

    @Override
    protected Observations sense(AgentContext ctx, RepairInput input) {
        Map<String, Object> data = new HashMap<>();
        data.put("incident_id", input.incidentId());
        data.put("fault_type", input.faultType());
        data.put("root_cause", input.rootCause());
        data.put("diagnosis_confidence", input.diagnosisConfidence());
        data.put("recommended_fix", input.recommendedFix());
        return new Observations(data);
    }

    @Override
    protected Reasoning think(AgentContext ctx, Observations observations) {
        String model = modelRouter.modelForComplexity(ModelRouter.TaskComplexity.ANALYSIS);
        var client = modelRouter.route(ModelRouter.TaskComplexity.ANALYSIS);

        String prompt = buildPrompt(observations);
        var response = client.chat(new ChatRequest(SYSTEM_PROMPT, prompt, model));
        ctx.recordCost(response.toCostRecord(ctx.getIncidentId(), getAgentName()));

        String content = response.content();
        double confidence = extractConfidence(content);
        return new Reasoning(content, confidence, List.of("RepairAgent analysis complete"));
    }

    @Override
    protected AgentResult<RepairProposal> act(AgentContext ctx, Reasoning reasoning) {
        RepairProposal proposal = parseProposal(ctx.getIncidentId(), reasoning.conclusion());

        return AgentResult.<RepairProposal>builder()
                .output(proposal)
                .confidence(reasoning.confidence())
                .reasoning(proposal.getDescription())
                .evidence(reasoning.steps())
                .totalTokensUsed(ctx.getTotalTokens())
                .totalCostUsd(ctx.getTotalCost())
                .build();
    }

    private String buildPrompt(Observations observations) {
        StringBuilder sb = new StringBuilder();
        sb.append("An infrastructure issue has been diagnosed. Please propose a repair:\n\n");

        String faultType = String.valueOf(observations.data().getOrDefault("fault_type", "UNKNOWN"));
        String rootCause = String.valueOf(observations.data().getOrDefault("root_cause", "Unknown"));

        // Clean up root_cause if it's raw JSON from monitor
        if (rootCause.startsWith("{")) {
            try {
                JsonNode node = objectMapper.readTree(rootCause);
                rootCause = node.has("reasoning") ? node.path("reasoning").asText() :
                           node.has("root_cause") ? node.path("root_cause").asText() : rootCause;
            } catch (Exception ignored) {}
        }

        sb.append("- fault_type: ").append(faultType).append("\n");
        sb.append("- root_cause: ").append(rootCause).append("\n");
        sb.append("- diagnosis_confidence: ").append(observations.data().getOrDefault("diagnosis_confidence", 0.5)).append("\n");

        String recommendedFix = String.valueOf(observations.data().getOrDefault("recommended_fix", ""));
        if (!recommendedFix.isBlank() && !"null".equals(recommendedFix)) {
            sb.append("- recommended_fix: ").append(recommendedFix).append("\n");
        }

        sb.append("\nRespond ONLY with the JSON repair proposal. Choose the repair_type value from the available actions.");
        return sb.toString();
    }

    private RepairProposal parseProposal(String incidentId, String text) {
        for (String candidate : findAllJsonObjects(text)) {
            try {
                JsonNode node = objectMapper.readTree(candidate);
                if (node.has("repair_type") || node.has("description")) {
                    List<String> steps = new ArrayList<>();
                    JsonNode stepsNode = node.path("steps");
                    if (stepsNode.isArray()) {
                        for (JsonNode s : stepsNode) steps.add(s.asText());
                    }

                    return RepairProposal.builder()
                            .incidentId(incidentId)
                            .repairType(node.path("repair_type").asText("UNKNOWN"))
                            .description(node.path("description").asText("No description"))
                            .command(node.path("command").asText(""))
                            .confidence(node.path("confidence").asDouble(0.5))
                            .risk(parseRisk(node.path("risk").asText("MEDIUM")))
                            .steps(steps)
                            .build();
                }
            } catch (Exception ignored) {}
        }
        log.warn("Could not parse repair proposal JSON, using defaults");
        return RepairProposal.builder()
                .incidentId(incidentId)
                .repairType("UNKNOWN")
                .description(text.length() > 200 ? text.substring(0, 200) : text)
                .command("")
                .confidence(0.3)
                .risk(RepairProposal.RiskLevel.HIGH)
                .steps(List.of("Manual investigation required"))
                .build();
    }

    private List<String> findAllJsonObjects(String text) {
        List<String> objects = new ArrayList<>();
        int i = 0;
        while (i < text.length()) {
            if (text.charAt(i) == '{') {
                int end = findMatchingBrace(text, i);
                if (end > i) {
                    objects.add(text.substring(i, end + 1));
                    i = end + 1;
                    continue;
                }
            }
            i++;
        }
        return objects;
    }

    private int findMatchingBrace(String s, int start) {
        if (start < 0) return -1;
        int depth = 0;
        for (int i = start; i < s.length(); i++) {
            if (s.charAt(i) == '{') depth++;
            else if (s.charAt(i) == '}') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }

    private RepairProposal.RiskLevel parseRisk(String risk) {
        return switch (risk.toUpperCase()) {
            case "LOW" -> RepairProposal.RiskLevel.LOW;
            case "HIGH" -> RepairProposal.RiskLevel.HIGH;
            default -> RepairProposal.RiskLevel.MEDIUM;
        };
    }

    private double extractConfidence(String text) {
        for (String candidate : findAllJsonObjects(text)) {
            try {
                JsonNode node = objectMapper.readTree(candidate);
                if (node.has("confidence")) {
                    return node.path("confidence").asDouble(0.5);
                }
            } catch (Exception ignored) {}
        }
        return 0.5;
    }

    public record RepairInput(String incidentId, String faultType, String rootCause,
                              double diagnosisConfidence, String recommendedFix) {}
}
