package dev.agentops.orchestrator.routing;

import dev.agentops.common.model.CostRecord;

public interface ModelClient {

    ChatResponse chat(ChatRequest request);

    String getModelName();

    record ChatRequest(String systemPrompt, String userMessage, String model) {}

    record ChatResponse(String content, int inputTokens, int outputTokens, String model) {
        public CostRecord toCostRecord(String incidentId, String agentName) {
            double cost = estimateCost(inputTokens, outputTokens, model);
            return CostRecord.builder()
                    .incidentId(incidentId)
                    .agentName(agentName)
                    .model(model)
                    .inputTokens(inputTokens)
                    .outputTokens(outputTokens)
                    .costUsd(cost)
                    .build();
        }

        private static double estimateCost(int input, int output, String model) {
            return switch (model) {
                case String m when m.contains("haiku") -> (input * 0.25 + output * 1.25) / 1_000_000;
                case String m when m.contains("sonnet") -> (input * 3.0 + output * 15.0) / 1_000_000;
                case String m when m.contains("opus") -> (input * 15.0 + output * 75.0) / 1_000_000;
                case String m when m.contains("gpt-4o-mini") -> (input * 0.15 + output * 0.60) / 1_000_000;
                case String m when m.contains("gpt-4o") -> (input * 2.50 + output * 10.0) / 1_000_000;
                default -> (input * 1.0 + output * 3.0) / 1_000_000;
            };
        }
    }
}
