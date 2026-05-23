"use client";

import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import type { EvalScenario, EvalResult } from "@/lib/types";

function ScoreBar({ score }: { score: number }) {
  const pct = Math.round(score * 100);
  const color =
    pct >= 80 ? "bg-green-500" : pct >= 50 ? "bg-yellow-500" : "bg-red-500";
  return (
    <div className="flex items-center gap-2">
      <div className="flex-1 h-2 bg-zinc-800 rounded-full overflow-hidden">
        <div
          className={`h-full rounded-full transition-all duration-500 ${color}`}
          style={{ width: `${pct}%` }}
        />
      </div>
      <span className="text-sm font-mono w-12 text-right">{pct}%</span>
    </div>
  );
}

function Check({ ok }: { ok: boolean }) {
  return (
    <span className={ok ? "text-green-400" : "text-red-400"}>
      {ok ? "✓" : "✗"}
    </span>
  );
}

export default function EvalPage() {
  const [scenarios, setScenarios] = useState<EvalScenario[]>([]);
  const [results, setResults] = useState<EvalResult[]>([]);
  const [running, setRunning] = useState<string | null>(null);

  useEffect(() => {
    api.getEvalScenarios().then(setScenarios).catch(console.error);
  }, []);

  async function runScenario(name: string) {
    setRunning(name);
    try {
      const result = await api.runEval(name);
      setResults((prev) => {
        const filtered = prev.filter((r) => r.scenarioName !== name);
        return [...filtered, result];
      });
    } catch (e) {
      console.error("Eval failed:", e);
    } finally {
      setRunning(null);
    }
  }

  async function runAll() {
    setRunning("__all__");
    try {
      const allResults = await api.runAllEvals();
      setResults(allResults);
    } catch (e) {
      console.error("Eval failed:", e);
    } finally {
      setRunning(null);
    }
  }

  const avgScore =
    results.length > 0
      ? results.reduce((s, r) => s + r.overallScore, 0) / results.length
      : 0;

  return (
    <div className="p-6 max-w-5xl mx-auto">
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-2xl font-bold">Evaluation</h1>
          <p className="text-sm text-zinc-500 mt-1">
            Test agent accuracy across fault scenarios
          </p>
        </div>
        <button
          onClick={runAll}
          disabled={running !== null}
          className="px-4 py-2 text-sm bg-blue-600 hover:bg-blue-500 rounded font-medium disabled:opacity-50 transition-colors"
        >
          {running === "__all__" ? "Running All..." : "Run All Scenarios"}
        </button>
      </div>

      {results.length > 0 && (
        <div className="grid grid-cols-3 gap-4 mb-6">
          <div className="border border-zinc-800 rounded-lg p-4 bg-zinc-900/50">
            <div className="text-xs text-zinc-500 mb-1">Average Score</div>
            <ScoreBar score={avgScore} />
          </div>
          <div className="border border-zinc-800 rounded-lg p-4 bg-zinc-900/50">
            <div className="text-xs text-zinc-500 mb-1">Scenarios Run</div>
            <div className="text-2xl font-mono font-bold">
              {results.length}
            </div>
          </div>
          <div className="border border-zinc-800 rounded-lg p-4 bg-zinc-900/50">
            <div className="text-xs text-zinc-500 mb-1">Avg Duration</div>
            <div className="text-2xl font-mono font-bold">
              {results.length > 0
                ? (
                    results.reduce((s, r) => s + r.durationMs, 0) /
                    results.length /
                    1000
                  ).toFixed(1)
                : "0"}
              s
            </div>
          </div>
        </div>
      )}

      <div className="space-y-4">
        {scenarios.map((scenario) => {
          const result = results.find(
            (r) => r.scenarioName === scenario.name
          );
          const isRunning = running === scenario.name || running === "__all__";

          return (
            <div
              key={scenario.name}
              className="border border-zinc-800 rounded-lg bg-zinc-900/50 overflow-hidden"
            >
              <div className="p-5">
                <div className="flex items-center justify-between mb-2">
                  <div className="flex items-center gap-3">
                    <h3 className="font-semibold">{scenario.name}</h3>
                    <span className="text-xs px-2 py-0.5 rounded bg-zinc-800 text-zinc-400">
                      {scenario.faultType}
                    </span>
                  </div>
                  <button
                    onClick={() => runScenario(scenario.name)}
                    disabled={running !== null}
                    className="px-3 py-1 text-xs bg-zinc-800 hover:bg-zinc-700 rounded text-zinc-300 disabled:opacity-50 transition-colors"
                  >
                    {isRunning ? "Running..." : "Run"}
                  </button>
                </div>
                <p className="text-sm text-zinc-400 mb-3">
                  {scenario.description}
                </p>

                <div className="text-xs text-zinc-500 flex gap-4">
                  <span>
                    Expected: {scenario.expected.detectedType}
                  </span>
                  <span>
                    Repair: {scenario.expected.expectedRepairType}
                  </span>
                  <span>
                    Min confidence: {scenario.expected.minConfidence}
                  </span>
                </div>

                {result && (
                  <div className="mt-4 pt-4 border-t border-zinc-800 animate-fade-in">
                    <div className="mb-3">
                      <ScoreBar score={result.overallScore} />
                    </div>

                    <div className="grid grid-cols-3 gap-4 text-sm mb-3">
                      <div className="flex items-center gap-2">
                        <Check ok={result.detectionCorrect} />
                        <span className="text-zinc-400">Detection</span>
                        <span className="text-xs text-zinc-500 ml-auto">
                          {(result.detectionConfidence * 100).toFixed(0)}%
                        </span>
                      </div>
                      <div className="flex items-center gap-2">
                        <Check ok={result.diagnosisCorrect} />
                        <span className="text-zinc-400">Diagnosis</span>
                        <span className="text-xs text-zinc-500 ml-auto">
                          {(result.diagnosisConfidence * 100).toFixed(0)}%
                        </span>
                      </div>
                      <div className="flex items-center gap-2">
                        <Check ok={result.repairCorrect} />
                        <span className="text-zinc-400">Repair</span>
                        <span className="text-xs text-zinc-500 ml-auto">
                          {result.actualRepairType}
                        </span>
                      </div>
                    </div>

                    <div className="text-xs text-zinc-500 space-y-1">
                      <div>
                        Diagnosis: {result.actualDiagnosis}
                      </div>
                      <div>
                        Duration: {(result.durationMs / 1000).toFixed(1)}s
                      </div>
                      {result.notes.map((n, i) => (
                        <div key={i} className="text-zinc-600">
                          {n}
                        </div>
                      ))}
                    </div>
                  </div>
                )}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
