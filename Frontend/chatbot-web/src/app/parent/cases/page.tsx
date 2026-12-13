"use client";

import { useEffect, useState, useCallback, useMemo } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { caseApi, type CaseSummary, type CaseStatus } from "@/lib/api/case-client";
import { formatDate } from "@/lib/utils/date";
import { ReviewIcon, AssessmentIcon } from "@/components/admin/admin-icons";

const PAGE_SIZE = 15;

function getStatusBadge(status: CaseStatus) {
  switch (status) {
    case "SUBMITTED":
      return { label: "SUBMITTED", badgeClass: "admin-badge-neutral" };
    case "AWAITING_ASSIGNMENT":
      return { label: "AWAITING CLINICIAN", badgeClass: "admin-badge-warning" };
    case "ASSIGNED":
      return { label: "ASSIGNED TO DOCTOR", badgeClass: "admin-badge-neutral" };
    case "UNDER_REVIEW":
      return { label: "UNDER REVIEW", badgeClass: "admin-badge-warning" };
    case "REVIEW_COMPLETED":
      return { label: "REVIEW COMPLETED", badgeClass: "admin-badge-success" };
    case "CLOSED":
      return { label: "FINALIZED", badgeClass: "admin-badge-neutral" };
    default:
      return { label: status, badgeClass: "admin-badge-neutral" };
  }
}

export default function ParentCasesPage() {
  const [cases, setCases] = useState<CaseSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [page, setPage] = useState(0);

  const loadCases = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await caseApi.getMyCases();
      setCases(data);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load clinical cases";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadCases();
  }, [loadCases]);

  const awaitingCount = cases.filter(
    (c) => c.status === "AWAITING_ASSIGNMENT" || c.status === "SUBMITTED"
  ).length;
  const inReviewCount = cases.filter(
    (c) => c.status === "ASSIGNED" || c.status === "UNDER_REVIEW"
  ).length;
  const completedCount = cases.filter(
    (c) => c.status === "REVIEW_COMPLETED" || c.status === "CLOSED"
  ).length;

  const paginatedCases = useMemo(() => {
    const start = page * PAGE_SIZE;
    return cases.slice(start, start + PAGE_SIZE);
  }, [cases, page]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL RECORDS // CASE ARCHIVE"
        title="SCREENING / HISTORY"
        subtitle="View previous and ongoing developmental screening activities for your children"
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
        <AdminAlert error={error} onRetry={loadCases} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Total Cases */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">TOTAL CASES</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  cases.length
                )}
              </div>
              <div className="admin-stat-sub">Submitted screening evaluations</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>RECORD ARCHIVE</span>
              <span className="font-semibold text-emerald-500">• PERMANENT</span>
            </div>
          </div>

          {/* Card 2: Awaiting Clinician */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">AWAITING CLINICIAN</div>
              <div className="admin-stat-value text-amber-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  awaitingCount
                )}
              </div>
              <div className="admin-stat-sub">Intake complete, awaiting doctor assignment</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>TRIAGE STAGE</span>
              <span className="font-semibold text-amber-500">
                {awaitingCount > 0 ? "IN QUEUE" : "CLEAR"}
              </span>
            </div>
          </div>

          {/* Card 3: Under Review */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">UNDER REVIEW</div>
              <div className="admin-stat-value text-blue-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  inReviewCount
                )}
              </div>
              <div className="admin-stat-sub">Clinical reviewer evaluating intake</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>CLINICAL WORKFLOW</span>
              <span className="font-semibold text-blue-400">ACTIVE</span>
            </div>
          </div>

          {/* Card 4: Review Completed */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">FINALIZED REVIEWS</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  completedCount
                )}
              </div>
              <div className="admin-stat-sub">Clinical reports released</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>REPORT STATUS</span>
              <span className="font-semibold text-emerald-500">AVAILABLE</span>
            </div>
          </div>
        </div>

        {/* Main Workspace Card: Cases Table */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">CASE EVALUATION LEDGER</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Screening submissions and medical review lifecycles for your linked children
              </p>
            </div>
          </div>

          <div className="admin-table-container flex-1">
            {loading ? (
              <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                Loading screening history…
              </div>
            ) : cases.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-2">
                <div className="font-bold text-[var(--admin-text-primary)] uppercase">
                  NO SCREENING HISTORY
                </div>
                <p className="text-xs max-w-md mx-auto">
                  Screening activities will appear here once an assessment has been submitted.
                </p>
                <div className="pt-3">
                  <Link
                    href="/parent/screenings"
                    className="admin-btn-primary h-9 px-4 text-xs font-bold inline-flex items-center gap-1.5"
                  >
                    <span>START SCREENING</span>
                    <span>→</span>
                  </Link>
                </div>
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>CASE REF</th>
                    <th>PARTICIPANT ID</th>
                    <th>SUBMISSION DATE</th>
                    <th>STATUS</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {paginatedCases.map((c) => {
                    const badge = getStatusBadge(c.status);
                    return (
                      <tr key={c.id}>
                        <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                          {c.caseReference || `CASE-${c.id.slice(0, 8)}`}
                        </td>
                        <td className="text-xs font-mono text-[var(--admin-text-secondary)]">
                          {c.childDisplayName || c.childReference || c.submissionReference}
                        </td>
                        <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                          {formatDate(c.createdAt)}
                        </td>
                        <td>
                          <span className={`admin-badge ${badge.badgeClass}`}>
                            <span className="w-1.5 h-1.5 rounded-full bg-current" />
                            {badge.label}
                          </span>
                        </td>
                        <td className="text-right">
                          <Link
                            href={`/parent/cases/${c.id}`}
                            className="admin-btn-primary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold uppercase"
                          >
                            <span>DETAILS</span>
                            <span>→</span>
                          </Link>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            )}
          </div>

          {/* Pagination */}
          {cases.length > PAGE_SIZE && (
            <div className="pt-2 border-t border-[var(--admin-border)] flex items-center justify-between">
              <div className="text-xs text-[var(--admin-text-muted)] font-mono">
                Showing {Math.min(cases.length, page * PAGE_SIZE + 1)}–
                {Math.min(cases.length, (page + 1) * PAGE_SIZE)} of {cases.length} cases
              </div>
              <AdminPagination
                page={page}
                totalPages={Math.ceil(cases.length / PAGE_SIZE)}
                size={PAGE_SIZE}
                totalElements={cases.length}
                onPageChange={setPage}
              />
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
