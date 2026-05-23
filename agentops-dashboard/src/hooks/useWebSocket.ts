"use client";

import { useEffect, useRef, useState, useCallback } from "react";
import { Client } from "@stomp/stompjs";
import type { DashboardEvent } from "@/lib/types";

const WS_URL = process.env.NEXT_PUBLIC_WS_URL || "http://localhost:8080/ws";

export function useWebSocket() {
  const [events, setEvents] = useState<DashboardEvent[]>([]);
  const [connected, setConnected] = useState(false);
  const clientRef = useRef<Client | null>(null);
  const mountedRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;

    let SockJS: typeof import("sockjs-client").default;
    try {
      // eslint-disable-next-line @typescript-eslint/no-require-imports
      SockJS = require("sockjs-client");
    } catch {
      console.warn("sockjs-client not available");
      return;
    }

    const client = new Client({
      brokerURL: undefined,
      webSocketFactory: () => new SockJS(WS_URL),
      reconnectDelay: 5000,
      onConnect: () => {
        if (!mountedRef.current) return;
        setConnected(true);

        const addEvent = (message: { body: string }) => {
          if (!mountedRef.current) return;
          try {
            const event = JSON.parse(message.body) as DashboardEvent;
            setEvents((prev) => [event, ...prev].slice(0, 200));
          } catch (e) {
            console.warn("Failed to parse event:", e);
          }
        };

        client.subscribe("/topic/events", addEvent);
        client.subscribe("/topic/heartbeat", addEvent);
        client.subscribe("/topic/traces", addEvent);
      },
      onDisconnect: () => {
        if (mountedRef.current) setConnected(false);
      },
      onStompError: (frame) => {
        console.error("STOMP error:", frame.headers["message"]);
      },
    });

    client.activate();
    clientRef.current = client;

    return () => {
      mountedRef.current = false;
      client.deactivate();
    };
  }, []);

  const clearEvents = useCallback(() => setEvents([]), []);

  return { events, connected, clearEvents };
}
