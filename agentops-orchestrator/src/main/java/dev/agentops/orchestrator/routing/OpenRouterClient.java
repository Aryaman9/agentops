package dev.agentops.orchestrator.routing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.agentops.common.model.CostRecord;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

@Component
@Slf4j
public class OpenRouterClient implements ModelClient {

    private static final String OPENROUTER_URL = "https://openrouter.ai/api/v1/chat/completions";

    @Value("${agentops.openrouter.api-key:#{null}}")
    private String apiKey;

    @Value("${agentops.openrouter.default-model:anthropic/claude-haiku-4-5-20251001}")
    private String defaultModel;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private final ObjectMapper objectMapper = new ObjectMapper();
    private boolean enabled;

    @PostConstruct
    void init() {
        enabled = apiKey != null && !apiKey.isBlank();
        if (enabled) {
            log.info("OpenRouter client initialized with default model={}", defaultModel);
        } else {
            log.warn("No OpenRouter API key — running in mock mode");
        }
    }

    @Override
    public ChatResponse chat(ChatRequest request) {
        if (!enabled) {
            return mockResponse(request);
        }

        String model = request.model() != null ? request.model() : defaultModel;

        try {
            String body = buildRequestBody(request.systemPrompt(), request.userMessage(), model);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(OPENROUTER_URL))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("HTTP-Referer", "https://agentops.dev")
                    .header("X-Title", "AgentOps")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .timeout(Duration.ofSeconds(60))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                log.error("OpenRouter error {}: {}", response.statusCode(), response.body());
                return mockResponse(request);
            }

