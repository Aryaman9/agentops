package dev.agentops.orchestrator.controller;

import dev.agentops.orchestrator.agent.MonitoringScheduler;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/demo")
@RequiredArgsConstructor
public class DemoController {

    private final MonitoringScheduler monitoringScheduler;

    @PostMapping("/trigger-check")
    public String triggerCheck() {
        monitoringScheduler.pollAndAnalyze();
        return "Check triggered";
    }
}
