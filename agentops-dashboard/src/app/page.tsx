"use client";

import { useApp } from "@/components/AppShell";
import { EventFeed } from "@/components/EventFeed";
import { api } from "@/lib/api";
import { useState } from "react";

export default function Home() {
  const { events, clearEvents } = useApp();
  const [injecting, setInjecting] = useState(false);

  const incidents = events.filter((e) => e.type === "INCIDENT");
  const traces = events.filter((e) => e.type === "AGENT_TRACE");

  async function injectAndTrigger(type: string) {
    setInjecting(true);
    try {
      await api.injectFault(type);
      await new Promise((r) => setTimeout(r, 1000));
      await api.triggerCheck();
    } finally {
      setInjecting(false);
    }
  }

  return (
    <div className="p-6 max-w-6xl mx-auto">
      <div className="flex items-center justify-between mb-6">
        <div>
          <h1 className="text-2xl font-bold">Live Feed</h1>
          <p className="text-sm text-zinc-500 mt-1">
            Real-time agent activity and incident detection
          </p>
        </div>
        <div className="flex gap-3">
          <div className="flex gap-4 text-center mr-6">
            <div>
              <div className="text-2xl font-mono font-bold text-red-400">
                {incidents.length}
              </div>
              <div className="text-xs text-zinc-500">Incidents</div>
            </div>
            <div>
              <div className="text-2xl font-mono font-bold text-purple-400">
                {traces.length}
              </div>
              <div className="text-xs text-zinc-500">Traces</div>
            </div>
          </div>
        </div>
      </div>

      <div className="flex gap-2 mb-6">
        <button
          onClick={() => injectAndTrigger("LATENCY_SPIKE")}
          disabled={injecting}
          className="px-3 py-1.5 text-xs bg-red-900/50 hover:bg-red-900 border border-red-800 rounded text-red-300 disabled:opacity-50 transition-colors"
        >
          Inject Latency Spike
        </button>
        <button
          onClick={() => injectAndTrigger("MEMORY_LEAK")}
          disabled={injecting}
          className="px-3 py-1.5 text-xs bg-yellow-900/50 hover:bg-yellow-900 border border-yellow-800 rounded text-yellow-300 disabled:opacity-50 transition-colors"
        >
          Inject Memory Leak
        </button>
        <button
          onClick={() => api.clearFaults()}
          className="px-3 py-1.5 text-xs bg-green-900/50 hover:bg-green-900 border border-green-800 rounded text-green-300 transition-colors"
        >
          Clear Faults
        </button>
        <button
          onClick={() => api.triggerCheck()}
          className="px-3 py-1.5 text-xs bg-blue-900/50 hover:bg-blue-900 border border-blue-800 rounded text-blue-300 transition-colors"
        >
          Trigger Check
        </button>
        <button
          onClick={clearEvents}
          className="px-3 py-1.5 text-xs bg-zinc-800 hover:bg-zinc-700 rounded text-zinc-400 ml-auto transition-colors"
        >
          Clear Feed
        </button>
      </div>

      <EventFeed events={events} />
    </div>
  );
}
