"use client";

import { useEffect, useRef, useState } from "react";
import Link from "next/link";
import { notificationApi, type NotificationItem } from "@/lib/api/notification-client";

function formatShortTime(iso: string): string {
  try {
    const diffMs = Date.now() - new Date(iso).getTime();
    const mins = Math.floor(diffMs / 60_000);
    if (mins < 1) return "Just now";
    if (mins < 60) return `${mins}m ago`;
    const hrs = Math.floor(mins / 60);
    if (hrs < 24) return `${hrs}h ago`;
    return `${Math.floor(hrs / 24)}d ago`;
  } catch {
    return "";
  }
}

export function NotificationBell() {
  const [open, setOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [loading, setLoading] = useState(false);
  const [notificationsPageHref, setNotificationsPageHref] = useState("/admin/notifications");
  const containerRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (typeof window !== "undefined") {
      const p = window.location.pathname;
      if (p.startsWith("/doctor")) setNotificationsPageHref("/doctor/notifications");
      else if (p.startsWith("/parent")) setNotificationsPageHref("/parent/notifications");
      else setNotificationsPageHref("/admin/notifications");
    }
  }, []);

  useEffect(() => {
    let active = true;
    let pollId: ReturnType<typeof setInterval> | null = null;
    let eventSource: EventSource | null = null;

    const loadUnread = () => {
      notificationApi
        .unreadCount()
        .then((count) => {
          if (active) setUnreadCount(count);
        })
        .catch(() => {
          // Non-blocking fallback when notification-service is offline
        });
    };

    loadUnread();

    if (typeof EventSource !== "undefined") {
      try {
        eventSource = new EventSource("/api/notifications/stream");
        eventSource.addEventListener("connected", (evt) => {
          try {
            const data = JSON.parse((evt as MessageEvent).data) as { unreadCount?: number };
            if (active && typeof data.unreadCount === "number") setUnreadCount(data.unreadCount);
          } catch {
            // ignore
          }
        });
        eventSource.addEventListener("notification", (evt) => {
          try {
            const data = JSON.parse((evt as MessageEvent).data) as {
              notification?: NotificationItem;
              unreadCount?: number;
            };
            if (!active) return;
            if (typeof data.unreadCount === "number") setUnreadCount(data.unreadCount);
            if (data.notification) {
              setItems((prev) => [data.notification!, ...prev.filter((i) => i.id !== data.notification!.id)].slice(0, 8));
            }
          } catch {
            // ignore
          }
        });
        eventSource.addEventListener("unread-count", (evt) => {
          try {
            const data = JSON.parse((evt as MessageEvent).data) as { unreadCount?: number };
            if (active && typeof data.unreadCount === "number") setUnreadCount(data.unreadCount);
          } catch {
            // ignore
          }
        });
        eventSource.onerror = () => {
          eventSource?.close();
          eventSource = null;
        };
      } catch {
        // Fallback to polling
      }
    }

    pollId = setInterval(loadUnread, 30_000);

    return () => {
      active = false;
      if (pollId) clearInterval(pollId);
      eventSource?.close();
    };
  }, []);

  useEffect(() => {
    function handleOutsideClick(e: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(e.target as Node)) {
        setOpen(false);
      }
    }
    if (open) {
      document.addEventListener("mousedown", handleOutsideClick);
    }
    return () => document.removeEventListener("mousedown", handleOutsideClick);
  }, [open]);

  async function toggleOpen() {
    const next = !open;
    setOpen(next);
    if (next) {
      setLoading(true);
      try {
        const res = await notificationApi.list("all", 0, 8);
        setItems(res.content);
        setUnreadCount(res.unreadCount);
      } catch {
        // Keep existing state quietly
      } finally {
        setLoading(false);
      }
    }
  }

  async function handleOpenItem(item: NotificationItem) {
    if (!item.read) {
      try {
        await notificationApi.markRead(item.id);
        setItems((prev) => prev.map((i) => (i.id === item.id ? { ...i, read: true } : i)));
        setUnreadCount((c) => Math.max(0, c - 1));
      } catch {
        // ignore
      }
    }
    setOpen(false);
    if (item.actionPath && item.actionPath.startsWith("/") && typeof window !== "undefined") {
      window.location.assign(item.actionPath);
    }
  }

  async function handleMarkAllRead() {
    try {
      await notificationApi.markAllRead();
      setItems((prev) => prev.map((i) => ({ ...i, read: true })));
      setUnreadCount(0);
    } catch {
      // ignore
    }
  }

  return (
    <div ref={containerRef} className="relative">
      <button
        type="button"
        onClick={toggleOpen}
        aria-label="Notifications"
        aria-expanded={open}
        className="relative h-[34px] px-2.5 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-border-strong)] text-[var(--admin-text-primary)] inline-flex items-center gap-1.5 transition-colors"
      >
        <svg className="w-4 h-4" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
          <path d="M13.73 21a2 2 0 0 1-3.46 0" />
        </svg>
        {unreadCount > 0 && (
          <span className="px-1.5 py-0.2 rounded-[3px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] font-mono text-[10px] font-bold leading-tight">
            {unreadCount > 99 ? "99+" : unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div
          role="dialog"
          aria-label="Recent notifications"
          className="absolute right-0 mt-2 w-80 sm:w-96 rounded-[4px] border border-[var(--admin-border-strong)] bg-[var(--admin-surface)] shadow-lg z-50 overflow-hidden"
        >
          <div className="px-3.5 py-2.5 border-b border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] flex items-center justify-between">
            <span className="font-mono text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
              Notifications {unreadCount > 0 ? `(${unreadCount})` : ""}
            </span>
            {unreadCount > 0 && (
              <button
                type="button"
                onClick={handleMarkAllRead}
                className="font-mono text-[10px] font-bold uppercase text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
              >
                Mark all read
              </button>
            )}
          </div>

          <div className="max-h-80 overflow-y-auto divide-y divide-[var(--admin-border-subtle)]">
            {loading ? (
              <div className="p-6 text-center text-xs font-mono text-[var(--admin-text-muted)]">
                Loading notifications…
              </div>
            ) : items.length === 0 ? (
              <div className="p-6 text-center text-xs text-[var(--admin-text-secondary)]">
                No notifications yet.
              </div>
            ) : (
              items.map((item) => (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => handleOpenItem(item)}
                  className={`w-full text-left px-3.5 py-2.5 hover:bg-[var(--admin-surface-hover)] transition-colors flex items-start gap-2.5 ${
                    !item.read ? "bg-[var(--admin-surface-subtle)]/60" : ""
                  }`}
                >
                  <span
                    className={`mt-1.5 w-2 h-2 rounded-full shrink-0 ${
                      !item.read ? "bg-[var(--admin-text-primary)]" : "bg-transparent border border-[var(--admin-border)]"
                    }`}
                    aria-hidden="true"
                  />
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center justify-between gap-2">
                      <p className="text-xs font-bold text-[var(--admin-text-primary)] truncate">
                        {item.title}
                      </p>
                      <span className="font-mono text-[10px] text-[var(--admin-text-muted)] shrink-0">
                        {formatShortTime(item.createdAt)}
                      </span>
                    </div>
                    <p className="mt-0.5 text-[11px] text-[var(--admin-text-secondary)] line-clamp-2">
                      {item.body}
                    </p>
                  </div>
                </button>
              ))
            )}
          </div>

          <div className="px-3.5 py-2 border-t border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-center">
            <Link
              href={notificationsPageHref}
              onClick={() => setOpen(false)}
              className="font-mono text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-primary)] hover:underline"
            >
              View All Notifications →
            </Link>
          </div>
        </div>
      )}
    </div>
  );
}
