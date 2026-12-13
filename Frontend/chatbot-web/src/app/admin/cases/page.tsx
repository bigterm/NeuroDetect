"use client";

import { useEffect, useState, useCallback, useMemo } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { caseApi, type CaseSummary } from "@/lib/api/case-client";
import { AssignmentIcon } from "@/components/admin/admin-icons";
import { formatDate } from "@/lib/utils/date";

const STATUS_OPTIONS = [
  { value: "", label: "ALL STATUSES" },
  { value: "SUBMITTED", label: "SUBMITTED" },
  { value: "AWAITING_ASSIGNMENT", label: "AWAITING ASSIGNMENT" },
  { value: "ASSIGNED", label: "ASSIGNED" },
  { value: "UNDER_REVIEW", label: "UNDER REVIEW" },
  { value: "REVIEW_COMPLETED", label: "REVIEW COMPLETED" },
  { value: "CLOSED", label: "CLOSED" },
];

export default function AdminCasesPage() {
  const [cases, setCases] = useState<CaseSummary[]>([]);
  const [totalElements, setTotalElements] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<string>("");
  const [page, setPage] = useState(0);
  const pageSize = 15;

  const loadCases = useCallback(() => {
    setLoading(true);
    setError(null);
    caseApi
      .getAdminCases({
        search: search.trim() || undefined,
        status: statusFilter || undefined,
        page,
        size: pageSize,
      })
      .then((res) => {
        setCases(res.items || []);
        setTotalElements(res.totalElements || 0);
        setTotalPages(res.totalPages || 0);
      })
      .catch((err) => setError(err.message || "Failed to load clinical cases"))
      .finally(() => setLoading(false));
  }, [search, statusFilter, page]);

  useEffect(() => {
    loadCases();
  }, [loadCases]);

  // Dynamic KPI counts
  const awaitingCount = useMemo(() => cases.filter((c) => c.status === "AWAITING_ASSIGNMENT").length, [cases]);
  const underReviewCount = useMemo(() => cases.filter((c) => c.status === "UNDER_REVIEW" || c.status === "ASSIGNED").length, [cases]);
  const completedCount = useMemo(() => cases.filter((c) => c.status === "REVIEW_COMPLETED").length, [cases]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OPERATIONS // REVIEWS"
        title="CLINICAL / REVIEWS"
        subtitle="Operational oversight of clinical case reviews, diagnostic conclusions, and sign-offs"
        actions={
          <Link
            href="/admin/assignments"
            className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
          >
            <AssignmentIcon className="w-4 h-4 text-inherit" />
            <span>+ ASSIGN CLINICIAN</span>
          </Link>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadCases} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Total Clinical Cases */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">TOTAL CLINICAL CASES</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  totalElements
                )}
              </div>
              <div className="admin-stat-sub">Active institutional patient files</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>SYSTEM LEDGER</span>
              <span className="text-emerald-500 font-semibold">• 100% RECORDED</span>
            </div>
          </div>

          {/* Card 2: Awaiting Assignment */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">AWAITING ASSIGNMENT</div>
              <div className="admin-stat-value text-amber-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  awaitingCount
                )}
              </div>
              <div className="admin-stat-sub">Consented cases needing doctor</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>TRIAGE PRIORITY</span>
              <span className="font-semibold text-amber-500">
                {awaitingCount > 0 ? "ACTION REQUIRED" : "QUEUE EMPTY"}
              </span>
            </div>
          </div>

          {/* Card 3: Under Clinical Review */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">UNDER CLINICAL REVIEW</div>
              <div className="admin-stat-value text-blue-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  underReviewCount
                )}
              </div>
              <div className="admin-stat-sub">Active doctor assessments</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>SPECIALIST QUEUE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">IN PROGRESS</span>
            </div>
          </div>

          {/* Card 4: Reviews Finalized */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">REVIEWS FINALIZED</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  completedCount
                )}
              </div>
              <div className="admin-stat-sub">Final sign-off archived</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>DIAGNOSTIC STATUS</span>
              <span className="font-semibold text-emerald-500">COMPLETED</span>
            </div>
          </div>
        </div>

        {/* Workspace Card */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          {/* Toolbar */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">CLINICAL CASE DIRECTORY</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Multi-specialist clinical review queue and diagnostic dossiers
              </p>
            </div>

            <div className="flex flex-wrap items-center gap-2.5">
              <div className="flex-1 min-w-[280px] sm:min-w-[340px] max-w-md">
                <AdminSearchInput
                  value={search}
                  onChange={(val) => {
                    setSearch(val);
                    setPage(0);
                  }}
                  placeholder="Search by case ref, child name..."
                  aria-label="Search clinical reviews"
                />
              </div>

              <div className="w-full sm:w-48">
                <AdminSelect
                  value={statusFilter}
                  onChange={(val) => {
                    setStatusFilter(val);
                    setPage(0);
                  }}
                  options={STATUS_OPTIONS}
                  aria-label="Filter by case status"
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
                Loading clinical cases ledger…
              </div>
            ) : cases.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)]">
                No clinical review cases match the specified criteria.
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>CASE REFERENCE</th>
                    <th>CHILD / PARTICIPANT</th>
                    <th>SCREENING SUBMISSION</th>
                    <th>ASSIGNED CLINICIAN</th>
                    <th>REVIEW STATUS</th>
                    <th>UPDATED AT</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {cases.map((c) => (
                    <tr key={c.id}>
                      <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                        {c.caseReference}
                      </td>
                      <td>
                        <div className="font-semibold text-[var(--admin-text-primary)]">
                          {c.childDisplayName || "Unspecified"}
                        </div>
                        <div className="text-[10px] text-[var(--admin-text-muted)] font-mono">
                          REF: {c.childReference || "—"}
                        </div>
                      </td>
                      <td className="font-mono text-[11px] text-[var(--admin-text-muted)]">
                        {c.submissionReference || (c.assessmentId ? c.assessmentId.slice(0, 8) : "—")}
                      </td>
                      <td className="text-xs">
                        {c.assignedDoctorName ? (
                          <span className="font-semibold text-[var(--admin-text-primary)]">
                            Dr. {c.assignedDoctorName}
                          </span>
                        ) : (
                          <span className="text-amber-500 font-mono text-[10px]">UNASSIGNED</span>
                        )}
                      </td>
                      <td>
                        <span
                          className={`admin-badge ${
                            c.status === "REVIEW_COMPLETED"
                              ? "admin-badge-success"
                              : c.status === "AWAITING_ASSIGNMENT"
                              ? "admin-badge-warning"
                              : "admin-badge-neutral"
                          }`}
                        >
                          <span className="admin-badge-dot" />
                          {c.status}
                        </span>
                      </td>
                      <td className="text-xs text-[var(--admin-text-muted)] font-mono tabular-nums">
                        {c.updatedAt ? formatDate(c.updatedAt) : "—"}
                      </td>
                      <td className="text-right">
                        <Link
                          href={`/admin/cases/${c.id}`}
                          className="admin-btn-secondary h-[32px] px-3.5 inline-flex items-center text-xs font-semibold"
                        >
                          Case Details →
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>

          {/* Table Footer */}
          <div className="flex flex-col sm:flex-row items-center justify-between gap-3 pt-3 border-t border-[var(--admin-border)] text-xs text-[var(--admin-text-muted)]">
            <div>
              Showing <span className="font-bold text-[var(--admin-text-primary)]">{cases.length}</span> of{" "}
              <span className="font-bold text-[var(--admin-text-primary)]">{totalElements}</span> clinical review case(s)
            </div>

            {totalPages > 1 && (
              <AdminPagination
                page={page}
                totalPages={totalPages}
                totalElements={totalElements}
                size={pageSize}
                onPageChange={setPage}
              />
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
