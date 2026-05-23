package dev.agentops.orchestrator.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.agentops.common.model.FaultType;
import dev.agentops.common.model.Incident;
import dev.agentops.common.model.Severity;
import dev.agentops.orchestrator.routing.ModelClient;
import dev.agentops.orchestrator.routing.ModelRouter;
import dev.agentops.orchestrator.routing.OpenRouterClient;
import dev.agentops.orchestrator.tool.ToolRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class DiagnosisAgentParsingTest {

    private DiagnosisAgent diagnosisAgent;
    private ModelRouter modelRouter;
    private OpenRouterClient mockClient;

    @BeforeEach
    void setUp() {
        modelRouter = Mockito.mock(ModelRouter.class);
        mockClient = Mockito.mock(OpenRouterClient.class);
        ToolRegistry toolRegistry = new ToolRegistry(List.of());

        when(modelRouter.modelForComplexity(any())).thenReturn("test-model");
        when(modelRouter.getOpenRouterClient()).thenReturn(mockClient);

        diagnosisAgent = new DiagnosisAgent(modelRouter, toolRegistry, new ObjectMapper());
    }

    private Incident sampleIncident() {
        return Incident.builder()
                .detectedFaultType(FaultType.LATENCY_SPIKE)
                .severity(Severity.HIGH)
                .confidence(0.92)
                .description("p99 latency > 2000ms")
                .build();
    }

    @Nested
    @DisplayName("JSON diagnosis parsing")
    class DiagnosisParsing {

        @Test
        @DisplayName("Parses clean JSON diagnosis correctly")
        void parsesCleanJson() {
            String response = """
                    {"root_cause": "Latency spike", "fault_type": "LATENCY_SPIKE", "confidence": 0.92, "evidence": ["high p99"], "recommended_fix": "Clear fault"}
                    """;
            when(mockClient.chat(any())).thenReturn(
                    new ModelClient.ChatResponse(response, 100, 50, "test-model"));

            AgentContext ctx = new AgentContext("test-1");
            AgentResult<DiagnosisAgent.DiagnosisResult> result = diagnosisAgent.execute(ctx, sampleIncident());

            assertThat(result.getOutput().rootCause()).isEqualTo("Latency spike");
            assertThat(result.getOutput().faultType()).isEqualTo("LATENCY_SPIKE");
            assertThat(result.getOutput().confidence()).isEqualTo(0.92);
        }

        @Test
        @DisplayName("Parses JSON wrapped in markdown code block")
        void parsesMarkdownWrapped() {
            String response = """
                    Based on my analysis, here is the diagnosis:
                    ```json
                    {"root_cause": "Memory leak detected", "fault_type": "MEMORY_LEAK", "confidence": 0.88, "evidence": ["growing heap"], "recommended_fix": "Restart"}
                    ```
                    This concludes my investigation.
                    """;
            when(mockClient.chat(any())).thenReturn(
                    new ModelClient.ChatResponse(response, 200, 100, "test-model"));

            AgentContext ctx = new AgentContext("test-2");
            AgentResult<DiagnosisAgent.DiagnosisResult> result = diagnosisAgent.execute(ctx, sampleIncident());

            assertThat(result.getOutput().rootCause()).isEqualTo("Memory leak detected");
            assertThat(result.getOutput().faultType()).isEqualTo("MEMORY_LEAK");
        }

        @Test
        @DisplayName("Handles alternative field names (type, reasoning)")
        void handlesAlternativeFieldNames() {
            String response = """
                    {"type": "LATENCY_SPIKE", "confidence": 0.85, "reasoning": "High p99 latency observed"}
                    """;
            when(mockClient.chat(any())).thenReturn(
                    new ModelClient.ChatResponse(response, 100, 50, "test-model"));

            AgentContext ctx = new AgentContext("test-3");
            AgentResult<DiagnosisAgent.DiagnosisResult> result = diagnosisAgent.execute(ctx, sampleIncident());

            assertThat(result.getOutput().rootCause()).isEqualTo("High p99 latency observed");
            assertThat(result.getOutput().faultType()).isEqualTo("LATENCY_SPIKE");
        }

        @Test
        @DisplayName("Falls back gracefully when no JSON parseable")
        void fallsBackOnNoJson() {
            String response = "I cannot determine the root cause with available information.";
            when(mockClient.chat(any())).thenReturn(
                    new ModelClient.ChatResponse(response, 100, 50, "test-model"));

            AgentContext ctx = new AgentContext("test-4");
            AgentResult<DiagnosisAgent.DiagnosisResult> result = diagnosisAgent.execute(ctx, sampleIncident());

            assertThat(result.getOutput().faultType()).isEqualTo("UNKNOWN");
            assertThat(result.getOutput().confidence()).isEqualTo(0.5);
        }

        @Test
        @DisplayName("Skips irrelevant JSON objects, finds diagnosis")
        void skipsIrrelevantJson() {
            String response = """
                    Here are my findings. I used the tool: {"name": "metrics_query", "result": "ok"}
                    The diagnosis is: {"root_cause": "Connection pool exhausted", "fault_type": "CONNECTION_POOL_EXHAUST", "confidence": 0.78, "evidence": ["pool at max"], "recommended_fix": "Increase pool size"}
                    """;
            when(mockClient.chat(any())).thenReturn(
                    new ModelClient.ChatResponse(response, 200, 100, "test-model"));

            AgentContext ctx = new AgentContext("test-5");
            AgentResult<DiagnosisAgent.DiagnosisResult> result = diagnosisAgent.execute(ctx, sampleIncident());

            assertThat(result.getOutput().rootCause()).isEqualTo("Connection pool exhausted");
            assertThat(result.getOutput().faultType()).isEqualTo("CONNECTION_POOL_EXHAUST");
        }
    }

    @Nested
    @DisplayName("Tool call extraction")
    class ToolCallExtraction {

        @Test
        @DisplayName("Detects TOOL_CALL and re-prompts, then gets final answer")
        void detectsToolCallThenFinalAnswer() {
            String toolResponse = "TOOL_CALL: {\"name\": \"health_check\", \"arguments\": {}}";
            String finalResponse = """
                    {"root_cause": "All systems healthy after check", "fault_type": "LATENCY_SPIKE", "confidence": 0.90, "evidence": [], "recommended_fix": "Clear fault"}
                    """;

            when(mockClient.chat(any()))
                    .thenReturn(new ModelClient.ChatResponse(toolResponse, 50, 30, "test-model"))
                    .thenReturn(new ModelClient.ChatResponse(finalResponse, 100, 50, "test-model"));

            AgentContext ctx = new AgentContext("test-6");
            AgentResult<DiagnosisAgent.DiagnosisResult> result = diagnosisAgent.execute(ctx, sampleIncident());

            assertThat(result.getOutput().rootCause()).contains("healthy");
            assertThat(result.getEvidence().size()).isGreaterThan(1); // Multiple iterations
        }
    }

    @Nested
    @DisplayName("Cost tracking")
    class CostTracking {

        @Test
        @DisplayName("Records cost per LLM call")
        void recordsCostPerCall() {
            String response = """
                    {"root_cause": "test", "fault_type": "LATENCY_SPIKE", "confidence": 0.9, "evidence": [], "recommended_fix": "fix"}
                    """;
            when(mockClient.chat(any())).thenReturn(
                    new ModelClient.ChatResponse(response, 200, 80, "test-model"));

            AgentContext ctx = new AgentContext("test-7");
            diagnosisAgent.execute(ctx, sampleIncident());

            assertThat(ctx.getCosts()).isNotEmpty();
            assertThat(ctx.getTotalTokens()).isGreaterThan(0);
        }
    }
}
