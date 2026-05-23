package dev.agentops.orchestrator.tool;

import dev.agentops.orchestrator.routing.OpenRouterClient.ToolDefinition;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Component
@Slf4j
public class ToolRegistry {
    private final Map<String, AgentTool> tools = new HashMap<>();

    public ToolRegistry(List<AgentTool> agentTools) {
        for (AgentTool tool : agentTools) {
            tools.put(tool.name(), tool);
            log.info("Registered agent tool: {}", tool.name());
        }
    }

    public Optional<AgentTool> resolve(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    public List<ToolDefinition> getToolDefinitions() {
        return tools.values().stream()
                .map(t -> new ToolDefinition(t.name(), t.description(), t.parametersJson()))
                .toList();
    }

    public List<String> getToolNames() {
        return List.copyOf(tools.keySet());
    }
}
