package dev.agentops.target.controller;

import dev.agentops.common.model.FaultType;
import dev.agentops.target.fault.FaultInjector;
import dev.agentops.target.fault.FaultInjector.FaultConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Set;

@RestController
@RequestMapping("/faults")
@CrossOrigin(origins = {"http://localhost:3000", "http://localhost:3001"})
@RequiredArgsConstructor
public class FaultController {
    private final FaultInjector faultInjector;

    @PostMapping("/inject")
    public String injectFault(@RequestParam FaultType type,
                              @RequestParam(defaultValue = "2000") int latencyMs,
                              @RequestParam(defaultValue = "512") int memorySizeKb,
                              @RequestParam(defaultValue = "60") int durationSeconds) {
        faultInjector.injectFault(type, new FaultConfig(latencyMs, memorySizeKb, durationSeconds));
        return "Fault injected: " + type;
    }

    @DeleteMapping("/clear")
    public String clearAll() {
        faultInjector.clearAll();
        return "All faults cleared";
    }

    @DeleteMapping("/clear/{type}")
    public String clearFault(@PathVariable FaultType type) {
        faultInjector.clearFault(type);
        return "Fault cleared: " + type;
    }

    @GetMapping("/active")
    public Set<FaultType> getActiveFaults() {
        return faultInjector.getActiveFaults();
    }
}
