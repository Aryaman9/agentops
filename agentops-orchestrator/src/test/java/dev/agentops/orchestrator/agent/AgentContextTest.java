package dev.agentops.orchestrator.agent;

import dev.agentops.common.model.AgentDecision;
import dev.agentops.common.model.CostRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class AgentContextTest {

    private AgentContext context;

    @BeforeEach
    void setUp() {
        context = new AgentContext("incident-123");
    }

    @Test
    @DisplayName("Stores incident ID")
    void storesIncidentId() {
        assertThat(context.getIncidentId()).isEqualTo("incident-123");
    }

    @Test
    @DisplayName("Starts with zero cost and tokens")
    void startsEmpty() {
        assertThat(context.getTotalCost()).isEqualTo(0.0);
        assertThat(context.getTotalTokens()).isEqualTo(0);
        assertThat(context.getDecisions()).isEmpty();
        assertThat(context.getCosts()).isEmpty();
    }

    @Test
    @DisplayName("Aggregates cost from multiple records")
    void aggregatesCost() {
        context.recordCost(CostRecord.builder()
                .incidentId("incident-123")
                .agentName("MonitorAgent")
                .model("haiku")
                .inputTokens(100)
                .outputTokens(50)
                .costUsd(0.001)
                .build());

        context.recordCost(CostRecord.builder()
                .incidentId("incident-123")
                .agentName("DiagnosisAgent")
                .model("sonnet")
                .inputTokens(500)
                .outputTokens(200)
                .costUsd(0.01)
                .build());

        assertThat(context.getTotalCost()).isCloseTo(0.011, within(0.0001));
        assertThat(context.getTotalTokens()).isEqualTo(850); // 100+50+500+200
        assertThat(context.getCosts()).hasSize(2);
    }

    @Test
    @DisplayName("Records decisions")
    void recordsDecisions() {
        context.recordDecision(AgentDecision.builder()
                .incidentId("incident-123")
                .agentName("MonitorAgent")
                .action("detect_anomaly")
                .reasoning("High latency detected")
                .tokensUsed(150)
                .cost(0.001)
                .timestamp(Instant.now())
                .build());

        assertThat(context.getDecisions()).hasSize(1);
        assertThat(context.getDecisions().getFirst().getAction()).isEqualTo("detect_anomaly");
    }

    @Test
    @DisplayName("Memory store and recall")
    void memoryStoreAndRecall() {
        context.remember("last_metric", 3007.0);
        context.remember("fault_type", "LATENCY_SPIKE");

        assertThat(context.<Double>recall("last_metric")).isEqualTo(3007.0);
        assertThat(context.<String>recall("fault_type")).isEqualTo("LATENCY_SPIKE");
        assertThat((Object) context.recall("nonexistent")).isNull();
    }
}
