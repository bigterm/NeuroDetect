"use client";

import { useEffect, useState, useCallback, useMemo } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { identityApi, type DoctorCaseSummary } from "@/lib/api/identity-client";
import { reviewApi, type ClinicalReviewSummary } from "@/lib/api/review-client";
import { formatDate } from "@/lib/utils/date";
import { ReviewIcon, UsersIcon, AssessmentIcon } from "@/components/admin/admin-icons";

const PAGE_SIZE = 15;

const STATUS_OPTIONS = [
  { value: "", label: "ALL REVIEW STAGES" },
  { value: "AWAITING_REVIEW", label: "AWAITING REVIEW" },
  { value: "IN_PROGRESS", label: "IN PROGRESS" },
  { value: "INFORMATION_REQUESTED", label: "INFO REQUESTED" },
  { value: "READY_FOR_APPROVAL", label: "READY FOR APPROVAL" },
  { value: "COMPLETED", label: "COMPLETED / RELEASED" },
];

interface ReviewQueueItem {
  id: string; // Review ID or synthetic case key
  caseId: string;
  assignmentId: string;
  caseReference: string;
  patientName: string;
  patientAge: string;
  domain: string;
  intakeDate: string;
  reviewStatus: string;
  reviewId?: string;
  isUrgent?: boolean;
}

