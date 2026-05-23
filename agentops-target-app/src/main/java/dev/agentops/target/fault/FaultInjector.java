package dev.agentops.target.fault;

import dev.agentops.common.model.FaultType;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
@Slf4j
public class FaultInjector {
    private final Set<FaultType> activeFaults = ConcurrentHashMap.newKeySet();
    private final Map<FaultType, FaultConfig> faultConfigs = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<byte[]> memoryLeakBuffer = new CopyOnWriteArrayList<>();

    public FaultInjector(MeterRegistry registry) {
        Gauge.builder("faults.active", activeFaults, Set::size)
                .description("Number of active fault injections")
                .register(registry);
    }

    public void injectFault(FaultType type, FaultConfig config) {
        activeFaults.add(type);
        faultConfigs.put(type, config);
        log.warn("FAULT INJECTED: type={}, config={}", type, config);

        if (type == FaultType.MEMORY_LEAK) {
            startMemoryLeak(config);
        }
    }

    public void clearFault(FaultType type) {
        activeFaults.remove(type);
        faultConfigs.remove(type);
        if (type == FaultType.MEMORY_LEAK) {
            memoryLeakBuffer.clear();
        }
        log.info("Fault cleared: type={}", type);
    }

    public void clearAll() {
        activeFaults.clear();
        faultConfigs.clear();
        memoryLeakBuffer.clear();
        log.info("All faults cleared");
    }

    public Set<FaultType> getActiveFaults() {
        return Set.copyOf(activeFaults);
    }

    public void maybeInjectLatency(String operation) {
        if (activeFaults.contains(FaultType.LATENCY_SPIKE)) {
            var config = faultConfigs.get(FaultType.LATENCY_SPIKE);
            int delayMs = config != null ? config.latencyMs() : 2000;
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            log.debug("Latency injected: operation={}, delayMs={}", operation, delayMs);
        }
    }

    public void maybeInjectError(String operation) {
        if (activeFaults.contains(FaultType.INTERMITTENT_NPE)) {
            if (Math.random() < 0.10) {
                log.error("Injected NPE in operation={}", operation);
                throw new NullPointerException("Injected fault: null reference in " + operation);
            }
        }
    }

    private void startMemoryLeak(FaultConfig config) {
        int chunkSizeKb = config != null ? config.memorySizeKb() : 512;
        Thread leakThread = new Thread(() -> {
            while (activeFaults.contains(FaultType.MEMORY_LEAK)) {
                memoryLeakBuffer.add(new byte[chunkSizeKb * 1024]);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "memory-leak-injector");
        leakThread.setDaemon(true);
        leakThread.start();
    }

    public record FaultConfig(int latencyMs, int memorySizeKb, int durationSeconds) {
        public FaultConfig() {
            this(2000, 512, 60);
        }
    }
}
