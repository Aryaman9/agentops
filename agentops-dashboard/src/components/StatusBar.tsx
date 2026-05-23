"use client";

export function StatusBar({ connected }: { connected: boolean }) {
  return (
    <div className="flex items-center gap-3 px-4 py-2 bg-gray-900 border-b border-gray-800">
      <div className="flex items-center gap-2">
        <span
          className={`w-2.5 h-2.5 rounded-full ${connected ? "bg-green-400 animate-pulse" : "bg-red-500"}`}
        />
        <span className="text-sm text-gray-300">
          {connected ? "Connected" : "Disconnected"}
        </span>
      </div>
      <span className="text-gray-600">|</span>
      <span className="text-sm text-gray-400">AgentOps Orchestrator</span>
    </div>
  );
}