export default function DoctorReviewQueuePage() {
  const [items, setItems] = useState<ReviewQueueItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [page, setPage] = useState(0);

  const loadReviewQueue = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [cases, reviews] = await Promise.all([
        identityApi.getDoctorCases({ size: 100 }),
        reviewApi.getMyReviews(),
      ]);

      const reviewByCase = new Map<string, ClinicalReviewSummary>();
      reviews.forEach((r) => {
        reviewByCase.set(r.caseId, r);
      });

      // Build unified worklist
      const queueList: ReviewQueueItem[] = [];

      // 1. First add all cases that have a formal review or need review
      cases.forEach((c) => {
        if (!c.clinicalCaseId) return;
        const rev = reviewByCase.get(c.clinicalCaseId);
        const effectiveStatus = rev
          ? rev.reviewStatus
          : c.reviewStatus || "AWAITING_REVIEW";

        queueList.push({
          id: rev ? rev.id : `pending-${c.clinicalCaseId}`,
          caseId: c.clinicalCaseId,
          assignmentId: c.caseId,
          caseReference: c.caseReference,
          patientName: c.childDisplayName,
          patientAge: c.childAge,
          domain: "ASD / ADHD Comprehensive",
          intakeDate: rev?.createdAt || c.assignedAt,
          reviewStatus: effectiveStatus,
          reviewId: rev?.id,
          isUrgent: effectiveStatus === "AWAITING_REVIEW" || effectiveStatus === "NOT_STARTED",
        });
      });

      setItems(queueList);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load clinical review queue";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadReviewQueue();
  }, [loadReviewQueue]);

  // Dynamic filter metrics
  const totalCount = items.length;
  const awaitingCount = items.filter(
    (i) => i.reviewStatus === "AWAITING_REVIEW" || i.reviewStatus === "NOT_STARTED"
  ).length;
  const inProgressCount = items.filter(
    (i) =>
      i.reviewStatus === "IN_PROGRESS" ||
      i.reviewStatus === "INFORMATION_REQUESTED" ||
      i.reviewStatus === "READY_FOR_APPROVAL"
  ).length;
  const completedCount = items.filter(
    (i) =>
      i.reviewStatus === "COMPLETED" ||
      i.reviewStatus === "APPROVED" ||
      i.reviewStatus === "RELEASED"
  ).length;

  // Filtered items
  const filteredItems = useMemo(() => {
    return items.filter((i) => {
      const matchesSearch =
        !search ||
        i.patientName.toLowerCase().includes(search.toLowerCase()) ||
        i.caseReference.toLowerCase().includes(search.toLowerCase()) ||
        i.id.toLowerCase().includes(search.toLowerCase());

      const matchesStatus =
        !statusFilter ||
        (statusFilter === "AWAITING_REVIEW" &&
          (i.reviewStatus === "AWAITING_REVIEW" || i.reviewStatus === "NOT_STARTED")) ||
        (statusFilter === "IN_PROGRESS" && i.reviewStatus === "IN_PROGRESS") ||
        (statusFilter === "INFORMATION_REQUESTED" && i.reviewStatus === "INFORMATION_REQUESTED") ||
        (statusFilter === "READY_FOR_APPROVAL" && i.reviewStatus === "READY_FOR_APPROVAL") ||
        (statusFilter === "COMPLETED" &&
          (i.reviewStatus === "COMPLETED" ||
            i.reviewStatus === "APPROVED" ||
            i.reviewStatus === "RELEASED"));

      return matchesSearch && matchesStatus;
    });
  }, [items, search, statusFilter]);

  const paginatedItems = useMemo(() => {
    const start = page * PAGE_SIZE;
    return filteredItems.slice(start, start + PAGE_SIZE);
  }, [filteredItems, page]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL WORKSPACE // DIAGNOSTIC TRIAGE"
        title="CLINICAL / REVIEW QUEUE"
        subtitle="Operational worklist of screening submissions awaiting formal clinical observation, notes, and diagnostic signoff"
        actions={
          <Link
            href="/doctor/patients"
            className="admin-btn-secondary h-[44px] min-w-[175px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
          >
            <UsersIcon className="w-4 h-4 text-inherit" />
            <span>PATIENT DIRECTORY</span>
          </Link>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadReviewQueue} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Total in Queue */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">TOTAL IN QUEUE</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  totalCount
                )}
              </div>
              <div className="admin-stat-sub">Assigned clinical submissions</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>WORKLIST STATUS</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">ACTIVE</span>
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
              <div className="admin-stat-sub">Screening intake complete</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>TRIAGE PRIORITY</span>
              <span className="font-semibold text-amber-500">
                {awaitingCount > 0 ? "ACTION REQUIRED" : "CLEAR"}
              </span>
            </div>
          </div>

          {/* Card 3: In Progress / Draft */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">IN PROGRESS / DRAFT</div>
              <div className="admin-stat-value text-blue-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  inProgressCount
                )}
              </div>
              <div className="admin-stat-sub">Clinical notes in drafting stage</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>EVALUATION CYCLE</span>
              <span className="font-semibold text-blue-400">DRAFTING</span>
            </div>
          </div>

          {/* Card 4: Completed / Released */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">COMPLETED / RELEASED</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  completedCount
                )}
              </div>
              <div className="admin-stat-sub">Diagnostic reviews signed off</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>RELEASE STATUS</span>
              <span className="font-semibold text-emerald-500">FINALIZED</span>
            </div>
          </div>
        </div>

        {/* Workspace Card */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          {/* Toolbar */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">CLINICAL TRIAGE LEDGER</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Active screening submissions awaiting clinical evaluation and formal diagnosis
              </p>
            </div>

            <div className="flex flex-wrap items-center gap-2.5">
              <div className="flex-1 min-w-[280px] sm:min-w-[320px] max-w-md">
                <AdminSearchInput
                  value={search}
                  onChange={(val) => {
                    setSearch(val);
                    setPage(0);
                  }}
                  placeholder="Search by patient name, case ref, ID…"
                  aria-label="Search review queue"
                />
              </div>

              <div className="w-full sm:w-52">
                <AdminSelect
                  value={statusFilter}
                  onChange={(val) => {
                    setStatusFilter(val);
                    setPage(0);
                  }}
                  options={STATUS_OPTIONS}
                  aria-label="Filter by review stage"
                />
              </div>

              {(search || statusFilter) && (
                <button
                  type="button"
                  onClick={() => {
                    setSearch("");
                    setStatusFilter("");
                    setPage(0);
                  }}
                  className="admin-btn-secondary h-[40px] px-3 text-xs"
                >
                  Clear Filters
                </button>
              )}
            </div>
          </div>

          {/* Table */}
          <div className="admin-table-container flex-1">
            {loading ? (
              <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                Loading clinical review queue…
              </div>
            ) : filteredItems.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-1">
                <div className="font-bold text-[var(--admin-text-primary)] uppercase">
                  {search || statusFilter ? "NO MATCHING REVIEWS FOUND" : "REVIEW QUEUE IS EMPTY"}
                </div>
                <p className="text-xs">
                  {search || statusFilter
                    ? "Try adjusting your search criteria or filter options."
                    : "All assigned screening assessments have been reviewed and finalized."}
                </p>
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>CASE REF</th>
                    <th>PATIENT NAME</th>
                    <th>AGE</th>
                    <th>INTAKE DOMAIN</th>
                    <th>SUBMISSION DATE</th>
                    <th>REVIEW STAGE</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {paginatedItems.map((item) => (
                    <tr key={item.id}>
                      <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                        {item.caseReference}
                      </td>
                      <td>
                        <div className="font-semibold text-[var(--admin-text-primary)]">
                          {item.patientName}
                        </div>
                        <div className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                          {item.reviewId ? `REV: ${item.reviewId.slice(0, 8)}…` : "Intake Ready"}
                        </div>
                      </td>
                      <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                        {item.patientAge}
                      </td>
                      <td className="text-xs text-[var(--admin-text-secondary)]">
                        <span className="font-mono font-medium">{item.domain}</span>
                      </td>
                      <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                        {formatDate(item.intakeDate)}
                      </td>
                      <td>
                        <span
                          className={`admin-badge ${
                            item.reviewStatus === "AWAITING_REVIEW" || item.reviewStatus === "NOT_STARTED"
                              ? "admin-badge-warning"
                              : item.reviewStatus === "COMPLETED" ||
                                item.reviewStatus === "APPROVED" ||
                                item.reviewStatus === "RELEASED"
                              ? "admin-badge-success"
                              : "admin-badge-neutral"
                          }`}
                        >
                          <span className="w-1.5 h-1.5 rounded-full bg-current" />
                          {item.reviewStatus.replace(/_/g, " ")}
                        </span>
                      </td>
                      <td className="text-right">
                        <div className="inline-flex items-center gap-2 justify-end">
                          <Link
                            href={`/doctor/cases/${item.assignmentId}`}
                            className="h-[36px] min-w-[90px] px-3 text-[11px] font-bold uppercase tracking-wider rounded-[4px] border border-[var(--admin-secondary-border)] bg-[var(--admin-secondary-bg)] hover:bg-[var(--admin-secondary-hover)] text-[var(--admin-secondary-text)] inline-flex items-center justify-center transition-colors cursor-pointer shadow-sm"
                          >
                            <span>INTAKE</span>
                          </Link>
                          {item.reviewId ? (
                            <Link
                              href={`/doctor/reviews/${item.reviewId}`}
                              className="h-[36px] min-w-[100px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer shadow-sm"
                            >
                              <span>CONTINUE</span>
                              <span aria-hidden="true">&rarr;</span>
                            </Link>
                          ) : (
                            <Link
                              href={`/doctor/cases/${item.assignmentId}`}
                              className="h-[36px] min-w-[100px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer shadow-sm"
                            >
                              <span>REVIEW</span>
                              <span aria-hidden="true">&rarr;</span>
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

          {/* Pagination */}
          {filteredItems.length > PAGE_SIZE && (
            <div className="pt-2 border-t border-[var(--admin-border)] flex items-center justify-between">
              <div className="text-xs text-[var(--admin-text-muted)] font-mono">
                Showing {Math.min(filteredItems.length, page * PAGE_SIZE + 1)}–
                {Math.min(filteredItems.length, (page + 1) * PAGE_SIZE)} of {filteredItems.length} reviews
              </div>
              <AdminPagination
                page={page}
                totalPages={Math.ceil(filteredItems.length / PAGE_SIZE)}
                size={PAGE_SIZE}
                totalElements={filteredItems.length}
                onPageChange={setPage}
              />
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
