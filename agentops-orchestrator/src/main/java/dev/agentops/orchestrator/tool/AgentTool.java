package dev.agentops.orchestrator.tool;

public interface AgentTool {
    String name();
    String description();
    String parametersJson();
    ToolResult execute(String argumentsJson);

    record ToolResult(boolean success, String output) {
        public static ToolResult ok(String output) {
            return new ToolResult(true, output);
        }
        public static ToolResult error(String message) {
            return new ToolResult(false, message);
        }
    }
}
