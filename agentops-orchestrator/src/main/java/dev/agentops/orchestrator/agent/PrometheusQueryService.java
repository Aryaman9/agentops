package dev.agentops.orchestrator.agent;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
public class PrometheusQueryService {

    @Value("${agentops.target-app.metrics-url:http://localhost:8081/actuator/prometheus}")
    private String metricsUrl;

    @Value("${agentops.prometheus.url:http://localhost:9090}")
    private String prometheusUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public Map<String, Double> collectMetrics() {
        Map<String, Double> metrics = new HashMap<>();
        try {
            String raw = restTemplate.getForObject(metricsUrl, String.class);
            if (raw != null) {
                metrics.putAll(parsePrometheusText(raw));
            }
        } catch (Exception e) {
            log.warn("Failed to collect metrics from {}: {}", metricsUrl, e.getMessage());
        }
        return metrics;
    }

    public Double queryPrometheus(String promql) {
        try {
            String url = prometheusUrl + "/api/v1/query?query=" + promql;
            String response = restTemplate.getForObject(url, String.class);
            JsonNode root = objectMapper.readTree(response);
            JsonNode result = root.path("data").path("result");
            if (result.isArray() && !result.isEmpty()) {
                return result.get(0).path("value").get(1).asDouble();
            }
        } catch (Exception e) {
            log.debug("Prometheus query failed for '{}': {}", promql, e.getMessage());
        }
        return null;
    }

    private Map<String, Double> parsePrometheusText(String text) {
        Map<String, Double> metrics = new HashMap<>();
        for (String line : text.split("\n")) {
            if (line.startsWith("#") || line.isBlank()) continue;
            try {
                if (line.contains("http_server_requests_seconds") && line.contains("quantile=\"0.99\"")) {
                    double value = extractValue(line);
                    metrics.put("p99_latency_ms", value * 1000);
                } else if (line.contains("jvm_memory_used_bytes") && line.contains("area=\"heap\"")) {
                    metrics.put("jvm_heap_used_bytes", extractValue(line));
                } else if (line.contains("jvm_memory_max_bytes") && line.contains("area=\"heap\"")) {
                    metrics.put("jvm_heap_max_bytes", extractValue(line));
                } else if (line.startsWith("http_server_requests_seconds_count")) {
                    metrics.merge("total_requests", extractValue(line), Double::sum);
                }
            } catch (Exception e) {
                // skip unparseable lines
            }
        }

        Double heapUsed = metrics.get("jvm_heap_used_bytes");
        Double heapMax = metrics.get("jvm_heap_max_bytes");
        if (heapUsed != null && heapMax != null && heapMax > 0) {
            metrics.put("heap_usage_percent", (heapUsed / heapMax) * 100);
        }

        return metrics;
    }

    private double extractValue(String line) {
        String[] parts = line.split("\\s+");
        return Double.parseDouble(parts[parts.length - 1]);
    }
}
