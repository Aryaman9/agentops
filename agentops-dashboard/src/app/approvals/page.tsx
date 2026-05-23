"use client";

import { useEffect, useState, useCallback } from "react";
import { api } from "@/lib/api";
import type { RepairProposal } from "@/lib/types";

const riskColors: Record<string, string> = {
  LOW: "text-green-400 bg-green-900/50 border-green-800",
  MEDIUM: "text-yellow-400 bg-yellow-900/50 border-yellow-800",
  HIGH: "text-red-400 bg-red-900/50 border-red-800",
};

export default function ApprovalsPage() {
  const [proposals, setProposals] = useState<RepairProposal[]>([]);
  const [acting, setActing] = useState<string | null>(null);
  const [result, setResult] = useState<{ id: string; msg: string } | null>(
    null
  );

  const refresh = useCallback(() => {
    api.getApprovals().then(setProposals).catch(console.error);
  }, []);

  useEffect(() => {
    refresh();
    const id = setInterval(refresh, 3000);
    return () => clearInterval(id);
  }, [refresh]);

  async function handleApprove(incidentId: string) {
    setActing(incidentId);
    try {
      await api.approveRepair(incidentId);
      setResult({ id: incidentId, msg: "Repair executed" });
      refresh();
    } catch (e: unknown) {
      setResult({
        id: incidentId,
        msg: `Error: ${e instanceof Error ? e.message : "Unknown"}`,
      });
    } finally {
      setActing(null);
    }
  }

  async function handleReject(incidentId: string) {
    setActing(incidentId);
    try {
      await api.rejectRepair(incidentId);
      setResult({ id: incidentId, msg: "Repair rejected" });
      refresh();
    } catch (e: unknown) {
      setResult({
        id: incidentId,
        msg: `Error: ${e instanceof Error ? e.message : "Unknown"}`,
      });
    } finally {
      setActing(null);
    }
  }

  return (
    <div className="p-6 max-w-4xl mx-auto">
      <h1 className="text-2xl font-bold mb-1">Approval Queue</h1>
      <p className="text-sm text-zinc-500 mb-6">
        Review and approve AI-proposed infrastructure repairs
      </p>

      {proposals.length === 0 ? (
        <div className="text-center py-16 border border-zinc-800 rounded-lg bg-zinc-900/30">
          <div className="text-4xl mb-3">&#10003;</div>
          <p className="text-zinc-400">No pending approvals</p>
          <p className="text-zinc-600 text-sm mt-1">
            Repairs with high confidence are auto-approved. Low-confidence
            proposals appear here.
          </p>
        </div>
      ) : (
        <div className="space-y-4">
          {proposals.map((p) => (
            <div
              key={p.incidentId}
              className="border border-zinc-800 rounded-lg bg-zinc-900/50 overflow-hidden animate-fade-in"
            >
              <div className="p-5">
                <div className="flex items-center gap-3 mb-3">
                  <span className="font-semibold">{p.repairType}</span>
                  <span
                    className={`text-xs px-2 py-0.5 rounded border ${riskColors[p.risk] || "text-zinc-400"}`}
                  >
                    {p.risk} RISK
                  </span>
                  <span className="text-xs text-zinc-500 ml-auto font-mono">
                    {p.incidentId.slice(0, 8)}
                  </span>
                </div>

                <p className="text-sm text-zinc-300 mb-3">{p.description}</p>

                {p.command && (
                  <div className="mb-3">
                    <span className="text-xs text-zinc-500">Command:</span>
                    <pre className="mt-1 text-xs bg-black/50 border border-zinc-800 rounded p-2 text-green-400 font-mono overflow-x-auto">
                      {p.command}
                    </pre>
                  </div>
                )}

                <div className="flex gap-6 text-xs text-zinc-500 mb-3">
                  <span>
                    Confidence: {(p.confidence * 100).toFixed(0)}%
                  </span>
                  <span>
                    Proposed:{" "}
                    {new Date(p.proposedAt).toLocaleTimeString()}
                  </span>
                </div>

                {p.steps.length > 0 && (
                  <div className="mb-3">
                    <span className="text-xs text-zinc-500">Steps:</span>
                    <ol className="mt-1 text-xs text-zinc-400 list-decimal list-inside space-y-0.5">
                      {p.steps.map((s, i) => (
                        <li key={i}>{s}</li>
                      ))}
                    </ol>
                  </div>
                )}

                {result?.id === p.incidentId && (
                  <div className="text-xs px-3 py-2 rounded bg-zinc-800 text-zinc-300 mb-3">
                    {result.msg}
                  </div>
                )}
              </div>

              <div className="flex border-t border-zinc-800">
                <button
                  onClick={() => handleApprove(p.incidentId)}
                  disabled={acting === p.incidentId}
                  className="flex-1 py-3 text-sm font-medium text-green-400 hover:bg-green-900/20 transition-colors disabled:opacity-50 border-r border-zinc-800"
                >
                  {acting === p.incidentId ? "Executing..." : "Approve & Execute"}
                </button>
                <button
                  onClick={() => handleReject(p.incidentId)}
                  disabled={acting === p.incidentId}
                  className="flex-1 py-3 text-sm font-medium text-red-400 hover:bg-red-900/20 transition-colors disabled:opacity-50"
                >
                  Reject
                </button>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
