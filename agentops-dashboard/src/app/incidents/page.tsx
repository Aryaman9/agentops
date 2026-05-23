"use client";

import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import { useApp } from "@/components/AppShell";
import type { Incident, AgentTraceEvent } from "@/lib/types";

const stateColors: Record<string, string> = {
  MONITORING: "bg-blue-500",
  DIAGNOSING: "bg-yellow-500 animate-pulse",
  DIAGNOSIS_COMPLETE: "bg-yellow-600",
  AWAITING_APPROVAL: "bg-orange-500 animate-pulse",
  REPAIRING: "bg-purple-500 animate-pulse",
  REPAIRED: "bg-green-500",
  FAILED: "bg-red-500",
};

const stateBorder: Record<string, string> = {
  MONITORING: "border-blue-800",
  DIAGNOSING: "border-yellow-800",
  DIAGNOSIS_COMPLETE: "border-yellow-800",
  AWAITING_APPROVAL: "border-orange-800",
  REPAIRING: "border-purple-800",
  REPAIRED: "border-green-800",
  FAILED: "border-red-800",
};

export default function IncidentsPage() {
  const [incidents, setIncidents] = useState<Incident[]>([]);
  const [selected, setSelected] = useState<string | null>(null);
  const { events } = useApp();

  useEffect(() => {
    api.getIncidents().then(setIncidents).catch(console.error);
    const id = setInterval(() => {
      api.getIncidents().then(setIncidents).catch(console.error);
    }, 5000);
    return () => clearInterval(id);
  }, []);

  const traces = events
    .filter((e): e is AgentTraceEvent => e.type === "AGENT_TRACE")
    .slice(0, 50);

  const selectedIncident = incidents.find((i) => i.id === selected);

  return (
    <div className="p-6 max-w-6xl mx-auto">
      <h1 className="text-2xl font-bold mb-1">Incidents</h1>
      <p className="text-sm text-zinc-500 mb-6">
        Active and resolved infrastructure incidents
      </p>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="lg:col-span-2 space-y-3">
          {incidents.length === 0 && (
            <div className="text-center text-zinc-500 py-12 border border-zinc-800 rounded-lg">
              No incidents detected yet
            </div>
          )}
          {incidents.map((inc) => (
            <button
              key={inc.id}
              onClick={() => setSelected(inc.id)}
              className={`w-full text-left border rounded-lg p-4 transition-colors ${
                selected === inc.id
                  ? "bg-zinc-800/80 " + (stateBorder[inc.state] || "border-zinc-700")
                  : "bg-zinc-900/50 border-zinc-800 hover:bg-zinc-800/50"
              }`}
            >
              <div className="flex items-center gap-2 mb-2">
                <span
                  className={`w-2 h-2 rounded-full ${stateColors[inc.state] || "bg-zinc-500"}`}
                />
                <span className="font-semibold text-sm">
                  {inc.detectedFaultType}
                </span>
                <span className="text-xs px-2 py-0.5 rounded bg-zinc-800 text-zinc-400">
                  {inc.state}
                </span>
                <span className="text-xs text-zinc-500 ml-auto font-mono">
                  {inc.id.slice(0, 8)}
                </span>
              </div>
              <p className="text-xs text-zinc-400 line-clamp-2">
                {inc.description}
              </p>
              <div className="flex gap-4 mt-2 text-xs text-zinc-500">
                <span>Confidence: {(inc.confidence * 100).toFixed(0)}%</span>
                <span>Severity: {inc.severity}</span>
                <span>
                  {new Date(inc.detectedAt).toLocaleTimeString()}
                </span>
              </div>
            </button>
          ))}
        </div>

        <div className="space-y-4">
          <div className="border border-zinc-800 rounded-lg p-4 bg-zinc-900/50">
            <h3 className="font-semibold text-sm mb-3">Incident Detail</h3>
            {selectedIncident ? (
              <div className="space-y-3 text-sm">
                <div>
                  <span className="text-zinc-500">ID:</span>{" "}
                  <span className="font-mono text-xs">
                    {selectedIncident.id}
                  </span>
                </div>
                <div>
                  <span className="text-zinc-500">Type:</span>{" "}
                  {selectedIncident.detectedFaultType}
                </div>
                <div>
                  <span className="text-zinc-500">State:</span>{" "}
                  <span
                    className={`inline-block w-2 h-2 rounded-full mr-1 ${stateColors[selectedIncident.state] || "bg-zinc-500"}`}
                  />
                  {selectedIncident.state}
                </div>
                <div>
                  <span className="text-zinc-500">Confidence:</span>{" "}
                  {(selectedIncident.confidence * 100).toFixed(0)}%
                </div>
                <div>
                  <span className="text-zinc-500">Severity:</span>{" "}
                  {selectedIncident.severity}
                </div>
                <div>
                  <span className="text-zinc-500">Detected:</span>{" "}
                  {new Date(selectedIncident.detectedAt).toLocaleString()}
                </div>
                <div className="pt-2 border-t border-zinc-800">
                  <span className="text-zinc-500">Description:</span>
                  <p className="text-zinc-300 mt-1 text-xs">
                    {selectedIncident.description}
                  </p>
                </div>
              </div>
            ) : (
              <p className="text-zinc-500 text-xs">
                Select an incident to view details
              </p>
            )}
          </div>

          <div className="border border-zinc-800 rounded-lg p-4 bg-zinc-900/50">
            <h3 className="font-semibold text-sm mb-3">
              Recent Agent Traces
            </h3>
            {traces.length === 0 ? (
              <p className="text-zinc-500 text-xs">No traces yet</p>
            ) : (
              <div className="space-y-2 max-h-80 overflow-y-auto">
                {traces.map((t, i) => (
                  <div
                    key={`${t.timestamp}-${i}`}
                    className="text-xs border-l-2 border-purple-800 pl-2 py-1"
                  >
                    <div className="flex items-center gap-2">
                      <span className="text-purple-400 font-mono">
                        {t.agent}
                      </span>
                      <span className="text-zinc-500">{t.action}</span>
                    </div>
                    <p className="text-zinc-400 mt-0.5 line-clamp-2">
                      {t.detail}
                    </p>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
