package dev.agentops.orchestrator.evaluation;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;

@Data
@Builder
public class EvalResult {
    private String scenarioName;
    private boolean detectionCorrect;
    private boolean diagnosisCorrect;
    private boolean repairCorrect;
    private double overallScore;
    private double detectionConfidence;
    private double diagnosisConfidence;
    private double totalCostUsd;
    private int totalTokens;
    private long durationMs;
    private String actualDiagnosis;
    private String actualRepairType;
    private List<String> notes;
    @Builder.Default
    private Instant evaluatedAt = Instant.now();

    public static double computeScore(boolean detection, boolean diagnosis, boolean repair) {
        double score = 0.0;
        if (detection) score += 0.30;
        if (diagnosis) score += 0.50;
        if (repair) score += 0.20;
        return score;
    }
}
