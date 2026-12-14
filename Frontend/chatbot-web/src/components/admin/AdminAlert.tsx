"use client";

import Link from "next/link";
import { AlertCircleIcon } from "@/components/admin/admin-icons";

interface AdminAlertProps {
  error?: string | null;
  message?: string | null;
  type?: "error" | "warning" | "info";
  onRetry?: () => void;
  className?: string;
}

export function AdminAlert({
  error,
  message,
  type = "error",
  onRetry,
  className = "",
}: AdminAlertProps) {
  const pathname = typeof window !== "undefined" ? window.location.pathname : "/admin/dashboard";
  const returnTo = encodeURIComponent(pathname && pathname.startsWith("/") ? pathname : "/admin/dashboard");
  const content = error || message;
  if (!content) return null;

  const is401 =
    content.includes("401") ||
    content.toLowerCase().includes("unauthorized") ||
    content.toLowerCase().includes("unauthenticated") ||
    content.toLowerCase().includes("sign in") ||
    content.toLowerCase().includes("session inactive") ||
    content.toLowerCase().includes("session has expired");

  const is403 = content.includes("403") || content.toLowerCase().includes("forbidden");
  const isAuthServiceUnavailable =
    content.toLowerCase().includes("authentication service is unavailable") ||
    content.includes("AUTH_SERVICE_UNAVAILABLE");

  return (
    <div
      role="alert"
      className={`flex items-center justify-between gap-3 px-3 py-2 rounded border text-xs font-mono transition-colors ${
        is401 || is403
          ? "border-amber-500/30 bg-amber-500/10 text-amber-500 dark:border-amber-400/30 dark:bg-amber-400/10 dark:text-amber-400"
          : type === "error"
          ? "border-red-500/30 bg-red-500/10 text-red-500 dark:border-red-400/30 dark:bg-red-400/10 dark:text-red-400"
          : "border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[var(--admin-text-secondary)]"
      } ${className}`}
    >
      <div className="flex items-center gap-2 truncate">
        <AlertCircleIcon className="w-3.5 h-3.5 flex-shrink-0" />
        <span className="truncate">
          {is401 ? (
            <>
              <strong className="font-bold">SESSION INACTIVE (401)</strong> &mdash; Re-authentication required for administrative access.
            </>
          ) : is403 ? (
            <>
              <strong className="font-bold">ACCESS RESTRICTED (403)</strong> &mdash; Administrator role required for this ledger.
            </>
          ) : isAuthServiceUnavailable ? (
            <>
              <strong className="font-bold">AUTH SERVICE UNAVAILABLE (503)</strong> &mdash; Authentication service connection failed.
            </>
          ) : (
            content
          )}
        </span>
      </div>

      <div className="flex items-center gap-2 flex-shrink-0">
        {is401 ? (
          <Link
            href={`/login?returnTo=${returnTo}`}
            className="px-2 py-0.5 rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] text-[10px] font-bold uppercase tracking-wider hover:opacity-90 transition-opacity"
          >
            Sign In &rarr;
          </Link>
        ) : (
          <>
            {onRetry && (
              <button
                type="button"
                onClick={onRetry}
                className="underline hover:opacity-80 text-[11px] font-bold uppercase cursor-pointer"
              >
                Retry
              </button>
            )}
            {isAuthServiceUnavailable && (
              <Link
                href={`/login?returnTo=${returnTo}`}
                className="px-2 py-0.5 rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] text-[10px] font-bold uppercase tracking-wider hover:opacity-90 transition-opacity"
              >
                Sign In &rarr;
              </Link>
            )}
          </>
        )}
      </div>
    </div>
  );
}
