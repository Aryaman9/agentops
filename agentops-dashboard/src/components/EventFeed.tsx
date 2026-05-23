"use client";

import type { DashboardEvent, IncidentEvent } from "@/lib/types";

function severityColor(severity: string) {
  switch (severity) {
    case "CRITICAL":
      return "bg-red-600";
    case "HIGH":
      return "bg-red-500";
    case "MEDIUM":
      return "bg-yellow-500";
    case "LOW":
      return "bg-blue-500";
    default:
      return "bg-gray-500";
  }
}

function EventCard({ event }: { event: DashboardEvent }) {
  if (event.type === "HEARTBEAT") {
    return (
      <div className="border border-green-800 rounded-lg p-3 bg-green-950/30">
        <div className="flex items-center gap-2">
          <span className="w-2 h-2 rounded-full bg-green-400 animate-pulse" />
          <span className="text-green-400 text-sm font-mono">HEARTBEAT</span>
          <span className="text-gray-500 text-xs ml-auto">
            {new Date(event.timestamp).toLocaleTimeString()}
          </span>
        </div>
        <div className="mt-1 text-xs text-gray-400 font-mono">
          {Object.entries(event.metrics)
            .slice(0, 4)
            .map(([k, v]) => `${k}: ${typeof v === "number" ? v.toFixed(1) : v}`)
            .join(" | ")}
        </div>
      </div>
    );
  }

  if (event.type === "INCIDENT") {
    const inc = (event as IncidentEvent).incident;
    const cost = (event as IncidentEvent).totalCost;
    return (
      <div className="border border-red-800 rounded-lg p-4 bg-red-950/30">
        <div className="flex items-center gap-2">
          <span className={`px-2 py-0.5 rounded text-xs font-bold text-white ${severityColor(inc.severity)}`}>
            {inc.severity}
          </span>
          <span className="text-red-300 font-semibold">{inc.detectedFaultType}</span>
          <span className="text-gray-500 text-xs ml-auto">
            {new Date(event.timestamp).toLocaleTimeString()}
          </span>
        </div>
        <p className="mt-2 text-sm text-gray-300">{inc.description}</p>
        <div className="mt-2 flex gap-4 text-xs text-gray-500">
          <span>Confidence: {(inc.confidence * 100).toFixed(0)}%</span>
          <span>Cost: ${cost.toFixed(4)}</span>
          <span>State: {inc.state}</span>
        </div>
      </div>
    );
  }

  if (event.type === "AGENT_TRACE") {
    return (
      <div className="border border-purple-800 rounded-lg p-3 bg-purple-950/30">
        <div className="flex items-center gap-2">
          <span className="text-purple-400 text-sm font-mono">{event.agent}</span>
          <span className="text-gray-500 text-xs">{event.action}</span>
          <span className="text-gray-500 text-xs ml-auto">
            {new Date(event.timestamp).toLocaleTimeString()}
          </span>
        </div>
        <p className="mt-1 text-xs text-gray-400">{event.detail}</p>
      </div>
    );
  }

  return null;
}

export function EventFeed({ events }: { events: DashboardEvent[] }) {
  if (events.length === 0) {
    return (
      <div className="text-center text-gray-500 py-12">
        <p className="text-lg">No events yet</p>
        <p className="text-sm mt-1">Waiting for agent activity...</p>
      </div>
    );
  }

  return (
    <div className="space-y-3">
      {events.map((event, i) => (
        <EventCard key={`${event.timestamp}-${i}`} event={event} />
      ))}
    </div>
  );
}
