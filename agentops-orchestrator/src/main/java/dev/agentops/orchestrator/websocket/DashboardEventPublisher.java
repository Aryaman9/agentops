package dev.agentops.orchestrator.websocket;

import dev.agentops.common.model.Incident;
import dev.agentops.orchestrator.agent.AgentContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;

@Component
@Slf4j
@RequiredArgsConstructor
public class DashboardEventPublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public void publishIncident(Incident incident, AgentContext ctx) {
        var payload = Map.of(
                "type", "INCIDENT",
                "incident", incident,
                "decisions", ctx.getDecisions(),
                "costs", ctx.getCosts(),
                "totalCost", ctx.getTotalCost(),
                "timestamp", Instant.now().toString()
        );
        messagingTemplate.convertAndSend("/topic/events", payload);
        log.debug("Published incident to dashboard: {}", incident.getId());
    }

    public void publishHeartbeat(Map<String, Double> metrics) {
        var payload = Map.of(
                "type", "HEARTBEAT",
                "metrics", metrics,
                "timestamp", Instant.now().toString()
        );
        messagingTemplate.convertAndSend("/topic/heartbeat", payload);
    }

    public void publishAgentTrace(String agentName, String action, String detail) {
        var payload = Map.of(
                "type", "AGENT_TRACE",
                "agent", agentName,
                "action", action,
                "detail", detail,
                "timestamp", Instant.now().toString()
        );
        messagingTemplate.convertAndSend("/topic/traces", payload);
    }
}
