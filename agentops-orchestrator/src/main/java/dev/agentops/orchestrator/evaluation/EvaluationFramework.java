package dev.agentops.orchestrator.evaluation;

import dev.agentops.common.model.Incident;
import dev.agentops.common.model.RepairProposal;
import dev.agentops.orchestrator.agent.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
@Slf4j
@RequiredArgsConstructor
public class EvaluationFramework {

    private final MonitorAgent monitorAgent;
    private final DiagnosisAgent diagnosisAgent;
    private final RepairAgent repairAgent;

    @Value("${agentops.target-app.base-url:http://localhost:8081}")
    private String targetAppBaseUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    public List<EvalResult> runAllScenarios(List<EvalScenario> scenarios) {
        List<EvalResult> results = new ArrayList<>();
        for (EvalScenario scenario : scenarios) {
            log.info("=== Running eval scenario: {} ===", scenario.getName());
            try {
                EvalResult result = runScenario(scenario);
                results.add(result);
                log.info("Scenario '{}': score={}, detection={}, diagnosis={}, repair={}",
                        scenario.getName(), result.getOverallScore(),
                        result.isDetectionCorrect(), result.isDiagnosisCorrect(), result.isRepairCorrect());
            } catch (Exception e) {
                log.error("Scenario '{}' failed: {}", scenario.getName(), e.getMessage(), e);
                results.add(EvalResult.builder()
                        .scenarioName(scenario.getName())
                        .overallScore(0.0)
                        .notes(List.of("Exception: " + e.getMessage()))
                        .build());
            }
        }
        return results;
    }

    public EvalResult runScenario(EvalScenario scenario) {
        long startTime = System.currentTimeMillis();
        List<String> notes = new ArrayList<>();
        double totalCost = 0.0;
        int totalTokens = 0;

        // Step 1: Inject fault
        injectFault(scenario);
        sleep(2000);

        // Step 2: Run monitor agent
        Map<String, Double> metrics = collectMetricsWithLatencyProbe();
        AgentContext monitorCtx = new AgentContext(UUID.randomUUID().toString());
        AgentResult<Incident> monitorResult = monitorAgent.execute(monitorCtx, metrics);
        totalCost += monitorCtx.getTotalCost();
        totalTokens += monitorCtx.getTotalTokens();

        boolean detectionCorrect = false;
        double detectionConfidence = 0.0;

        if (monitorResult.getOutput() != null) {
            Incident incident = monitorResult.getOutput();
            detectionCorrect = incident.getDetectedFaultType() == scenario.getExpected().getDetectedType();
            detectionConfidence = incident.getConfidence();
            notes.add("Detected: " + incident.getDetectedFaultType() + " (expected: " + scenario.getExpected().getDetectedType() + ")");
        } else {
            notes.add("No anomaly detected (expected: " + scenario.getExpected().getDetectedType() + ")");
        }

        // Step 3: Run diagnosis agent
        boolean diagnosisCorrect = false;
        double diagnosisConfidence = 0.0;
        String actualDiagnosis = "N/A";
        String recommendedFix = "";

        if (monitorResult.getOutput() != null) {
            AgentContext diagCtx = new AgentContext(monitorResult.getOutput().getId());
            AgentResult<DiagnosisAgent.DiagnosisResult> diagResult = diagnosisAgent.execute(diagCtx, monitorResult.getOutput());
            totalCost += diagCtx.getTotalCost();
            totalTokens += diagCtx.getTotalTokens();

            if (diagResult.getOutput() != null) {
                var diag = diagResult.getOutput();
                actualDiagnosis = diag.rootCause();
                diagnosisConfidence = diag.confidence();
                recommendedFix = diag.recommendedFix();

                String expectedKeyword = scenario.getExpected().getRootCauseContains();
                if (expectedKeyword != null && !expectedKeyword.isBlank()) {
                    diagnosisCorrect = actualDiagnosis.toLowerCase().contains(expectedKeyword.toLowerCase());
                }
                notes.add("Diagnosis: " + truncate(actualDiagnosis, 100));
            }
        }

        // Step 4: Run repair agent
        boolean repairCorrect = false;
        String actualRepairType = "N/A";

        if (monitorResult.getOutput() != null) {
            var repairInput = new RepairAgent.RepairInput(
                    monitorResult.getOutput().getId(),
                    scenario.getFaultType().name(),
                    actualDiagnosis,
                    diagnosisConfidence,
                    recommendedFix
            );
            AgentContext repairCtx = new AgentContext(monitorResult.getOutput().getId());
            AgentResult<RepairProposal> repairResult = repairAgent.execute(repairCtx, repairInput);
            totalCost += repairCtx.getTotalCost();
            totalTokens += repairCtx.getTotalTokens();

            if (repairResult.getOutput() != null) {
                actualRepairType = repairResult.getOutput().getRepairType();
                String expectedRepair = scenario.getExpected().getExpectedRepairType();
                repairCorrect = expectedRepair != null && expectedRepair.equalsIgnoreCase(actualRepairType);
                notes.add("Repair: " + actualRepairType + " (expected: " + expectedRepair + ")");
            }
        }

        // Step 5: Clear fault
        clearFaults();

        long durationMs = System.currentTimeMillis() - startTime;
        double score = EvalResult.computeScore(detectionCorrect, diagnosisCorrect, repairCorrect);

        return EvalResult.builder()
                .scenarioName(scenario.getName())
                .detectionCorrect(detectionCorrect)
                .diagnosisCorrect(diagnosisCorrect)
                .repairCorrect(repairCorrect)
                .overallScore(score)
                .detectionConfidence(detectionConfidence)
                .diagnosisConfidence(diagnosisConfidence)
                .totalCostUsd(totalCost)
                .totalTokens(totalTokens)
                .durationMs(durationMs)
                .actualDiagnosis(actualDiagnosis)
                .actualRepairType(actualRepairType)
                .notes(notes)
                .build();
    }

