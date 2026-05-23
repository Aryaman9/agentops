package dev.agentops.orchestrator.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
@Slf4j
public class LogSearchTool implements AgentTool {

    @Value("${agentops.target-app.base-url:http://localhost:8081}")
    private String targetAppBaseUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String name() {
        return "search_logs";
    }

    @Override
    public String description() {
        return "Search application logs for errors, warnings, or patterns. Returns recent log entries matching the query.";
    }

    @Override
    public String parametersJson() {
        return """
                {
                  "type": "object",
                  "properties": {
                    "level": {
                      "type": "string",
                      "enum": ["ERROR", "WARN", "INFO", "ALL"],
                      "description": "Log level filter"
                    },
                    "pattern": {
                      "type": "string",
                      "description": "Text pattern to search for in logs"
                    },
                    "limit": {
                      "type": "integer",
                      "description": "Maximum number of log entries to return",
                      "default": 20
                    }
                  },
                  "required": ["level"]
                }
                """;
    }

    @Override
    public ToolResult execute(String argumentsJson) {
        try {
            JsonNode args = objectMapper.readTree(argumentsJson);
            String level = args.path("level").asText("ALL");
            String pattern = args.path("pattern").asText("");
            int limit = args.path("limit").asInt(20);

            // Query the target app's health and active faults for diagnosis context
            StringBuilder result = new StringBuilder();
            result.append("=== Application Status ===\n");

            try {
                String health = restTemplate.getForObject(targetAppBaseUrl + "/actuator/health", String.class);
                result.append("Health: ").append(health).append("\n");
            } catch (Exception e) {
                result.append("Health: UNREACHABLE (").append(e.getMessage()).append(")\n");
            }

            try {
                String faults = restTemplate.getForObject(targetAppBaseUrl + "/faults/active", String.class);
                result.append("Active Faults: ").append(faults).append("\n");
            } catch (Exception e) {
                result.append("Active Faults: unable to query\n");
            }

            result.append("\n=== Simulated Log Entries (level=").append(level).append(") ===\n");
            result.append("Note: In production, this would query a log aggregator (ELK/Loki).\n");
            result.append("Current active fault information is available above.\n");

            if (!pattern.isEmpty()) {
                result.append("Search pattern: ").append(pattern).append("\n");
            }

            return ToolResult.ok(result.toString());
        } catch (Exception e) {
            log.error("LogSearchTool failed", e);
            return ToolResult.error("Failed to search logs: " + e.getMessage());
        }
    }
}
