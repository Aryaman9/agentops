package dev.agentops.orchestrator.tool;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.agentops.orchestrator.agent.PrometheusQueryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@Slf4j
@RequiredArgsConstructor
public class MetricsQueryTool implements AgentTool {

    private final PrometheusQueryService prometheusQueryService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public String name() {
        return "query_metrics";
    }

    @Override
    public String description() {
        return "Query current application metrics from Prometheus. Returns key metrics like latency, error rate, heap usage, and request counts.";
    }

    @Override
    public String parametersJson() {
        return """
                {
                  "type": "object",
                  "properties": {
                    "metric_type": {
                      "type": "string",
                      "enum": ["all", "latency", "memory", "errors", "connections"],
                      "description": "Which category of metrics to query"
                    }
                  },
                  "required": ["metric_type"]
                }
                """;
    }

    @Override
    public ToolResult execute(String argumentsJson) {
        try {
            JsonNode args = objectMapper.readTree(argumentsJson);
            String metricType = args.path("metric_type").asText("all");

            Map<String, Double> metrics = prometheusQueryService.collectMetrics();
            if (metrics.isEmpty()) {
                return ToolResult.error("No metrics available — target app may be down");
            }

            Map<String, Double> filtered = switch (metricType) {
                case "latency" -> filterByPrefix(metrics, "p99", "latency", "request");
                case "memory" -> filterByPrefix(metrics, "heap", "memory", "jvm");
                case "errors" -> filterByPrefix(metrics, "error", "exception", "5xx");
                case "connections" -> filterByPrefix(metrics, "connection", "pool", "db");
                default -> metrics;
            };

            return ToolResult.ok(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(filtered));
        } catch (Exception e) {
            log.error("MetricsQueryTool failed", e);
            return ToolResult.error("Failed to query metrics: " + e.getMessage());
        }
    }

    private Map<String, Double> filterByPrefix(Map<String, Double> metrics, String... keywords) {
        return metrics.entrySet().stream()
                .filter(e -> {
                    String key = e.getKey().toLowerCase();
                    for (String kw : keywords) {
                        if (key.contains(kw)) return true;
                    }
                    return false;
                })
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }
}
