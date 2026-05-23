package dev.agentops.orchestrator.agent;

import dev.agentops.common.event.AnomalyDetectedEvent;
import dev.agentops.common.model.Incident;
import dev.agentops.orchestrator.websocket.DashboardEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class MonitoringScheduler {

    private final MonitorAgent monitorAgent;
    private final PrometheusQueryService prometheusQueryService;
    private final ApplicationEventPublisher eventPublisher;
    private final DashboardEventPublisher dashboardPublisher;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${agentops.target-app.base-url:http://localhost:8081}")
    private String targetAppBaseUrl;

    @Scheduled(fixedDelayString = "${agentops.monitor.interval-ms:10000}")
    public void pollAndAnalyze() {
        Map<String, Double> metrics = new HashMap<>(prometheusQueryService.collectMetrics());
        if (metrics.isEmpty()) {
            log.debug("No metrics collected — target app may be down");
            return;
        }

        // Probe the API directly to measure actual latency
        try {
            long start = System.currentTimeMillis();
            restTemplate.getForObject(targetAppBaseUrl + "/api/orders", String.class);
            long latencyMs = System.currentTimeMillis() - start;
            metrics.put("p99_latency_ms", (double) latencyMs);
            metrics.put("api_response_time_ms", (double) latencyMs);
        } catch (Exception e) {
            metrics.put("api_error", 1.0);
            metrics.put("api_error_message_present", 1.0);
        }

        AgentContext ctx = new AgentContext(UUID.randomUUID().toString());
        AgentResult<Incident> result = monitorAgent.execute(ctx, metrics);

        if (result.getOutput() != null) {
            Incident incident = result.getOutput();
            log.warn("ANOMALY DETECTED: type={}, confidence={}, reasoning={}",
                    incident.getDetectedFaultType(), incident.getConfidence(), result.getReasoning());

            eventPublisher.publishEvent(new AnomalyDetectedEvent(this, incident));
            dashboardPublisher.publishIncident(incident, ctx);
        } else {
            log.debug("System healthy — confidence={}", result.getConfidence());
            dashboardPublisher.publishHeartbeat(metrics);
        }
    }
}
