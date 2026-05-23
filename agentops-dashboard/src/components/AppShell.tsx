"use client";

import { createContext, useContext } from "react";
import { useWebSocket } from "@/hooks/useWebSocket";
import { Nav } from "@/components/Nav";
import type { DashboardEvent } from "@/lib/types";

interface AppContextValue {
  events: DashboardEvent[];
  connected: boolean;
  clearEvents: () => void;
}

const AppContext = createContext<AppContextValue>({
  events: [],
  connected: false,
  clearEvents: () => {},
});

export const useApp = () => useContext(AppContext);

export function AppShell({ children }: { children: React.ReactNode }) {
  const ws = useWebSocket();

  return (
    <AppContext.Provider value={ws}>
      <Nav connected={ws.connected} />
      <main className="flex-1 overflow-auto">{children}</main>
    </AppContext.Provider>
  );
}