    private void injectFault(EvalScenario scenario) {
        String url = String.format("%s/faults/inject?type=%s&latencyMs=%d&memorySizeKb=%d&durationSeconds=%d",
                targetAppBaseUrl, scenario.getFaultType(),
                scenario.getLatencyMs() > 0 ? scenario.getLatencyMs() : 2000,
                scenario.getMemorySizeKb() > 0 ? scenario.getMemorySizeKb() : 512,
                scenario.getDurationSeconds() > 0 ? scenario.getDurationSeconds() : 60);
        restTemplate.postForObject(url, null, String.class);
    }

    private void clearFaults() {
        try {
            restTemplate.delete(targetAppBaseUrl + "/faults/clear");
        } catch (Exception e) {
            log.warn("Failed to clear faults: {}", e.getMessage());
        }
    }

    private Map<String, Double> collectMetricsWithLatencyProbe() {
        Map<String, Double> metrics = new HashMap<>();
        try {
            long start = System.currentTimeMillis();
            restTemplate.getForObject(targetAppBaseUrl + "/api/orders", String.class);
            long latency = System.currentTimeMillis() - start;
            metrics.put("p99_latency_ms", (double) latency);
            metrics.put("api_response_time_ms", (double) latency);
        } catch (Exception e) {
            metrics.put("api_error", 1.0);
        }

        // Also collect JVM metrics from actuator
        try {
            String raw = restTemplate.getForObject(targetAppBaseUrl + "/actuator/prometheus", String.class);
            if (raw != null) {
                for (String line : raw.split("\n")) {
                    if (line.startsWith("#") || line.isBlank()) continue;
                    try {
                        if (line.contains("jvm_memory_used_bytes") && line.contains("area=\"heap\"")) {
                            String[] parts = line.split("\\s+");
                            metrics.put("jvm_heap_used_bytes", Double.parseDouble(parts[parts.length - 1]));
                        } else if (line.contains("jvm_memory_max_bytes") && line.contains("area=\"heap\"")) {
                            String[] parts = line.split("\\s+");
                            metrics.put("jvm_heap_max_bytes", Double.parseDouble(parts[parts.length - 1]));
                        }
                    } catch (Exception ignored) {}
                }
            }

            Double heapUsed = metrics.get("jvm_heap_used_bytes");
            Double heapMax = metrics.get("jvm_heap_max_bytes");
            if (heapUsed != null && heapMax != null && heapMax > 0) {
                metrics.put("heap_usage_percent", (heapUsed / heapMax) * 100);
            }
        } catch (Exception e) {
            log.debug("Could not collect JVM metrics: {}", e.getMessage());
        }

        return metrics;
    }

    private void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private String truncate(String s, int max) {
        return s.length() > max ? s.substring(0, max) + "..." : s;
    }
}
