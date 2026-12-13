"use client";

import { useEffect, useState, type ReactNode } from "react";
import { MenuIcon } from "./admin-icons";
import { NotificationBell } from "@/components/notifications/NotificationBell";

interface AdminHeaderProps {
  eyebrow?: string;
  title: string;
  subtitle?: string;
  actions?: ReactNode;
  onOpenSidebar?: () => void;
}

interface HealthSummary {
  status: "OPERATIONAL" | "DEGRADED" | "CRITICAL";
  onlineCount: number;
  servicesCount: number;
}

export function AdminHeader({
  eyebrow = "COMMAND CENTER // LIVE",
  title,
  subtitle,
  actions,
  onOpenSidebar,
}: AdminHeaderProps) {
  const [health, setHealth] = useState<HealthSummary | null>(null);

  useEffect(() => {
    fetch("/api/admin/health")
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (data && data.status) {
          setHealth({
            status: data.status,
            onlineCount: data.onlineCount,
            servicesCount: data.servicesCount,
          });
        }
      })
      .catch(() => {
        // Quiet fallback — health endpoint not reachable
      });
  }, []);

  return (
    <header className="admin-header">
      <div className="flex flex-col gap-0.5 min-w-0">
        <div className="flex items-center gap-2.5 flex-wrap">
          {onOpenSidebar && (
            <button
              type="button"
              onClick={onOpenSidebar}
              className="p-1 text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)] lg:hidden"
              aria-label="Open navigation menu"
            >
              <MenuIcon className="w-4 h-4" />
            </button>
          )}

          <div className="admin-eyebrow">
            <span className="inline-block w-1.5 h-1.5 border border-current" aria-hidden="true" />
            <span>{eyebrow}</span>
          </div>

          {health && (
            <div className="admin-status-indicator" role="status" aria-live="polite">
              <span
                className="admin-status-dot"
                style={{
                  backgroundColor:
                    health.status === "OPERATIONAL"
                      ? "var(--admin-status-green)"
                      : health.status === "DEGRADED"
                      ? "var(--admin-status-amber)"
                      : "var(--admin-status-red)",
                  boxShadow:
                    health.status === "OPERATIONAL"
                      ? "0 0 5px var(--admin-status-green)"
                      : health.status === "DEGRADED"
                      ? "0 0 5px var(--admin-status-amber)"
                      : "0 0 5px var(--admin-status-red)",
                }}
              />
              <span>
                {health.status === "OPERATIONAL"
                  ? "OPERATIONAL"
                  : health.status === "DEGRADED"
                  ? "DEGRADED"
                  : "ATTENTION"}
              </span>
            </div>
          )}
        </div>

        <h1 className="admin-page-title">{title}</h1>

        {subtitle && <p className="admin-page-sub truncate">{subtitle}</p>}
      </div>

      <div className="flex items-center gap-2 flex-wrap flex-shrink-0">
        {actions}
        <NotificationBell />
      </div>
    </header>
  );
}

