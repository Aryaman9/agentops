package dev.agentops.common.model;

public enum FaultType {
    LATENCY_SPIKE,
    MEMORY_LEAK,
    CONNECTION_POOL_EXHAUST,
    CASCADE_FAILURE,
    CPU_SPIKE,
    INTERMITTENT_NPE
}
