"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const links = [
  { href: "/", label: "Live Feed", icon: "⚡" },
  { href: "/incidents", label: "Incidents", icon: "🔴" },
  { href: "/approvals", label: "Approvals", icon: "✅" },
  { href: "/eval", label: "Evaluation", icon: "📊" },
];

export function Nav({ connected }: { connected: boolean }) {
  const pathname = usePathname();

  return (
    <nav className="flex items-center gap-1 px-4 py-2 bg-[#18181b] border-b border-[#27272a]">
      <div className="flex items-center gap-2 mr-6">
        <span
          className={`w-2.5 h-2.5 rounded-full ${connected ? "bg-green-400 animate-pulse" : "bg-red-500"}`}
        />
        <span className="font-bold text-sm tracking-tight">AgentOps</span>
      </div>

      {links.map((link) => {
        const active = pathname === link.href;
        return (
          <Link
            key={link.href}
            href={link.href}
            className={`px-3 py-1.5 rounded text-sm transition-colors ${
              active
                ? "bg-white/10 text-white font-medium"
                : "text-zinc-400 hover:text-white hover:bg-white/5"
            }`}
          >
            <span className="mr-1.5">{link.icon}</span>
            {link.label}
          </Link>
        );
      })}

      <div className="ml-auto text-xs text-zinc-500">
        {connected ? "Connected" : "Disconnected"}
      </div>
    </nav>
  );
}
