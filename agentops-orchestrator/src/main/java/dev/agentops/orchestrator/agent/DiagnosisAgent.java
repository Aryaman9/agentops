package dev.agentops.orchestrator.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.agentops.common.model.Incident;
import dev.agentops.orchestrator.routing.ModelClient.ChatRequest;
import dev.agentops.orchestrator.routing.ModelRouter;
import dev.agentops.orchestrator.routing.OpenRouterClient;
import dev.agentops.orchestrator.tool.AgentTool;
import dev.agentops.orchestrator.tool.ToolRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
@Slf4j
@RequiredArgsConstructor
public class DiagnosisAgent extends AgentLoop<Incident, DiagnosisAgent.DiagnosisResult> {

    private final ModelRouter modelRouter;
    private final ToolRegistry toolRegistry;
    private final ObjectMapper objectMapper;

    private static final int MAX_ITERATIONS = 5;

    private static final String SYSTEM_PROMPT = """
            You are an expert infrastructure diagnosis agent. An anomaly has been detected in a running application.
            Your job is to investigate the root cause using the tools available to you.

            APPROACH:
            1. First, check the application health status
            2. Query relevant metrics to understand the current state
            3. Search logs for errors or warnings
            4. Correlate findings to identify the root cause
            5. Provide a clear diagnosis with confidence level

            When you have enough information, respond with your final diagnosis in this JSON format:
            ```json
            {
              "root_cause": "Clear description of the root cause",
              "fault_type": "LATENCY_SPIKE | MEMORY_LEAK | CONNECTION_POOL_EXHAUST | CASCADE_FAILURE | CPU_SPIKE | INTERMITTENT_NPE",
              "confidence": 0.0-1.0,
              "evidence": ["evidence point 1", "evidence point 2"],
              "recommended_fix": "What should be done to resolve this"
            }
            ```

            If you need more information, call a tool. If you have enough evidence, provide your final diagnosis.
            Always explain your reasoning step by step.

            IMPORTANT: Your final response MUST contain the JSON diagnosis object with "root_cause" and "fault_type" fields.
            Do NOT include TOOL_CALL in your final response.
            """;

    @Override
    protected String getAgentName() {
        return "DiagnosisAgent";
    }

    @Override
    protected Observations sense(AgentContext ctx, Incident input) {
        Map<String, Object> data = new HashMap<>();
        data.put("incident_id", input.getId());
        data.put("detected_fault_type", input.getDetectedFaultType().name());
        data.put("severity", input.getSeverity().name());
        data.put("confidence", input.getConfidence());
        data.put("description", input.getDescription());
        data.put("detected_at", input.getDetectedAt().toString());
        return new Observations(data);
    }

    @Override
    protected Reasoning think(AgentContext ctx, Observations observations) {
        String model = modelRouter.modelForComplexity(ModelRouter.TaskComplexity.ANALYSIS);
        OpenRouterClient client = modelRouter.getOpenRouterClient();

        String initialContext = buildInitialContext(observations);
        List<Map<String, String>> conversationHistory = new ArrayList<>();
        conversationHistory.add(Map.of("role", "user", "content", initialContext));

        List<String> steps = new ArrayList<>();
        String finalDiagnosis = null;

        for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
            log.info("[DiagnosisAgent] Iteration {}/{}", iteration + 1, MAX_ITERATIONS);

            String conversationText = formatConversation(conversationHistory);
            var response = client.chat(new ChatRequest(SYSTEM_PROMPT, conversationText, model));
            ctx.recordCost(response.toCostRecord(ctx.getIncidentId(), getAgentName()));

            String content = response.content();
            steps.add("LLM response (iter " + (iteration + 1) + "): " + truncate(content, 200));

            // Check if response contains a tool call request
            Optional<ToolCall> toolCall = extractToolCall(content);
            if (toolCall.isPresent()) {
                ToolCall call = toolCall.get();
                log.info("[DiagnosisAgent] Calling tool: {} with args: {}", call.name, truncate(call.arguments, 100));

                Optional<AgentTool> tool = toolRegistry.resolve(call.name);
                if (tool.isPresent()) {
                    var result = tool.get().execute(call.arguments);
                    steps.add("Tool " + call.name + ": " + truncate(result.output(), 200));

                    conversationHistory.add(Map.of("role", "assistant", "content", content));
                    conversationHistory.add(Map.of("role", "user", "content",
                            "Tool result from " + call.name + ":\n" + result.output()));
                } else {
                    conversationHistory.add(Map.of("role", "assistant", "content", content));
                    conversationHistory.add(Map.of("role", "user", "content",
                            "Error: tool '" + call.name + "' not found. Available tools: " + toolRegistry.getToolNames()));
                }
            } else {
                // No tool call — this is the final answer
                finalDiagnosis = content;
                break;
            }
        }

        if (finalDiagnosis == null) {
            finalDiagnosis = conversationHistory.getLast().get("content");
        }

