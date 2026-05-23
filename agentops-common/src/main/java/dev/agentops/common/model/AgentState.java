package dev.agentops.common.model;

public enum AgentState {
    IDLE,
    MONITORING,
    DIAGNOSING,
    DIAGNOSIS_COMPLETE,
    AWAITING_APPROVAL,
    REPAIRING,
    REPAIRED,
    FAILED,
    MANUAL_ESCALATION
}
