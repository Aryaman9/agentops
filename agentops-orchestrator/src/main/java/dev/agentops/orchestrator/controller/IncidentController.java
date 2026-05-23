package dev.agentops.orchestrator.controller;

import dev.agentops.common.model.Incident;
import dev.agentops.orchestrator.agent.IncidentOrchestrator;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;

@RestController
@RequestMapping("/api/incidents")
@RequiredArgsConstructor
public class IncidentController {

    private final IncidentOrchestrator orchestrator;

    @GetMapping
    public Collection<Incident> getActiveIncidents() {
        return orchestrator.getActiveIncidents().values();
    }
}
