package dev.agentops.orchestrator.evaluation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class EvalResultTest {

    @Test
    @DisplayName("Perfect score when all phases correct")
    void allCorrect_perfectScore() {
        double score = EvalResult.computeScore(true, true, true);
        assertThat(score).isCloseTo(1.0, within(0.001));
    }

    @Test
    @DisplayName("Zero score when all phases incorrect")
    void allIncorrect_zeroScore() {
        double score = EvalResult.computeScore(false, false, false);
        assertThat(score).isCloseTo(0.0, within(0.001));
    }

    @Test
    @DisplayName("Detection only = 30%")
    void detectionOnly_thirtyPercent() {
        double score = EvalResult.computeScore(true, false, false);
        assertThat(score).isCloseTo(0.30, within(0.001));
    }

    @Test
    @DisplayName("Diagnosis only = 50%")
    void diagnosisOnly_fiftyPercent() {
        double score = EvalResult.computeScore(false, true, false);
        assertThat(score).isCloseTo(0.50, within(0.001));
    }

    @Test
    @DisplayName("Repair only = 20%")
    void repairOnly_twentyPercent() {
        double score = EvalResult.computeScore(false, false, true);
        assertThat(score).isCloseTo(0.20, within(0.001));
    }

    @Test
    @DisplayName("Detection + diagnosis = 80%")
    void detectionAndDiagnosis_eightyPercent() {
        double score = EvalResult.computeScore(true, true, false);
        assertThat(score).isCloseTo(0.80, within(0.001));
    }

    @Test
    @DisplayName("Detection + repair = 50%")
    void detectionAndRepair_fiftyPercent() {
        double score = EvalResult.computeScore(true, false, true);
        assertThat(score).isCloseTo(0.50, within(0.001));
    }

    @Test
    @DisplayName("Diagnosis + repair = 70%")
    void diagnosisAndRepair_seventyPercent() {
        double score = EvalResult.computeScore(false, true, true);
        assertThat(score).isCloseTo(0.70, within(0.001));
    }

    @Test
    @DisplayName("EvalResult builder populates all fields")
    void builder_populatesAllFields() {
        EvalResult result = EvalResult.builder()
                .scenarioName("test-scenario")
                .detectionCorrect(true)
                .diagnosisCorrect(true)
                .repairCorrect(false)
                .overallScore(0.8)
                .detectionConfidence(0.92)
                .diagnosisConfidence(0.88)
                .totalCostUsd(0.005)
                .totalTokens(1000)
                .durationMs(5000)
                .actualDiagnosis("latency spike detected")
                .actualRepairType("CLEAR_FAULT")
                .notes(List.of("note 1", "note 2"))
                .build();

        assertThat(result.getScenarioName()).isEqualTo("test-scenario");
        assertThat(result.isDetectionCorrect()).isTrue();
        assertThat(result.isDiagnosisCorrect()).isTrue();
        assertThat(result.isRepairCorrect()).isFalse();
        assertThat(result.getOverallScore()).isEqualTo(0.8);
        assertThat(result.getTotalCostUsd()).isEqualTo(0.005);
        assertThat(result.getNotes()).hasSize(2);
        assertThat(result.getEvaluatedAt()).isNotNull();
    }
}