            return parseResponse(response.body(), model);
        } catch (Exception e) {
            log.error("OpenRouter request failed: {}", e.getMessage(), e);
            return mockResponse(request);
        }
    }

    @Override
    public String getModelName() {
        return defaultModel;
    }

    public ChatResponse chatWithTools(ChatRequest request, List<ToolDefinition> tools) {
        if (!enabled) {
            return mockResponse(request);
        }

        String model = request.model() != null ? request.model() : defaultModel;

        try {
            String body = buildRequestBodyWithTools(request.systemPrompt(), request.userMessage(), model, tools);

            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(OPENROUTER_URL))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("HTTP-Referer", "https://agentops.dev")
                    .header("X-Title", "AgentOps")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .timeout(Duration.ofSeconds(60))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                log.error("OpenRouter error {}: {}", response.statusCode(), response.body());
                return mockResponse(request);
            }

            return parseResponse(response.body(), model);
        } catch (Exception e) {
            log.error("OpenRouter request with tools failed: {}", e.getMessage(), e);
            return mockResponse(request);
        }
    }

    private String buildRequestBody(String systemPrompt, String userMessage, String model) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", model);
        root.put("max_tokens", 1024);

        ArrayNode messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt);
        messages.addObject().put("role", "user").put("content", userMessage);

        return objectMapper.writeValueAsString(root);
    }

    private String buildRequestBodyWithTools(String systemPrompt, String userMessage, String model, List<ToolDefinition> tools) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("model", model);
        root.put("max_tokens", 2048);

        ArrayNode messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt);
        messages.addObject().put("role", "user").put("content", userMessage);

        ArrayNode toolsArray = root.putArray("tools");
        for (ToolDefinition tool : tools) {
            ObjectNode toolNode = toolsArray.addObject();
            toolNode.put("type", "function");
            ObjectNode fn = toolNode.putObject("function");
            fn.put("name", tool.name());
            fn.put("description", tool.description());
            fn.set("parameters", objectMapper.readTree(tool.parametersJson()));
        }

        return objectMapper.writeValueAsString(root);
    }

    private ChatResponse parseResponse(String responseBody, String model) throws Exception {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode choices = root.path("choices");

        if (!choices.isArray() || choices.isEmpty()) {
            return new ChatResponse("", 0, 0, model);
        }

        JsonNode message = choices.get(0).path("message");
        String content = message.path("content").asText("");

        JsonNode usage = root.path("usage");
        int inputTokens = usage.path("prompt_tokens").asInt(0);
        int outputTokens = usage.path("completion_tokens").asInt(0);

        String actualModel = root.path("model").asText(model);

        log.debug("OpenRouter response: model={}, inputTokens={}, outputTokens={}", actualModel, inputTokens, outputTokens);
        return new ChatResponse(content, inputTokens, outputTokens, actualModel);
    }

    private ChatResponse mockResponse(ChatRequest request) {
        log.debug("Mock mode — returning synthetic response");
        String userMsg = request.userMessage().toLowerCase();
        String sysMsg = request.systemPrompt() != null ? request.systemPrompt().toLowerCase() : "";

        // --- Repair agent mock ---
        if (sysMsg.contains("repair agent") || sysMsg.contains("propose a repair") || sysMsg.contains("repair actions")) {
            String repairType = "CLEAR_FAULT";
            String desc = "Clear injected fault via API";
            String risk = "LOW";

            if (userMsg.contains("memory_leak") || userMsg.contains("memory leak")) {
                repairType = "CLEAR_FAULT";
                desc = "Clear injected memory leak fault";
            } else if (userMsg.contains("latency_spike") || userMsg.contains("latency spike")) {
                repairType = "CLEAR_FAULT";
                desc = "Clear injected latency fault";
            }

            return new ChatResponse(
                    String.format("{\"repair_type\": \"%s\", \"description\": \"%s\", \"command\": \"DELETE /faults/clear\", " +
                            "\"confidence\": 0.92, \"risk\": \"%s\", \"steps\": [\"Call DELETE /faults/clear\", \"Verify metrics return to normal\"], " +
                            "\"reasoning\": \"Fault was injected for testing, clearing via API is the correct remediation\"}", repairType, desc, risk),
                    200, 80, "mock-sonnet"
            );
        }

        // --- Diagnosis agent mock ---
        if (sysMsg.contains("diagnosis agent") || sysMsg.contains("investigate the root cause")) {
            if (userMsg.contains("latency_spike") || userMsg.contains("latency spike") || userMsg.contains("p99")) {
                return new ChatResponse(
                        "{\"root_cause\": \"Injected latency fault causing p99 > 2000ms on all endpoints\", " +
                        "\"fault_type\": \"LATENCY_SPIKE\", \"confidence\": 0.92, " +
                        "\"evidence\": [\"p99 latency exceeds 2000ms threshold\", \"Fault injection API active\"], " +
                        "\"recommended_fix\": \"Clear the injected latency fault via DELETE /faults/clear\"}",
                        300, 120, "mock-sonnet"
                );
            } else if (userMsg.contains("memory_leak") || userMsg.contains("memory leak") || userMsg.contains("heap")) {
                return new ChatResponse(
                        "{\"root_cause\": \"Injected memory leak causing growing heap consumption\", " +
                        "\"fault_type\": \"MEMORY_LEAK\", \"confidence\": 0.88, " +
                        "\"evidence\": [\"JVM heap usage growing without GC recovery\", \"Fault injection API active\"], " +
                        "\"recommended_fix\": \"Clear the injected memory leak fault via DELETE /faults/clear\"}",
                        300, 120, "mock-sonnet"
                );
            }
        }

        // --- Monitor agent mock ---
        // Extract latency value specifically (not any random large number)
        boolean highLatency = false;
        java.util.regex.Matcher latM = java.util.regex.Pattern.compile("(?:p99_latency_ms|api_response_time_ms)[:\\s]+(\\d+\\.?\\d*)").matcher(userMsg);
        while (latM.find()) {
            try {
                if (Double.parseDouble(latM.group(1)) > 500) { highLatency = true; break; }
            } catch (NumberFormatException ignored) {}
        }
        if (highLatency) {
            return new ChatResponse(
                    "{\"anomaly\": true, \"type\": \"LATENCY_SPIKE\", \"confidence\": 0.92, \"reasoning\": \"p99 latency exceeds 2000ms threshold\"}",
                    150, 60, "mock-haiku"
            );
        }

        // Check for memory leak indicators — heap usage or growing memory
        if (userMsg.contains("heap") || userMsg.contains("jvm_memory") || userMsg.contains("jvm_heap")) {
            boolean highHeap = userMsg.contains("growing") || userMsg.contains("80%") || userMsg.contains("90%");
            if (!highHeap) {
                java.util.regex.Matcher hm = java.util.regex.Pattern.compile("heap_usage_percent[:\\s]+(\\d+\\.?\\d*)").matcher(userMsg);
                if (hm.find()) {
                    try { if (Double.parseDouble(hm.group(1)) > 70) highHeap = true; } catch (NumberFormatException ignored) {}
                }
            }
            if (!highHeap && userMsg.contains("jvm_heap_used_bytes")) {
                highHeap = true; // Heap metrics present — analyze for anomaly
            }
            if (highHeap) {
                return new ChatResponse(
                        "{\"anomaly\": true, \"type\": \"MEMORY_LEAK\", \"confidence\": 0.88, \"reasoning\": \"JVM heap usage growing without GC recovery\"}",
                        150, 60, "mock-haiku"
                );
            }
        }

        return new ChatResponse(
                "{\"anomaly\": false, \"type\": null, \"confidence\": 0.95, \"reasoning\": \"All metrics within normal range\"}",
                100, 40, "mock-haiku"
        );
    }

    public record ToolDefinition(String name, String description, String parametersJson) {}
}
