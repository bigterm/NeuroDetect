"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { identityApi, type ParentDashboardStats } from "@/lib/api/identity-client";
import { conversationApi } from "@/lib/api/conversation-client";
import { LAST_CONVERSATION_KEY } from "@/lib/browser-storage";
import { formatDate } from "@/lib/utils/date";
import {
  UsersIcon,
  AssessmentIcon,
  ReviewIcon,
  ReportIcon,
} from "@/components/admin/admin-icons";
import { TrashIcon } from "@/components/ui/icons";

export default function ParentDashboardPage() {
  const [stats, setStats] = useState<ParentDashboardStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<{
    id: string;
    conversationId: string;
    childName: string;
  } | null>(null);
  const [deleting, setDeleting] = useState(false);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await identityApi.getDashboardStats();
      setStats(data);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load caregiver dashboard";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  async function handleDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    setError(null);
    try {
      await identityApi.deleteAssessment(deleteTarget.id);
      try {
        await conversationApi.deleteConversation(deleteTarget.conversationId);
      } catch {
        // Non-blocking conversation-service cleanup
      }
      if (typeof window !== "undefined") {
        if (window.localStorage.getItem(LAST_CONVERSATION_KEY) === deleteTarget.conversationId) {
          window.localStorage.removeItem(LAST_CONVERSATION_KEY);
        }
      }
      setStats((prev) => {
        if (!prev) return prev;
        const target = prev.recentAssessments?.find(
          (a) => a.id === deleteTarget.id || a.conversationId === deleteTarget.conversationId
        );
        const wasActive = target?.status === "ACTIVE";
        return {
          ...prev,
          activeAssessmentsCount: wasActive
            ? Math.max(0, prev.activeAssessmentsCount - 1)
            : prev.activeAssessmentsCount,
          completedAssessmentsCount:
            !wasActive && target?.status === "COMPLETED"
              ? Math.max(0, prev.completedAssessmentsCount - 1)
              : prev.completedAssessmentsCount,
          recentAssessments: (prev.recentAssessments || []).filter(
            (a) => a.id !== deleteTarget.id && a.conversationId !== deleteTarget.conversationId
          ),
        };
      });
      setActionSuccess(`Screening conversation for ${deleteTarget.childName} was permanently deleted.`);
      setDeleteTarget(null);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to delete screening conversation");
    } finally {
      setDeleting(false);
    }
  }

  const mostRecentActive = stats?.recentAssessments?.find((a) => a.status === "ACTIVE");

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CAREGIVER WORKSPACE // SECURE ACCESS"
        title="PATIENT / OVERVIEW"
        subtitle="Your child's developmental screening and clinical assessment journey"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/parent/children/new"
              className="admin-btn-secondary h-[44px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 text-xs uppercase"
            >
              <span>+ REGISTER CHILD</span>
            </Link>
            {mostRecentActive ? (
              <Link
                href={`/chat/${mostRecentActive.conversationId}`}
                className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
              >
                <AssessmentIcon className="w-4 h-4 text-inherit" />
                <span>CONTINUE SCREENING →</span>
              </Link>
            ) : (
              <Link
                href="/parent/screenings"
                className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
              >
                <AssessmentIcon className="w-4 h-4 text-inherit" />
                <span>START SCREENING →</span>
              </Link>
            )}
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadDashboard} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Registered Children */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">LINKED CHILDREN</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  stats?.registeredChildrenCount ?? 0
                )}
              </div>
              <div className="admin-stat-sub">Authorized child profiles under your care</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <Link href="/parent/children" className="hover:text-[var(--admin-text-primary)] hover:underline">
                MANAGE ROSTER →
              </Link>
              <span className="font-semibold text-emerald-500">• VERIFIED</span>
            </div>
          </div>

          {/* Card 2: Active Screenings */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">ACTIVE SCREENINGS</div>
              <div className="admin-stat-value text-amber-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  stats?.activeAssessmentsCount ?? 0
                )}
              </div>
              <div className="admin-stat-sub">Questionnaires currently in progress</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>INTAKE STATUS</span>
              <span className="font-semibold text-amber-500">
                {(stats?.activeAssessmentsCount ?? 0) > 0 ? "IN PROGRESS" : "UP TO DATE"}
              </span>
            </div>
          </div>

          {/* Card 3: Completed Assessments */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">COMPLETED SCREENINGS</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  stats?.completedAssessmentsCount ?? 0
                )}
              </div>
              <div className="admin-stat-sub">Screening submissions completed</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>CLINICAL ARCHIVE</span>
              <span className="font-semibold text-emerald-500">RECORDED</span>
            </div>
          </div>

          {/* Card 4: Consent & Governance */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">CONSENT STATUS</div>
              <div className="admin-stat-value text-[var(--admin-text-primary)]">
                {loading ? (
                  <span className="inline-block w-16 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : (stats?.registeredChildrenCount ?? 0) > 0 ? (
                  "ACTIVE"
                ) : (
                  <span className="text-amber-500">PENDING</span>
                )}
              </div>
              <div className="admin-stat-sub">
                {(stats?.registeredChildrenCount ?? 0) > 0
                  ? "Parental consent agreement on file"
                  : "Register a child profile to grant consent"}
              </div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>COMPLIANCE</span>
              <span
                className={`font-semibold ${
                  (stats?.registeredChildrenCount ?? 0) > 0 ? "text-emerald-500" : "text-amber-500"
                }`}
              >
                {(stats?.registeredChildrenCount ?? 0) > 0 ? "• 100% SECURE" : "NO CHILD LINKED"}
              </span>
            </div>
          </div>
        </div>

        {/* Action Success Alert */}
        {actionSuccess && (
          <div className="p-3.5 bg-emerald-500/10 border border-emerald-500/30 rounded-[4px] flex items-center justify-between text-xs font-mono text-emerald-600">
            <span>✓ {actionSuccess}</span>
            <button
              type="button"
              onClick={() => setActionSuccess(null)}
              className="text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] font-bold uppercase ml-3 text-[11px]"
            >
              DISMISS
            </button>
          </div>
        )}

        {/* Current Screening / Active Intake Banner if active */}
        {mostRecentActive && (
          <div className="admin-card !p-5 flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-4 border-l-4 border-l-amber-500">
            <div className="space-y-1">
              <div className="flex items-center gap-2">
                <span className="admin-badge admin-badge-warning">
                  <span className="w-1.5 h-1.5 rounded-full bg-current" />
                  IN PROGRESS
                </span>
                <span className="text-xs text-[var(--admin-text-muted)] font-mono">
                  Started {formatDate(mostRecentActive.startedAt)}
                </span>
              </div>
              <h3 className="text-base font-bold text-[var(--admin-text-primary)]">
                {mostRecentActive.childDisplayName} — Developmental Screening
              </h3>
              <p className="text-xs text-[var(--admin-text-secondary)]">
                Your questionnaire responses are safely saved. Continue where you left off, or discard if no longer needed.
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-2.5 flex-shrink-0">
              <button
                type="button"
                onClick={() =>
                  setDeleteTarget({
                    id: mostRecentActive.id,
                    conversationId: mostRecentActive.conversationId,
                    childName: mostRecentActive.childDisplayName,
                  })
                }
                className="admin-btn-secondary !text-red-500 hover:!bg-red-500/10 hover:!border-red-500/40 h-[40px] px-3.5 font-bold uppercase tracking-wider text-xs inline-flex items-center justify-center gap-1.5 rounded-[4px] cursor-pointer"
                title="Discard unneeded session"
              >
                <TrashIcon className="w-3.5 h-3.5" />
                <span>DISCARD</span>
              </button>
              <Link
                href={`/chat/${mostRecentActive.conversationId}`}
                className="admin-btn-primary h-[40px] px-6 font-bold uppercase tracking-wider text-xs inline-flex items-center justify-center gap-2 rounded-[4px]"
              >
                <span>CONTINUE SCREENING</span>
                <span>→</span>
              </Link>
            </div>
          </div>
        )}

        {/* Main Workspace Card: Recent Activity & Quick Navigation */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">RECENT SCREENING ACTIVITY</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Overview of developmental evaluations and status updates for your children
              </p>
            </div>
            <Link
              href="/parent/cases"
              className="text-xs font-semibold text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)] hover:underline inline-flex items-center gap-1 font-mono uppercase"
            >
              <span>VIEW FULL HISTORY</span>
              <span>→</span>
            </Link>
          </div>

          <div className="admin-table-container flex-1">
            {loading ? (
              <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                Loading recent screening activity…
              </div>
            ) : !stats || !stats.recentAssessments || stats.recentAssessments.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-3">
                <div className="font-bold text-[var(--admin-text-primary)] uppercase text-base">
                  {stats?.registeredChildrenCount === 0 ? "NO CHILD PROFILE LINKED" : "NO RECENT SCREENINGS"}
                </div>
                <p className="text-xs max-w-md mx-auto">
                  {stats?.registeredChildrenCount === 0
                    ? "Register your child's profile to calibrate age-appropriate questions and begin developmental screening."
                    : "No screening activities have been started yet. You can begin a new screening at any time."}
                </p>
                <div className="pt-2 flex items-center justify-center gap-3">
                  {stats?.registeredChildrenCount === 0 ? (
                    <Link
                      href="/parent/children/new"
                      className="admin-btn-primary h-9 px-4 text-xs font-bold inline-flex items-center gap-1.5 uppercase"
                    >
                      <span>+ REGISTER FIRST CHILD →</span>
                    </Link>
                  ) : (
                    <Link
                      href="/parent/screenings"
                      className="admin-btn-primary h-9 px-4 text-xs font-bold inline-flex items-center gap-1.5 uppercase"
                    >
                      <span>START NEW SCREENING</span>
                      <span>→</span>
                    </Link>
                  )}
                </div>
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>CHILD NAME</th>
                    <th>STARTED DATE</th>
                    <th>SCREENING STATUS</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {stats.recentAssessments.map((item) => (
                    <tr key={item.id}>
                      <td>
                        <div className="font-semibold text-[var(--admin-text-primary)]">
                          {item.childDisplayName}
                        </div>
                        <div className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                          Session: {item.conversationId.slice(0, 8)}…
                        </div>
                      </td>
                      <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                        {formatDate(item.startedAt)}
                      </td>
                      <td>
                        <span
                          className={`admin-badge ${
                            item.status === "ACTIVE"
                              ? "admin-badge-warning"
                              : item.status === "COMPLETED"
                              ? "admin-badge-success"
                              : "admin-badge-neutral"
                          }`}
                        >
                          <span className="w-1.5 h-1.5 rounded-full bg-current" />
                          {item.status === "ACTIVE" ? "IN PROGRESS" : item.status}
                        </span>
                      </td>
                      <td className="text-right">
                        <div className="inline-flex items-center gap-1.5 justify-end">
                          {item.status === "ACTIVE" ? (
                            <>
                              <Link
                                href={`/chat/${item.conversationId}`}
                                className="admin-btn-primary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold rounded-[4px]"
                              >
                                <span>CONTINUE</span>
                                <span>→</span>
                              </Link>
                              <button
                                type="button"
                                onClick={() =>
                                  setDeleteTarget({
                                    id: item.id,
                                    conversationId: item.conversationId,
                                    childName: item.childDisplayName,
                                  })
                                }
                                className="admin-btn-secondary !text-red-500 hover:!bg-red-500/10 hover:!border-red-500/40 h-8 px-2 text-xs inline-flex items-center gap-1 font-semibold rounded-[4px] cursor-pointer"
                                title={`Delete conversation for ${item.childDisplayName}`}
                                aria-label={`Delete conversation for ${item.childDisplayName}`}
                              >
                                <TrashIcon className="w-3.5 h-3.5" />
                                <span className="hidden sm:inline">DELETE</span>
                              </button>
                            </>
                          ) : (
                            <Link
                              href={`/parent/assessments/${item.assessmentId || item.id}/summary`}
                              className="admin-btn-secondary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold rounded-[4px]"
                            >
                              <span>VIEW REPORT</span>
                              <span>→</span>
                            </Link>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </div>
      </div>

      {/* Delete Confirmation Modal */}
      {deleteTarget && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-xs"
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-dialog-title"
        >
          <div className="admin-card !p-6 max-w-md w-full rounded-[4px] border border-[var(--admin-border-strong)] bg-[var(--admin-surface)] space-y-4 shadow-xl">
            <div className="flex items-center gap-2">
              <span className="w-2 h-2 rounded-full bg-red-500" />
              <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                Caregiver Action // Confirm Deletion
              </p>
            </div>
            <h3 id="delete-dialog-title" className="text-base font-bold uppercase tracking-tight text-[var(--admin-text-primary)]">
              Discard Screening Conversation?
            </h3>
            <p className="text-xs text-[var(--admin-text-secondary)] leading-relaxed">
              Are you sure you want to permanently delete the screening session for{" "}
              <strong className="text-[var(--admin-text-primary)] font-bold">{deleteTarget.childName}</strong>?
              Any questionnaire responses, audio recordings, or drafts for this session will be removed from your dashboard.
            </p>
            <div className="pt-2 flex items-center justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setDeleteTarget(null)}
                disabled={deleting}
                className="admin-btn-secondary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px]"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleDelete}
                disabled={deleting}
                className="h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] bg-red-600 hover:bg-red-700 text-white inline-flex items-center gap-1.5 shadow-sm cursor-pointer disabled:opacity-50"
              >
                {deleting ? (
                  <>
                    <span className="loading-dot" aria-hidden="true" />
                    <span>Deleting…</span>
                  </>
                ) : (
                  <>
                    <TrashIcon className="w-3.5 h-3.5" />
                    <span>Confirm Delete</span>
                  </>
                )}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
