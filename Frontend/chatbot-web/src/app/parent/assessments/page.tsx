"use client";

import { useEffect, useState, useCallback, useMemo } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { identityApi, type ChildAssessment } from "@/lib/api/identity-client";
import { conversationApi } from "@/lib/api/conversation-client";
import { reportApi } from "@/lib/api/report-client";
import { formatDate } from "@/lib/utils/date";
import { ReportIcon, AssessmentIcon } from "@/components/admin/admin-icons";
import { TrashIcon } from "@/components/ui/icons";

const PAGE_SIZE = 15;

export default function MyAssessmentsPage() {
  const [assessments, setAssessments] = useState<ChildAssessment[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [generatingId, setGeneratingId] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const [deleteTarget, setDeleteTarget] = useState<{
    id: string;
    conversationId: string;
    childName: string;
  } | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  const loadAssessments = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await identityApi.getParentAssessments();
      setAssessments(data);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load assessments";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadAssessments();
  }, [loadAssessments]);

  async function handleDownloadReport(assessmentId: string) {
    setGeneratingId(assessmentId);
    setError(null);
    try {
      const report = await reportApi.generateReport({ assessmentId });
      if (report.status === "AVAILABLE") {
        window.open(reportApi.getDownloadUrl(report.id), "_blank");
      } else {
        setActionSuccess("Report generation is in progress. Please check again in a few moments.");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to generate or download report summary");
    } finally {
      setGeneratingId(null);
    }
  }

  async function handleDelete() {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await identityApi.deleteAssessment(deleteTarget.id);
      try {
        await conversationApi.deleteConversation(deleteTarget.conversationId);
      } catch (convErr) {
        console.warn("Failed to delete conversation from store:", convErr);
      }

      try {
        const LAST_CONVERSATION_KEY = "neurodetect_last_conversation";
        const lastConv = localStorage.getItem(LAST_CONVERSATION_KEY);
        if (lastConv && lastConv.includes(deleteTarget.conversationId)) {
          localStorage.removeItem(LAST_CONVERSATION_KEY);
        }
      } catch {
        // localStorage not available or restricted
      }

      setAssessments((prev) => prev.filter((a) => a.id !== deleteTarget.id));
      setActionSuccess(`Screening session for ${deleteTarget.childName} deleted successfully.`);
      setDeleteTarget(null);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to delete screening session");
    } finally {
      setDeleting(false);
    }
  }

  const activeCount = assessments.filter((a) => a.status === "ACTIVE").length;
  const completedCount = assessments.filter((a) => a.status === "COMPLETED").length;

  const paginatedAssessments = useMemo(() => {
    const start = page * PAGE_SIZE;
    return assessments.slice(start, start + PAGE_SIZE);
  }, [assessments, page]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OUTPUTS // DIAGNOSTIC ARCHIVE"
        title="RESULTS / REPORTS"
        subtitle="Developmental screening records, clinician-reviewed summaries, and official diagnostic reports"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/parent/screenings"
              className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2 text-xs uppercase"
            >
              <AssessmentIcon className="w-4 h-4 text-inherit" />
              <span>START SCREENING →</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadAssessments} />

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

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Total Assessments */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">TOTAL ASSESSMENTS</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  assessments.length
                )}
              </div>
              <div className="admin-stat-sub">Screening records on file</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>LEDGER RECORD</span>
              <span className="font-semibold text-emerald-500">• ARCHIVED</span>
            </div>
          </div>

          {/* Card 2: In Progress */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">IN PROGRESS</div>
              <div className="admin-stat-value text-amber-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  activeCount
                )}
              </div>
              <div className="admin-stat-sub">Questionnaires awaiting completion</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>STATUS</span>
              <span className="font-semibold text-amber-500">
                {activeCount > 0 ? "ACTION REQUIRED" : "CLEAR"}
              </span>
            </div>
          </div>

          {/* Card 3: Completed */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">COMPLETED ASSESSMENTS</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  completedCount
                )}
              </div>
              <div className="admin-stat-sub">Submitted screening sessions</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>CLINICAL TRIAGE</span>
              <span className="font-semibold text-emerald-500">SUBMITTED</span>
            </div>
          </div>

          {/* Card 4: Official Reports */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">OFFICIAL REPORTS</div>
              <div className="admin-stat-value text-[var(--admin-text-primary)]">
                SECURE
              </div>
              <div className="admin-stat-sub">PDF reports authorized for download</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>DELIVERY</span>
              <span className="font-semibold text-emerald-500">• AUTHORIZED</span>
            </div>
          </div>
        </div>

        {/* Workspace Card: Assessments Table */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">SCREENING ARCHIVE & REPORT REGISTRY</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                All developmental assessments recorded for children under your care
              </p>
            </div>
          </div>

          <div className="admin-table-container flex-1">
            {loading ? (
              <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                Loading assessment and report records…
              </div>
            ) : assessments.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-2">
                <div className="font-bold text-[var(--admin-text-primary)] uppercase">
                  NO ASSESSMENTS RECORDED
                </div>
                <p className="text-xs max-w-md mx-auto">
                  You haven&apos;t started any developmental questionnaires yet. Select an authorized child profile to begin.
                </p>
                <div className="pt-3">
                  <Link
                    href="/parent/children"
                    className="admin-btn-primary h-9 px-4 text-xs font-bold inline-flex items-center gap-1.5 uppercase"
                  >
                    <span>SELECT CHILD →</span>
                  </Link>
                </div>
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>CHILD PARTICIPANT</th>
                    <th>ASSESSMENT REF</th>
                    <th>STARTED DATE</th>
                    <th>STATUS</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {paginatedAssessments.map((a) => {
                    const targetAssessmentId = a.assessmentId || a.id;
                    return (
                    <tr key={a.id}>
                      <td>
                        <Link
                          href={`/parent/children/${a.childId}`}
                          className="font-bold text-sm text-[var(--admin-text-primary)] hover:underline"
                        >
                          {a.childDisplayName}
                        </Link>
                        <div className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                          Child ID: {a.childId.slice(0, 8)}…
                        </div>
                      </td>
                      <td className="font-mono text-xs text-[var(--admin-text-secondary)]">
                        {targetAssessmentId.slice(0, 8)}…
                      </td>
                      <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                        {formatDate(a.startedAt)}
                      </td>
                      <td>
                        <span
                          className={`admin-badge ${
                            a.status === "ACTIVE"
                              ? "admin-badge-warning"
                              : a.status === "COMPLETED"
                              ? "admin-badge-success"
                              : "admin-badge-neutral"
                          }`}
                        >
                          <span className="w-1.5 h-1.5 rounded-full bg-current" />
                          {a.status === "ACTIVE" ? "IN PROGRESS" : a.status}
                        </span>
                      </td>
                      <td className="text-right">
                        <div className="inline-flex items-center gap-1.5 justify-end">
                          {a.status === "ACTIVE" ? (
                            <>
                              <Link
                                href={`/chat/${a.conversationId}`}
                                className="admin-btn-primary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold uppercase"
                              >
                                <span>RESUME</span>
                                <span>→</span>
                              </Link>
                              <button
                                type="button"
                                onClick={() =>
                                  setDeleteTarget({
                                    id: a.id,
                                    conversationId: a.conversationId,
                                    childName: a.childDisplayName,
                                  })
                                }
                                className="admin-btn-secondary !text-red-500 hover:!bg-red-500/10 hover:!border-red-500/40 h-8 px-2 text-xs inline-flex items-center gap-1 font-semibold rounded-[4px] cursor-pointer"
                                title={`Delete conversation for ${a.childDisplayName}`}
                                aria-label={`Delete conversation for ${a.childDisplayName}`}
                              >
                                <TrashIcon className="w-3.5 h-3.5" />
                                <span className="hidden sm:inline">DELETE</span>
                              </button>
                            </>
                          ) : (
                            <>
                              <Link
                                href={`/parent/assessments/${targetAssessmentId}/summary`}
                                className="admin-btn-secondary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold uppercase"
                              >
                                <span>SUMMARY</span>
                                <span>→</span>
                              </Link>
                              <button
                                type="button"
                                disabled={generatingId === targetAssessmentId}
                                onClick={() => handleDownloadReport(targetAssessmentId)}
                                className="admin-btn-primary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold uppercase disabled:opacity-50"
                              >
                                <span>{generatingId === targetAssessmentId ? "GENERATING…" : "PDF REPORT"}</span>
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                    );
                  })}
                </tbody>
              </table>
            )}
          </div>

          {/* Pagination */}
          {assessments.length > PAGE_SIZE && (
            <div className="pt-2 border-t border-[var(--admin-border)] flex items-center justify-between">
              <div className="text-xs text-[var(--admin-text-muted)] font-mono">
                Showing {Math.min(assessments.length, page * PAGE_SIZE + 1)}–
                {Math.min(assessments.length, (page + 1) * PAGE_SIZE)} of {assessments.length} assessments
              </div>
              <AdminPagination
                page={page}
                totalPages={Math.ceil(assessments.length / PAGE_SIZE)}
                size={PAGE_SIZE}
                totalElements={assessments.length}
                onPageChange={setPage}
              />
            </div>
          )}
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
              Any questionnaire responses, audio recordings, or drafts for this session will be removed from your records.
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
