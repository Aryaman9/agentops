package dev.agentops.orchestrator.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.agentops.common.model.FaultType;
import dev.agentops.common.model.Incident;
import dev.agentops.common.model.Severity;
import dev.agentops.orchestrator.routing.ModelClient;
import dev.agentops.orchestrator.routing.ModelClient.ChatRequest;
import dev.agentops.orchestrator.routing.ModelRouter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
@Slf4j
@RequiredArgsConstructor
public class MonitorAgent extends AgentLoop<Map<String, Double>, Incident> {

    private final ModelRouter modelRouter;
    private final ObjectMapper objectMapper;

    private static final String SYSTEM_PROMPT = """
            You are an infrastructure monitoring agent. You analyze application metrics and detect anomalies.

            Given a set of metrics from a running application, determine if there is an anomaly.

            Normal operating ranges:
            - p99 latency: < 500ms
            - error rate: < 1%
            - JVM heap usage: < 80%
            - active DB connections: < 80% of pool size

            Respond in JSON format:
            {
              "anomaly": true/false,
              "type": "LATENCY_SPIKE" | "MEMORY_LEAK" | "CONNECTION_POOL_EXHAUST" | "CASCADE_FAILURE" | "CPU_SPIKE" | "INTERMITTENT_NPE" | null,
              "confidence": 0.0-1.0,
              "reasoning": "explanation"
            }
            """;

    @Override
    protected String getAgentName() {
        return "MonitorAgent";
    }

    @Override
    protected Observations sense(AgentContext ctx, Map<String, Double> metrics) {
        Map<String, Object> data = new HashMap<>(metrics);
        log.debug("Sensed metrics: {}", metrics);
        return new Observations(data);
    }

    @Override
    protected Reasoning think(AgentContext ctx, Observations observations) {
        String metricsDescription = formatMetrics(observations);
        ModelClient client = modelRouter.route(ModelRouter.TaskComplexity.TRIAGE);
        String model = modelRouter.modelForComplexity(ModelRouter.TaskComplexity.TRIAGE);

        var response = client.chat(new ChatRequest(SYSTEM_PROMPT, metricsDescription, model));
        ctx.recordCost(response.toCostRecord(ctx.getIncidentId(), getAgentName()));

        try {
            String content = response.content();
            String jsonStr = extractJson(content);
            JsonNode json = objectMapper.readTree(jsonStr);
            boolean anomaly = json.path("anomaly").asBoolean(false);
            double confidence = json.path("confidence").asDouble(0.0);
            String reasoning = json.path("reasoning").asText("No reasoning provided");
            String type = json.path("type").asText(null);

            if (anomaly) {
                return new Reasoning(
                        "ANOMALY_DETECTED:" + type,
                        confidence,
                        List.of(reasoning, "Model: " + response.model(), "Metrics: " + metricsDescription)
                );
            }
            return new Reasoning("NORMAL", confidence, List.of(reasoning));
        } catch (Exception e) {
            log.error("Failed to parse LLM response: {}", response.content(), e);
            return new Reasoning("PARSE_ERROR", 0.0, List.of("Failed to parse: " + e.getMessage()));
        }
    }

    @Override
    protected AgentResult<Incident> act(AgentContext ctx, Reasoning reasoning) {
        if (!reasoning.conclusion().startsWith("ANOMALY_DETECTED")) {
            return AgentResult.<Incident>builder()
                    .output(null)
                    .confidence(reasoning.confidence())
                    .reasoning("No anomaly detected — system healthy")
                    .evidence(reasoning.steps())
                    .totalTokensUsed(ctx.getTotalTokens())
                    .totalCostUsd(ctx.getTotalCost())
                    .build();
        }

        String faultTypeStr = reasoning.conclusion().replace("ANOMALY_DETECTED:", "");
        FaultType faultType;
        try {
            faultType = FaultType.valueOf(faultTypeStr);
        } catch (IllegalArgumentException e) {
            faultType = FaultType.LATENCY_SPIKE;
        }

        Severity severity = reasoning.confidence() > 0.9 ? Severity.HIGH :
                reasoning.confidence() > 0.7 ? Severity.MEDIUM : Severity.LOW;

        Incident incident = Incident.builder()
                .detectedFaultType(faultType)
                .severity(severity)
                .description(reasoning.steps().getFirst())
                .confidence(reasoning.confidence())
                .build();

        return AgentResult.<Incident>builder()
                .output(incident)
                .confidence(reasoning.confidence())
                .reasoning("Anomaly detected: " + faultType)
                .evidence(reasoning.steps())
                .totalTokensUsed(ctx.getTotalTokens())
                .totalCostUsd(ctx.getTotalCost())
                .build();
    }

    private String formatMetrics(Observations observations) {
        StringBuilder sb = new StringBuilder("Current application metrics:\n");
        for (var entry : observations.data().entrySet()) {
            sb.append("- ").append(entry.getKey()).append(": ").append(entry.getValue()).append("\n");
        }
        sb.append("\nRespond ONLY with the JSON object, no additional text.");
        return sb.toString();
    }

    private String extractJson(String text) {
        int start = text.indexOf('{');
        if (start < 0) return text;
        int depth = 0;
        for (int i = start; i < text.length(); i++) {
            if (text.charAt(i) == '{') depth++;
            else if (text.charAt(i) == '}') {
                depth--;
                if (depth == 0) return text.substring(start, i + 1);
            }
        }
        return text.substring(start);
    }
}