        double confidence = extractConfidence(finalDiagnosis);
        return new Reasoning(finalDiagnosis, confidence, steps);
    }

    @Override
    protected AgentResult<DiagnosisResult> act(AgentContext ctx, Reasoning reasoning) {
        DiagnosisResult result = parseDiagnosis(reasoning.conclusion());

        return AgentResult.<DiagnosisResult>builder()
                .output(result)
                .confidence(reasoning.confidence())
                .reasoning(result.rootCause())
                .evidence(reasoning.steps())
                .totalTokensUsed(ctx.getTotalTokens())
                .totalCostUsd(ctx.getTotalCost())
                .build();
    }

    private String buildInitialContext(Observations observations) {
        StringBuilder sb = new StringBuilder();
        sb.append("An anomaly has been detected in the target application:\n\n");
        for (var entry : observations.data().entrySet()) {
            sb.append("- ").append(entry.getKey()).append(": ").append(entry.getValue()).append("\n");
        }
        sb.append("\nAvailable tools: ").append(toolRegistry.getToolNames()).append("\n");
        sb.append("\nPlease investigate the root cause. Start by checking health and querying metrics.");
        sb.append("\n\nTo call a tool, respond with:\n");
        sb.append("TOOL_CALL: {\"name\": \"tool_name\", \"arguments\": {\"param\": \"value\"}}\n");
        sb.append("\nWhen ready with your diagnosis, respond with the JSON format specified in your instructions.");
        return sb.toString();
    }

    private String formatConversation(List<Map<String, String>> history) {
        StringBuilder sb = new StringBuilder();
        for (var msg : history) {
            sb.append("[").append(msg.get("role").toUpperCase()).append("]: ").append(msg.get("content")).append("\n\n");
        }
        return sb.toString();
    }

    private Optional<ToolCall> extractToolCall(String content) {
        if (content.contains("TOOL_CALL:")) {
            try {
                int start = content.indexOf("TOOL_CALL:") + "TOOL_CALL:".length();
                String json = content.substring(start).trim();
                // Find the JSON object
                int braceStart = json.indexOf('{');
                int braceEnd = findMatchingBrace(json, braceStart);
                if (braceStart >= 0 && braceEnd > braceStart) {
                    json = json.substring(braceStart, braceEnd + 1);
                    JsonNode node = objectMapper.readTree(json);
                    String name = node.path("name").asText();
                    String args = node.has("arguments") ? node.path("arguments").toString() : "{}";
                    return Optional.of(new ToolCall(name, args));
                }
            } catch (Exception e) {
                log.debug("Failed to parse tool call from content", e);
            }
        }
        return Optional.empty();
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

    private double extractConfidence(String text) {
        try {
            if (text.contains("\"confidence\"")) {
                int idx = text.indexOf("\"confidence\"");
                String sub = text.substring(idx);
                int colonIdx = sub.indexOf(':');
                String numStr = sub.substring(colonIdx + 1).trim();
                StringBuilder num = new StringBuilder();
                for (char c : numStr.toCharArray()) {
                    if (Character.isDigit(c) || c == '.') num.append(c);
                    else if (!num.isEmpty()) break;
                }
                return Double.parseDouble(num.toString());
            }
        } catch (Exception e) {
            log.debug("Could not extract confidence from diagnosis");
        }
        return 0.5;
    }

    private DiagnosisResult parseDiagnosis(String text) {
        for (String candidate : findAllJsonObjects(text)) {
            try {
                JsonNode node = objectMapper.readTree(candidate);
                if (node.has("root_cause") || node.has("fault_type")) {
                    return new DiagnosisResult(
                            node.path("root_cause").asText("Unknown"),
                            node.path("fault_type").asText("UNKNOWN"),
                            node.path("confidence").asDouble(0.5),
                            node.path("recommended_fix").asText("Manual investigation required"),
                            extractEvidence(node)
                    );
                }
                // Fallback: LLM used alternative field names (e.g. "type" instead of "fault_type")
                if (node.has("type") && node.has("confidence") && node.has("reasoning")) {
                    String rootCause = node.path("reasoning").asText("Unknown");
                    String faultType = node.path("type").asText("UNKNOWN");
                    return new DiagnosisResult(
                            rootCause, faultType,
                            node.path("confidence").asDouble(0.5),
                            "Manual investigation required",
                            List.of()
                    );
                }
            } catch (Exception ignored) {}
        }
        log.debug("Could not parse structured diagnosis, using raw text");
        return new DiagnosisResult(text, "UNKNOWN", 0.5, "Manual investigation required", List.of());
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

    private List<String> extractEvidence(JsonNode node) {
        List<String> evidence = new ArrayList<>();
        JsonNode evidenceNode = node.path("evidence");
        if (evidenceNode.isArray()) {
            for (JsonNode e : evidenceNode) {
                evidence.add(e.asText());
            }
        }
        return evidence;
    }

    private String truncate(String s, int maxLen) {
        return s.length() > maxLen ? s.substring(0, maxLen) + "..." : s;
    }

    private record ToolCall(String name, String arguments) {}

    public record DiagnosisResult(String rootCause, String faultType, double confidence,
                                   String recommendedFix, List<String> evidence) {}
}
