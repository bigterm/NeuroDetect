"use client";

import { useCallback, useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminPagination } from "@/components/admin/AdminPagination";
import {
  notificationApi,
  type NotificationItem,
  type NotificationPreferenceItem,
} from "@/lib/api/notification-client";

interface NotificationCenterViewProps {
  eyebrow: string;
  subtitle: string;
}

type TabKey = "all" | "unread" | "read" | "archived" | "preferences";

export function NotificationCenterView({ eyebrow, subtitle }: NotificationCenterViewProps) {
  const router = useRouter();
  const [tab, setTab] = useState<TabKey>("all");
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [prefs, setPrefs] = useState<NotificationPreferenceItem[]>([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [totalElements, setTotalElements] = useState(0);
  const [loading, setLoading] = useState(true);
  const [savingPrefs, setSavingPrefs] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      if (tab === "preferences") {
        const list = await notificationApi.getPreferences();
        setPrefs(list);
      } else {
        const res = await notificationApi.list(tab, page, 20);
        setItems(res.content);
        setTotalPages(res.totalPages);
        setTotalElements(res.totalElements);
        setUnreadCount(res.unreadCount);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Notifications are temporarily unavailable.");
    } finally {
      setLoading(false);
    }
  }, [tab, page]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  async function handleMarkRead(id: string) {
    try {
      await notificationApi.markRead(id);
      await loadData();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to mark notification read.");
    }
  }

  async function handleMarkAllRead() {
    try {
      await notificationApi.markAllRead();
      setNotice("All notifications marked as read.");
      await loadData();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to mark all as read.");
    }
  }

  async function handleArchive(id: string) {
    try {
      await notificationApi.archive(id);
      await loadData();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to archive notification.");
    }
  }

  async function handleTogglePreference(type: string) {
    const updated = prefs.map((p) =>
      p.notificationType === type && !p.mandatory ? { ...p, enabled: !p.enabled } : p,
    );
    setPrefs(updated);
    setSavingPrefs(true);
    try {
      const saved = await notificationApi.updatePreferences(updated);
      setPrefs(saved);
      setNotice("Notification preferences updated.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to save preferences.");
    } finally {
      setSavingPrefs(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow={eyebrow}
        title="NOTIFICATIONS"
        subtitle={subtitle}
        actions={
          unreadCount > 0 ? (
            <button
              type="button"
              onClick={handleMarkAllRead}
              className="admin-btn-secondary h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px]"
            >
              Mark All Read ({unreadCount})
            </button>
          ) : undefined
        }
      />

      <div className="p-4 sm:p-6 lg:p-8 space-y-5 max-w-[1280px] w-full mx-auto pb-20">
        {notice && <AdminAlert type="info" message={notice} />}
        {error && <AdminAlert type="error" message={error} />}

        <div className="flex items-center gap-1.5 border-b border-[var(--admin-border)] pb-2.5 overflow-x-auto">
          {(
            [
              { id: "all", label: "ALL" },
              { id: "unread", label: `UNREAD (${unreadCount})` },
              { id: "read", label: "READ" },
              { id: "archived", label: "ARCHIVED" },
              { id: "preferences", label: "PREFERENCES" },
            ] as Array<{ id: TabKey; label: string }>
          ).map((t) => (
            <button
              key={t.id}
              type="button"
              onClick={() => {
                setTab(t.id);
                setPage(0);
                setNotice(null);
              }}
              className={`h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px] border transition-colors whitespace-nowrap ${
                tab === t.id
                  ? "bg-[var(--admin-surface)] border-[var(--admin-border-strong)] text-[var(--admin-text-primary)]"
                  : "bg-transparent border-transparent text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
              }`}
            >
              {t.label}
            </button>
          ))}
        </div>

        {loading ? (
          <div className="p-10 text-center rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] text-xs font-mono text-[var(--admin-text-muted)] uppercase">
            Loading notifications…
          </div>
        ) : tab === "preferences" ? (
          <div className="rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] divide-y divide-[var(--admin-border-subtle)]">
            {prefs.map((pref) => (
              <div key={pref.notificationType} className="p-4 flex items-center justify-between gap-4">
                <div>
                  <div className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                    {pref.notificationType.replace(/_/g, " ")}
                  </div>
                  <div className="text-[11px] text-[var(--admin-text-secondary)] mt-0.5">
                    Channel: {pref.channel} {pref.mandatory ? "• Mandatory policy alert" : "• Optional in-app alert"}
                  </div>
                </div>
                <button
                  type="button"
                  disabled={pref.mandatory || savingPrefs}
                  onClick={() => handleTogglePreference(pref.notificationType)}
                  className={`h-8 px-3 text-xs font-mono font-bold uppercase rounded-[4px] border ${
                    pref.enabled
                      ? "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] border-[var(--admin-action-bg)]"
                      : "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-secondary)] border-[var(--admin-border)]"
                  } ${pref.mandatory ? "opacity-60 cursor-not-allowed" : ""}`}
                >
                  {pref.mandatory ? "MANDATORY" : pref.enabled ? "ENABLED" : "MUTED"}
                </button>
              </div>
            ))}
          </div>
        ) : items.length === 0 ? (
          <div className="p-12 text-center rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)]">
            <p className="font-mono text-xs font-bold uppercase text-[var(--admin-text-primary)]">
              No notifications in this view.
            </p>
            <p className="text-xs text-[var(--admin-text-secondary)] mt-1">
              Updates for assignments, screenings, reports, and care-team messages will appear here automatically.
            </p>
          </div>
        ) : (
          <div className="rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] overflow-hidden">
            <div className="divide-y divide-[var(--admin-border-subtle)]">
              {items.map((item) => (
                <div
                  key={item.id}
                  className={`p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3 ${
                    !item.read ? "bg-[var(--admin-surface-subtle)]/50" : ""
                  }`}
                >
                  <div className="space-y-1 min-w-0">
                    <div className="flex items-center gap-2 flex-wrap">
                      {!item.read && (
                        <span className="w-2 h-2 rounded-full bg-[var(--admin-text-primary)] shrink-0" />
                      )}
                      <span className="text-sm font-bold text-[var(--admin-text-primary)]">{item.title}</span>
                      <span className="px-2 py-0.5 rounded-[3px] text-[10px] font-mono font-bold uppercase border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[var(--admin-text-secondary)]">
                        {item.priority}
                      </span>
                      <span className="font-mono text-[10px] text-[var(--admin-text-muted)]">
                        {new Date(item.createdAt).toLocaleString()}
                      </span>
                    </div>
                    <p className="text-xs text-[var(--admin-text-secondary)]">{item.body}</p>
                  </div>

                  <div className="flex items-center gap-1.5 shrink-0">
                    {item.actionPath && item.actionPath.startsWith("/") && (
                      <button
                        type="button"
                        onClick={async () => {
                          if (!item.read) await handleMarkRead(item.id);
                          router.push(item.actionPath!);
                        }}
                        className="admin-btn-primary h-7 px-2.5 text-[11px] font-bold uppercase rounded-[3px]"
                      >
                        Open
                      </button>
                    )}
                    {!item.read && (
                      <button
                        type="button"
                        onClick={() => handleMarkRead(item.id)}
                        className="admin-btn-secondary h-7 px-2.5 text-[11px] font-bold uppercase rounded-[3px]"
                      >
                        Mark Read
                      </button>
                    )}
                    {!item.archived && (
                      <button
                        type="button"
                        onClick={() => handleArchive(item.id)}
                        className="admin-btn-secondary h-7 px-2.5 text-[11px] font-bold uppercase rounded-[3px] text-[var(--admin-text-muted)]"
                      >
                        Archive
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>

            {totalPages > 1 && (
              <div className="p-3 border-t border-[var(--admin-border)]">
                <AdminPagination
                  page={page}
                  totalPages={totalPages}
                  totalElements={totalElements}
                  size={20}
                  onPageChange={setPage}
                />
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
