export interface Incident {
  id: string;
  detectedFaultType: string;
  severity: string;
  description: string;
  confidence: number;
  state: string;
  detectedAt: string;
  resolvedAt?: string;
}

export interface AgentDecision {
  incidentId: string;
  agentName: string;
  action: string;
  reasoning: string;
  modelUsed: string;
  tokensUsed: number;
  cost: number;
  timestamp: string;
}

export interface CostRecord {
  incidentId: string;
  agentName: string;
  model: string;
  inputTokens: number;
  outputTokens: number;
  costUsd: number;
  timestamp: string;
}

export interface IncidentEvent {
  type: "INCIDENT";
  incident: Incident;
  decisions: AgentDecision[];
  costs: CostRecord[];
  totalCost: number;
  timestamp: string;
}

export interface HeartbeatEvent {
  type: "HEARTBEAT";
  metrics: Record<string, number>;
  timestamp: string;
}

export interface AgentTraceEvent {
  type: "AGENT_TRACE";
  agent: string;
  action: string;
  detail: string;
  timestamp: string;
}

export type DashboardEvent = IncidentEvent | HeartbeatEvent | AgentTraceEvent;

export interface RepairProposal {
  incidentId: string;
  repairType: string;
  description: string;
  command: string;
  confidence: number;
  risk: "LOW" | "MEDIUM" | "HIGH";
  steps: string[];
  approvalStatus: string;
  proposedAt: string;
  executedAt?: string;
}

export interface EvalResult {
  scenarioName: string;
  detectionCorrect: boolean;
  diagnosisCorrect: boolean;
  repairCorrect: boolean;
  overallScore: number;
  detectionConfidence: number;
  diagnosisConfidence: number;
  totalCostUsd: number;
  totalTokens: number;
  durationMs: number;
  actualDiagnosis: string;
  actualRepairType: string;
  notes: string[];
  evaluatedAt: string;
}

export interface EvalScenario {
  name: string;
  description: string;
  faultType: string;
  latencyMs: number;
  memorySizeKb: number;
  durationSeconds: number;
  expected: {
    detectedType: string;
    rootCauseContains: string;
    expectedRepairType: string;
    minConfidence: number;
  };
}
