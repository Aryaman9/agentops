package dev.agentops.orchestrator.routing;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class OpenRouterClientMockTest {

    private OpenRouterClient client;

    @BeforeEach
    void setUp() {
        client = new OpenRouterClient();
        // No API key → runs in mock mode
        ReflectionTestUtils.setField(client, "enabled", false);
        ReflectionTestUtils.setField(client, "defaultModel", "test-model");
    }

    @Nested
    @DisplayName("Monitor agent mocks")
    class MonitorMocks {

        @Test
        @DisplayName("High latency metrics → LATENCY_SPIKE anomaly")
        void highLatency_detectsLatencySpike() {
            var request = new ModelClient.ChatRequest(
                    "You are an infrastructure monitoring agent. You analyze application metrics and detect anomalies.",
                    "Current application metrics:\n- p99_latency_ms: 3007.0\n- api_response_time_ms: 3007.0",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.content()).contains("LATENCY_SPIKE");
            assertThat(response.content()).contains("\"anomaly\": true");
        }

        @Test
        @DisplayName("Normal latency metrics → no anomaly")
        void normalLatency_noAnomaly() {
            var request = new ModelClient.ChatRequest(
                    "You are an infrastructure monitoring agent.",
                    "Current application metrics:\n- p99_latency_ms: 15.0\n- api_response_time_ms: 15.0",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.content()).contains("\"anomaly\": false");
        }

        @Test
        @DisplayName("Heap metrics present → MEMORY_LEAK anomaly")
        void heapMetrics_detectsMemoryLeak() {
            var request = new ModelClient.ChatRequest(
                    "You are an infrastructure monitoring agent.",
                    "Current application metrics:\n- jvm_heap_used_bytes: 8000000.0\n- p99_latency_ms: 10.0",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.content()).contains("MEMORY_LEAK");
        }
    }

    @Nested
    @DisplayName("Diagnosis agent mocks")
    class DiagnosisMocks {

        @Test
        @DisplayName("Latency spike context → LATENCY_SPIKE diagnosis")
        void latencySpike_diagnoses() {
            var request = new ModelClient.ChatRequest(
                    "You are an expert infrastructure diagnosis agent. An anomaly has been detected. Your job is to investigate the root cause.",
                    "detected_fault_type: LATENCY_SPIKE\n- p99 latency exceeds threshold",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.content()).contains("LATENCY_SPIKE");
            assertThat(response.content()).contains("root_cause");
        }

        @Test
        @DisplayName("Memory leak context → MEMORY_LEAK diagnosis")
        void memoryLeak_diagnoses() {
            var request = new ModelClient.ChatRequest(
                    "You are an expert infrastructure diagnosis agent. An anomaly has been detected. Your job is to investigate the root cause.",
                    "detected_fault_type: MEMORY_LEAK\n- heap growing",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.content()).contains("MEMORY_LEAK");
            assertThat(response.content()).contains("root_cause");
        }
    }

    @Nested
    @DisplayName("Repair agent mocks")
    class RepairMocks {

        @Test
        @DisplayName("Latency spike → CLEAR_FAULT repair")
        void latencySpike_clearsFault() {
            var request = new ModelClient.ChatRequest(
                    "You are an infrastructure repair agent. Given a diagnosis of an application issue, propose a repair. Available repair actions: CLEAR_FAULT, RESTART_SERVICE",
                    "fault_type: LATENCY_SPIKE\n- root_cause: high latency",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.content()).contains("CLEAR_FAULT");
            assertThat(response.content()).contains("repair_type");
        }

        @Test
        @DisplayName("Memory leak → CLEAR_FAULT repair")
        void memoryLeak_clearsFault() {
            var request = new ModelClient.ChatRequest(
                    "You are an infrastructure repair agent. Given a diagnosis, propose a repair. Available repair actions.",
                    "fault_type: MEMORY_LEAK\n- root_cause: memory leak detected",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.content()).contains("CLEAR_FAULT");
        }
    }

    @Nested
    @DisplayName("Response structure")
    class ResponseStructure {

        @Test
        @DisplayName("Mock response includes token counts")
        void includesTokenCounts() {
            var request = new ModelClient.ChatRequest(
                    "system prompt",
                    "p99_latency_ms: 3000.0",
                    "test-model"
            );

            var response = client.chat(request);

            assertThat(response.inputTokens()).isGreaterThan(0);
            assertThat(response.outputTokens()).isGreaterThan(0);
        }

        @Test
        @DisplayName("toCostRecord creates valid cost record")
        void toCostRecord_valid() {
            var request = new ModelClient.ChatRequest(
                    "system prompt",
                    "p99_latency_ms: 3000.0",
                    "test-model"
            );

            var response = client.chat(request);
            var costRecord = response.toCostRecord("incident-1", "TestAgent");

            assertThat(costRecord.getIncidentId()).isEqualTo("incident-1");
            assertThat(costRecord.getAgentName()).isEqualTo("TestAgent");
            assertThat(costRecord.getInputTokens()).isGreaterThan(0);
        }
    }
}
