"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { messagingApi, type MessageItem, type ThreadSummary } from "@/lib/api/messaging-client";

interface CaseOption {
  id: string;
  caseReference: string;
  childDisplayName?: string | null;
  assignedDoctorName?: string | null;
  status: string;
}

interface MessagingWorkspaceProps {
  role: "DOCTOR" | "PARENT";
}

export function MessagingWorkspace({ role }: MessagingWorkspaceProps) {
  const searchParams = useSearchParams();
  const initialThreadId = searchParams.get("threadId");
  const initialCaseId = searchParams.get("caseId");
  const caseDeepLinkHandledRef = useRef(false);

  const [threads, setThreads] = useState<ThreadSummary[]>([]);
  const [selectedThreadId, setSelectedThreadId] = useState<string | null>(initialThreadId);
  const [messages, setMessages] = useState<MessageItem[]>([]);
  const [search, setSearch] = useState("");
  const [composer, setComposer] = useState("");
  const [sending, setSending] = useState(false);
  const [failedClientId, setFailedClientId] = useState<string | null>(null);
  const [loadingThreads, setLoadingThreads] = useState(true);
  const [loadingMessages, setLoadingMessages] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [showNewModal, setShowNewModal] = useState(false);
  const [cases, setCases] = useState<CaseOption[]>([]);
  const [selectedCaseId, setSelectedCaseId] = useState("");
  const [creatingThread, setCreatingThread] = useState(false);

  const bottomRef = useRef<HTMLDivElement>(null);

  const selectedThread = threads.find((t) => t.id === selectedThreadId) ?? null;

  const loadThreads = useCallback(async () => {
    try {
      const res = await messagingApi.listThreads(0, 50);
      let threadList = res.content;

      if (initialCaseId && !caseDeepLinkHandledRef.current) {
        caseDeepLinkHandledRef.current = true;
        const matched = threadList.find((t) => t.caseId === initialCaseId);
        if (matched) {
          setThreads(threadList);
          setSelectedThreadId(matched.id);
          return;
        }
        try {
          const created = await messagingApi.createOrFindThread({ caseId: initialCaseId });
          threadList = [created, ...threadList.filter((t) => t.id !== created.id)];
          setThreads(threadList);
          setSelectedThreadId(created.id);
          return;
        } catch {
          // Fall back to standard thread list if thread cannot be created yet
        }
      }

      setThreads(threadList);
      setSelectedThreadId((prev) => {
        if (prev && threadList.some((t) => t.id === prev)) return prev;
        return threadList[0]?.id ?? null;
      });
    } catch (err) {
      setError(err instanceof Error ? err.message : "Messaging is temporarily unavailable.");
    } finally {
      setLoadingThreads(false);
    }
  }, [initialCaseId]);

  const loadMessages = useCallback(async (threadId: string) => {
    setLoadingMessages(true);
    setError(null);
    try {
      const res = await messagingApi.listMessages(threadId, 0, 100);
      setMessages(res.content);
      const last = res.content.at(-1);
      if (last) {
        await messagingApi.markRead(threadId, last.id).catch(() => {});
        setThreads((prev) => prev.map((t) => (t.id === threadId ? { ...t, unreadCount: 0 } : t)));
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Could not load messages.");
    } finally {
      setLoadingMessages(false);
    }
  }, []);

  useEffect(() => {
    loadThreads();
  }, [loadThreads]);

  useEffect(() => {
    if (selectedThreadId) {
      loadMessages(selectedThreadId);
    } else {
      setMessages([]);
    }
  }, [selectedThreadId, loadMessages]);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages.length]);

  // Live SSE updates with automatic 15s polling fallback when SSE disconnects
  useEffect(() => {
    let es: EventSource | null = null;
    let pollTimer: number | null = null;

    const startPollingFallback = () => {
      if (pollTimer !== null || typeof window === "undefined") return;
      pollTimer = window.setInterval(() => {
        loadThreads();
        if (selectedThreadId) {
          loadMessages(selectedThreadId);
        }
      }, 15_000);
    };

    if (typeof EventSource === "undefined") {
      startPollingFallback();
      return () => {
        if (pollTimer !== null) window.clearInterval(pollTimer);
      };
    }

    try {
      es = new EventSource("/api/messaging/stream");
      es.addEventListener("message", (evt) => {
        try {
          const incoming = JSON.parse((evt as MessageEvent).data) as MessageItem;
          setMessages((prev) =>
            incoming.threadId === selectedThreadId && !prev.some((m) => m.id === incoming.id)
              ? [...prev, incoming]
              : prev,
          );
          loadThreads();
        } catch {
          // ignore
        }
      });
      es.onerror = () => {
        es?.close();
        es = null;
        startPollingFallback();
      };
    } catch {
      startPollingFallback();
    }

    return () => {
      es?.close();
      if (pollTimer !== null) window.clearInterval(pollTimer);
    };
  }, [selectedThreadId, loadThreads, loadMessages]);

  async function openNewThreadModal() {
    setShowNewModal(true);
    try {
      const endpoint = role === "DOCTOR" ? "/api/cases/assigned" : "/api/cases/my";
      const res = await fetch(endpoint, { cache: "no-store" });
      if (res.ok) {
        const raw = (await res.json()) as CaseOption[];
        const list = Array.isArray(raw) ? raw : [];
        const eligible =
          role === "PARENT"
            ? list.filter(
                (c) =>
                  Boolean(c.assignedDoctorName) ||
                  (c.status !== "SUBMITTED" && c.status !== "AWAITING_ASSIGNMENT"),
              )
            : list;
        setCases(eligible);
        setSelectedCaseId(eligible.length > 0 ? eligible[0].id : "");
      }
    } catch {
      setCases([]);
      setSelectedCaseId("");
    }
  }

  async function handleCreateThread(e: React.FormEvent) {
    e.preventDefault();
    if (!selectedCaseId) return;
    setCreatingThread(true);
    setError(null);
    try {
      const thread = await messagingApi.createOrFindThread({ caseId: selectedCaseId });
      setShowNewModal(false);
      await loadThreads();
      setSelectedThreadId(thread.id);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to start conversation for this case.");
    } finally {
      setCreatingThread(false);
    }
  }

  async function handleSend(e?: React.FormEvent) {
    if (e) e.preventDefault();
    if (!selectedThread || !composer.trim() || sending) return;
    if (selectedThread.status !== "ACTIVE") {
      setError("This thread is read-only and cannot receive new messages.");
      return;
    }

    const clientId = failedClientId ?? crypto.randomUUID();
    setSending(true);
    setError(null);
    try {
      const sent = await messagingApi.sendMessage(selectedThread.id, composer.trim(), clientId);
      setMessages((prev) => (prev.some((m) => m.id === sent.id) ? prev : [...prev, sent]));
      setComposer("");
      setFailedClientId(null);
      loadThreads();
    } catch (err) {
      setFailedClientId(clientId);
      setError(err instanceof Error ? err.message : "Message could not be sent. Retry to send safely.");
    } finally {
      setSending(false);
    }
  }

  async function handleToggleClose() {
    if (!selectedThread || role !== "DOCTOR") return;
    try {
      if (selectedThread.status === "ACTIVE") {
        await messagingApi.closeThread(selectedThread.id, "Closed by assigned doctor");
      } else {
        await messagingApi.reopenThread(selectedThread.id);
      }
      await loadThreads();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to update thread status.");
    }
  }

  const filteredThreads = threads.filter((t) => {
    if (!search.trim()) return true;
    const q = search.toLowerCase();
    return (
      (t.caseReference ?? "").toLowerCase().includes(q) ||
      (t.lastMessagePreview ?? "").toLowerCase().includes(q) ||
      t.participants.some((p) => (p.displayName ?? "").toLowerCase().includes(q))
    );
  });

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow={role === "DOCTOR" ? "CLINICAL WORKSPACE // CARE TEAM MESSAGING" : "PATIENT WORKSPACE // CARE TEAM MESSAGING"}
        title="MESSAGES"
        subtitle={
          role === "DOCTOR"
            ? "Secure case-linked messaging with authorized caregivers."
            : "Routine messaging with your assigned clinician. For medical emergencies, contact emergency services."
        }
        actions={
          <button
            type="button"
            onClick={openNewThreadModal}
            className="admin-btn-primary h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px]"
          >
            + Start Conversation
          </button>
        }
      />

      <div className="p-4 sm:p-6 lg:p-8 flex-1 flex flex-col gap-4 max-w-[1600px] w-full mx-auto min-h-0">
        {error && <AdminAlert type="error" message={error} />}

        <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 flex-1 min-h-[540px]">
          {/* LEFT PANEL: THREAD LIST */}
          <div className="lg:col-span-4 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] flex flex-col overflow-hidden">
            <div className="p-3 border-b border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
              <input
                type="search"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search by case ID or name…"
                className="admin-input h-[36px] w-full text-xs px-3"
              />
            </div>

            <div className="flex-1 overflow-y-auto divide-y divide-[var(--admin-border-subtle)] max-h-[560px]">
              {loadingThreads ? (
                <div className="p-6 text-center text-xs font-mono text-[var(--admin-text-muted)] uppercase">
                  Loading conversations…
                </div>
              ) : filteredThreads.length === 0 ? (
                <div className="p-6 text-center space-y-2">
                  <p className="font-mono text-xs font-bold uppercase text-[var(--admin-text-primary)]">
                    No conversations yet.
                  </p>
                  <p className="text-xs text-[var(--admin-text-secondary)]">
                    Start a case-linked conversation with your {role === "DOCTOR" ? "assigned caregiver" : "assigned doctor"}.
                  </p>
                </div>
              ) : (
                filteredThreads.map((t) => {
                  const counterpart = t.participants.find(
                    (p) => p.role !== (role === "PARENT" ? "CAREGIVER" : "DOCTOR"),
                  );
                  const active = t.id === selectedThreadId;
                  return (
                    <button
                      key={t.id}
                      type="button"
                      onClick={() => setSelectedThreadId(t.id)}
                      className={`w-full text-left p-3.5 transition-colors hover:bg-[var(--admin-surface-hover)] ${
                        active ? "bg-[var(--admin-surface-subtle)] border-l-2 border-l-[var(--admin-text-primary)]" : ""
                      }`}
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                          {t.caseReference || `CASE-${t.caseId.slice(0, 8)}`}
                        </span>
                        <div className="flex items-center gap-1.5">
                          {t.unreadCount > 0 && (
                            <span className="px-1.5 py-0.5 rounded-[3px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] font-mono text-[10px] font-bold">
                              {t.unreadCount}
                            </span>
                          )}
                          <span className="font-mono text-[10px] uppercase text-[var(--admin-text-muted)]">
                            {t.status}
                          </span>
                        </div>
                      </div>
                      <div className="text-xs font-semibold text-[var(--admin-text-secondary)] mt-0.5 truncate">
                        {counterpart?.displayName || (role === "DOCTOR" ? "Authorized Caregiver" : "Assigned Doctor")}
                      </div>
                      <p className="text-[11px] text-[var(--admin-text-muted)] mt-1 truncate">
                        {t.lastMessagePreview || "No messages yet"}
                      </p>
                    </button>
                  );
                })
              )}
            </div>
          </div>

          {/* RIGHT PANEL: ACTIVE CONVERSATION */}
          <div className="lg:col-span-8 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] flex flex-col overflow-hidden">
            {!selectedThread ? (
              <div className="flex-1 flex items-center justify-center p-10 text-center">
                <div className="space-y-2 max-w-sm">
                  <p className="font-mono text-xs font-bold uppercase text-[var(--admin-text-primary)]">
                    Select a conversation
                  </p>
                  <p className="text-xs text-[var(--admin-text-secondary)]">
                    Choose a case thread from the inbox or start a new conversation for an active case.
                  </p>
                </div>
              </div>
            ) : (
              <>
                <div className="px-4 py-3 border-b border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] flex items-center justify-between gap-3 flex-wrap">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                        {selectedThread.caseReference || `CASE-${selectedThread.caseId.slice(0, 8)}`}
                      </span>
                      <span className="px-2 py-0.5 rounded-[3px] text-[10px] font-mono font-bold uppercase border border-[var(--admin-border)] bg-[var(--admin-surface)] text-[var(--admin-text-secondary)]">
                        {selectedThread.status}
                      </span>
                    </div>
                    <p className="text-[11px] text-[var(--admin-text-secondary)] mt-0.5">
                      {role === "PARENT"
                        ? "Routine care-team messaging • Not for emergency clinical assistance"
                        : "Audited clinical communication thread"}
                    </p>
                  </div>

                  <div className="flex items-center gap-2">
                    <Link
                      href={role === "DOCTOR" ? "/doctor/reviews" : `/parent/cases/${selectedThread.caseId}`}
                      className="admin-btn-secondary h-7 px-2.5 text-[11px] font-bold uppercase rounded-[3px] inline-flex items-center"
                    >
                      Open Case
                    </Link>
                    {role === "DOCTOR" && (
                      <button
                        type="button"
                        onClick={handleToggleClose}
                        className="admin-btn-secondary h-7 px-2.5 text-[11px] font-bold uppercase rounded-[3px]"
                      >
                        {selectedThread.status === "ACTIVE" ? "Close Thread" : "Reopen"}
                      </button>
                    )}
                  </div>
                </div>

                <div className="flex-1 overflow-y-auto p-4 space-y-3 bg-[var(--admin-surface-subtle)]/40 max-h-[430px]">
                  {loadingMessages ? (
                    <div className="p-6 text-center text-xs font-mono text-[var(--admin-text-muted)] uppercase">
                      Loading messages…
                    </div>
                  ) : messages.length === 0 ? (
                    <div className="p-6 text-center text-xs text-[var(--admin-text-secondary)]">
                      No messages in this thread yet. Write a message below to begin.
                    </div>
                  ) : (
                    messages.map((m) => {
                      const isMine =
                        (role === "DOCTOR" && m.senderRole === "DOCTOR") ||
                        (role === "PARENT" && m.senderRole === "CAREGIVER");
                      return (
                        <div key={m.id} className={`flex ${isMine ? "justify-end" : "justify-start"}`}>
                          <div
                            className={`max-w-[80%] rounded-[4px] px-3.5 py-2.5 text-xs sm:text-sm leading-relaxed border ${
                              isMine
                                ? "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] border-[var(--admin-action-bg)]"
                                : "bg-[var(--admin-surface)] text-[var(--admin-text-primary)] border-[var(--admin-border)]"
                            }`}
                          >
                            <div className="font-mono text-[10px] uppercase opacity-75 mb-1">
                              {m.senderRole} &bull; {new Date(m.createdAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
                            </div>
                            <p className="whitespace-pre-wrap break-words">{m.body}</p>
                          </div>
                        </div>
                      );
                    })
                  )}
                  <div ref={bottomRef} />
                </div>

                <form onSubmit={handleSend} className="p-3 border-t border-[var(--admin-border)] bg-[var(--admin-surface)] space-y-2">
                  {selectedThread.status !== "ACTIVE" ? (
                    <div className="text-xs font-mono text-[var(--admin-text-muted)] text-center py-2">
                      This conversation is closed and read-only.
                    </div>
                  ) : (
                    <>
                      <textarea
                        rows={2}
                        maxLength={2000}
                        value={composer}
                        onChange={(e) => setComposer(e.target.value)}
                        onKeyDown={(e) => {
                          if (e.key === "Enter" && !e.shiftKey) {
                            e.preventDefault();
                            handleSend();
                          }
                        }}
                        placeholder="Write a message… (Enter to send, Shift+Enter for new line)"
                        className="admin-input w-full p-2.5 text-xs sm:text-sm resize-none"
                      />
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-mono text-[10px] text-[var(--admin-text-muted)]">
                          {composer.length} / 2000
                        </span>
                        <button
                          type="submit"
                          disabled={sending || !composer.trim()}
                          className="admin-btn-primary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px] disabled:opacity-50"
                        >
                          {sending ? "Sending…" : failedClientId ? "Retry Send" : "Send Message"}
                        </button>
                      </div>
                    </>
                  )}
                </form>
              </>
            )}
          </div>
        </div>
      </div>

      {/* START CONVERSATION MODAL */}
      {showNewModal && (
        <div className="fixed inset-0 z-50 bg-black/50 flex items-center justify-center p-4">
          <form
            onSubmit={handleCreateThread}
            className="w-full max-w-md rounded-[4px] border border-[var(--admin-border-strong)] bg-[var(--admin-surface)] p-5 space-y-4 shadow-xl"
          >
            <div>
              <h2 className="font-mono text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                Start Case Conversation
              </h2>
              <p className="text-xs text-[var(--admin-text-secondary)] mt-1">
                Select an authorized case to open or resume its care-team thread.
              </p>
            </div>

            {cases.length === 0 ? (
              <div className="p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-secondary)]">
                No active assigned cases found. Messaging requires an active doctor–case assignment.
              </div>
            ) : (
              <div>
                <label className="admin-label">AUTHORIZED CASE</label>
                <select
                  value={selectedCaseId}
                  onChange={(e) => setSelectedCaseId(e.target.value)}
                  className="admin-input h-[38px] w-full text-xs px-2.5"
                >
                  {cases.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.caseReference} {c.childDisplayName ? `— ${c.childDisplayName}` : ""} ({c.status})
                    </option>
                  ))}
                </select>
              </div>
            )}

            <div className="flex items-center justify-end gap-2 pt-2 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setShowNewModal(false)}
                className="admin-btn-secondary h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px]"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={creatingThread || !selectedCaseId}
                className="admin-btn-primary h-[34px] px-4 text-xs font-bold uppercase rounded-[4px] disabled:opacity-50"
              >
                {creatingThread ? "Opening…" : "Open Thread"}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}
