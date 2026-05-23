package dev.agentops.orchestrator.controller;

import dev.agentops.common.model.FaultType;
import dev.agentops.orchestrator.evaluation.EvalResult;
import dev.agentops.orchestrator.evaluation.EvalScenario;
import dev.agentops.orchestrator.evaluation.EvaluationFramework;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/eval")
@RequiredArgsConstructor
public class EvalController {

    private final EvaluationFramework evaluationFramework;

    @PostMapping("/run")
    public List<EvalResult> runAllScenarios() {
        return evaluationFramework.runAllScenarios(getBuiltInScenarios());
    }

    @PostMapping("/run/{scenarioName}")
    public EvalResult runScenario(@PathVariable String scenarioName) {
        return getBuiltInScenarios().stream()
                .filter(s -> s.getName().equals(scenarioName))
                .findFirst()
                .map(evaluationFramework::runScenario)
                .orElseThrow(() -> new IllegalArgumentException("Unknown scenario: " + scenarioName));
    }

    @GetMapping("/scenarios")
    public List<EvalScenario> listScenarios() {
        return getBuiltInScenarios();
    }

    private List<EvalScenario> getBuiltInScenarios() {
        var latencyScenario = new EvalScenario();
        latencyScenario.setName("latency-spike-basic");
        latencyScenario.setDescription("Basic latency spike detection — 3s delay on all endpoints");
        latencyScenario.setFaultType(FaultType.LATENCY_SPIKE);
        latencyScenario.setLatencyMs(3000);
        var latencyExpected = new EvalScenario.ExpectedResult();
        latencyExpected.setDetectedType(FaultType.LATENCY_SPIKE);
        latencyExpected.setRootCauseContains("latency");
        latencyExpected.setExpectedRepairType("CLEAR_FAULT");
        latencyExpected.setMinConfidence(0.7);
        latencyScenario.setExpected(latencyExpected);

        var memoryScenario = new EvalScenario();
        memoryScenario.setName("memory-leak-basic");
        memoryScenario.setDescription("Memory leak — growing heap consumption over time");
        memoryScenario.setFaultType(FaultType.MEMORY_LEAK);
        memoryScenario.setMemorySizeKb(1024);
        var memoryExpected = new EvalScenario.ExpectedResult();
        memoryExpected.setDetectedType(FaultType.MEMORY_LEAK);
        memoryExpected.setRootCauseContains("memory");
        memoryExpected.setExpectedRepairType("CLEAR_FAULT");
        memoryExpected.setMinConfidence(0.7);
        memoryScenario.setExpected(memoryExpected);

        return List.of(latencyScenario, memoryScenario);
    }
}
