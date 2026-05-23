package dev.agentops.orchestrator.evaluation;

import dev.agentops.common.model.FaultType;
import lombok.Data;

import java.util.List;

@Data
public class EvalScenario {
    private String name;
    private String description;
    private FaultType faultType;
    private int latencyMs;
    private int memorySizeKb;
    private int durationSeconds;
    private ExpectedResult expected;

    @Data
    public static class ExpectedResult {
        private FaultType detectedType;
        private String rootCauseContains;
        private String expectedRepairType;
        private double minConfidence;
        private List<String> evidenceKeywords;
    }
}
