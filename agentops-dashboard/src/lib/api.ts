const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";

async function fetchJSON<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, init);
  if (!res.ok) throw new Error(`${res.status} ${res.statusText}`);
  return res.json();
}

export const api = {
  getIncidents: () => fetchJSON<import("./types").Incident[]>("/api/incidents"),

  getApprovals: () =>
    fetchJSON<import("./types").RepairProposal[]>("/api/approvals"),

  approveRepair: (incidentId: string) =>
    fetchJSON<string>(`/api/approvals/${incidentId}/approve`, {
      method: "POST",
    }),

  rejectRepair: (incidentId: string) =>
    fetchJSON<string>(`/api/approvals/${incidentId}/reject`, {
      method: "POST",
    }),

  getEvalScenarios: () =>
    fetchJSON<import("./types").EvalScenario[]>("/api/eval/scenarios"),

  runEval: (scenarioName: string) =>
    fetchJSON<import("./types").EvalResult>(
      `/api/eval/run/${scenarioName}`,
      { method: "POST" }
    ),

  runAllEvals: () =>
    fetchJSON<import("./types").EvalResult[]>("/api/eval/run", {
      method: "POST",
    }),

  triggerCheck: () =>
    fetchJSON<string>("/api/demo/trigger-check", { method: "POST" }),

  injectFault: (type: string, latencyMs = 3000, memorySizeKb = 0) =>
    fetch(
      `http://localhost:8081/faults/inject?type=${type}&latencyMs=${latencyMs}&memorySizeKb=${memorySizeKb}&durationSeconds=120`,
      { method: "POST" }
    ),

  clearFaults: () =>
    fetch("http://localhost:8081/faults/clear", { method: "DELETE" }),
};
