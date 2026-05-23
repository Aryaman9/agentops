package dev.agentops.orchestrator.tool;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
@Slf4j
public class HealthCheckTool implements AgentTool {

    @Value("${agentops.target-app.base-url:http://localhost:8081}")
    private String targetAppBaseUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String name() {
        return "health_check";
    }

    @Override
    public String description() {
        return "Check the health status of the target application and its dependencies (database, connections, etc).";
    }

    @Override
    public String parametersJson() {
        return """
                {
                  "type": "object",
                  "properties": {},
                  "required": []
                }
                """;
    }

    @Override
    public ToolResult execute(String argumentsJson) {
        Map<String, Object> report = new LinkedHashMap<>();

        try {
            String health = restTemplate.getForObject(targetAppBaseUrl + "/actuator/health", String.class);
            report.put("status", "UP");
            report.put("health_response", objectMapper.readTree(health));
        } catch (Exception e) {
            report.put("status", "DOWN");
            report.put("error", e.getMessage());
        }

        try {
            long start = System.currentTimeMillis();
            restTemplate.getForObject(targetAppBaseUrl + "/api/orders", String.class);
            long latency = System.currentTimeMillis() - start;
            report.put("api_latency_ms", latency);
            report.put("api_responsive", latency < 1000);
        } catch (Exception e) {
            report.put("api_responsive", false);
            report.put("api_error", e.getMessage());
        }

        try {
            String faults = restTemplate.getForObject(targetAppBaseUrl + "/faults/active", String.class);
            report.put("active_faults", faults);
        } catch (Exception e) {
            report.put("active_faults", "unknown");
        }

        try {
            return ToolResult.ok(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(report));
        } catch (Exception e) {
            return ToolResult.error("Failed to serialize health report");
        }
    }
}
