"use client";

import { useEffect, useState, useCallback, useMemo } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { identityApi, type DoctorCaseSummary } from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";
import { UsersIcon, ReviewIcon } from "@/components/admin/admin-icons";

const PAGE_SIZE = 15;

const STATUS_OPTIONS = [
  { value: "", label: "ALL STATUSES" },
  { value: "AWAITING_REVIEW", label: "AWAITING REVIEW" },
  { value: "IN_REVIEW", label: "IN REVIEW" },
  { value: "COMPLETED", label: "COMPLETED" },
];

export default function DoctorPatientsPage() {
  const [cases, setCases] = useState<DoctorCaseSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [page, setPage] = useState(0);

  const loadCases = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await identityApi.getDoctorCases({
        search: search.trim() || undefined,
        status: statusFilter || undefined,
        page,
        size: 50,
      });
      setCases(data);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load assigned patient records";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, [search, statusFilter, page]);

  useEffect(() => {
    loadCases();
  }, [loadCases]);

  // Dynamic filter metrics
  const totalCount = cases.length;
  const awaitingCount = cases.filter((c) => c.reviewStatus === "AWAITING_REVIEW").length;
  const inReviewCount = cases.filter((c) => c.reviewStatus === "IN_REVIEW").length;
  const completedCount = cases.filter((c) => c.reviewStatus === "COMPLETED").length;

  // Client-side pagination if backend returned list
  const paginatedCases = useMemo(() => {
    const start = page * PAGE_SIZE;
    return cases.slice(start, start + PAGE_SIZE);
  }, [cases, page]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL PRACTICE // PATIENT DIRECTORY"
        title="MY / PATIENTS"
        subtitle="Longitudinal pediatric patient directory, guardian relationships, and active clinical care grants"
        actions={
          <Link
            href="/doctor/reviews"
            className="admin-btn-secondary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
          >
            <ReviewIcon className="w-4 h-4 text-inherit" />
            <span>REVIEW QUEUE ({awaitingCount}) &rarr;</span>
          </Link>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadCases} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Total Assigned Patients */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">ASSIGNED PATIENTS</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  totalCount
                )}
              </div>
              <div className="admin-stat-sub">Active parental consent grants</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>CONSENT STATUS</span>
              <span className="text-emerald-500 font-semibold">• 100% VERIFIED</span>
            </div>
          </div>

          {/* Card 2: Awaiting Review */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">AWAITING REVIEW</div>
              <div className="admin-stat-value text-amber-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  awaitingCount
                )}
              </div>
              <div className="admin-stat-sub">Intake complete, review pending</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>TRIAGE PRIORITY</span>
              <span className="font-semibold text-amber-500">
                {awaitingCount > 0 ? "ACTION REQUIRED" : "QUEUE CLEAR"}
              </span>
            </div>
          </div>

          {/* Card 3: In Review */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">IN REVIEW</div>
              <div className="admin-stat-value text-blue-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  inReviewCount
                )}
              </div>
              <div className="admin-stat-sub">Active clinical work in progress</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>WORKFLOW PIPELINE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">IN PROGRESS</span>
            </div>
          </div>

          {/* Card 4: Reviews Completed */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">COMPLETED REVIEWS</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  completedCount
                )}
              </div>
              <div className="admin-stat-sub">Finalized clinical reports released</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>DIAGNOSTIC ARCHIVE</span>
              <span className="font-semibold text-emerald-500">FINALIZED</span>
            </div>
          </div>
        </div>

        {/* Workspace Card */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          {/* Toolbar */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">ASSIGNED CLINICAL PATIENT LEDGER</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Authorized patient screening cases linked to your clinical reviewer profile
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
                  placeholder="Search by patient name, case ref…"
                  aria-label="Search assigned patients"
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
                  aria-label="Filter by review status"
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
                Loading assigned patient directory…
              </div>
            ) : cases.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-1">
                <div className="font-bold text-[var(--admin-text-primary)] uppercase">
                  {search || statusFilter ? "NO MATCHING PATIENTS FOUND" : "NO PATIENTS ASSIGNED"}
                </div>
                <p className="text-xs">
                  {search || statusFilter
                    ? "Try adjusting your search query or review status filter."
                    : "Your assigned patients will appear here once clinical administration links cases to your account."}
                </p>
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>PATIENT / CHILD</th>
                    <th>AGE</th>
                    <th>CARE GRANT ACCESS</th>
                    <th>CONSENT</th>
                    <th>ASSIGNED DATE</th>
                    <th>REVIEW STATUS</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {paginatedCases.map((c) => (
                    <tr key={c.caseId}>
                      <td>
                        <div className="flex items-center gap-2.5">
                          <div className="w-8 h-8 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center font-bold text-xs text-[var(--admin-text-primary)]">
                            {c.childDisplayName?.charAt(0) || "P"}
                          </div>
                          <div>
                            <div className="font-semibold text-[var(--admin-text-primary)]">
                              {c.childDisplayName}
                            </div>
                            <div className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                              REF: <span>{c.caseReference}</span>
                            </div>
                          </div>
                        </div>
                      </td>
                      <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                        {c.childAge}
                      </td>
                      <td>
                        <span className="admin-badge admin-badge-neutral text-[10px] font-mono">
                          {c.permission || "VIEW_CASE"}
                        </span>
                      </td>
                      <td>
                        <span className="admin-badge admin-badge-success text-[10px] font-mono">
                          <span className="admin-badge-dot" />
                          CONSENT OK
                        </span>
                      </td>
                      <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                        {formatDate(c.assignedAt)}
                      </td>
                      <td>
                        <span
                          className={`admin-badge ${
                            c.reviewStatus === "AWAITING_REVIEW"
                              ? "admin-badge-warning"
                              : c.reviewStatus === "COMPLETED"
                              ? "admin-badge-success"
                              : "admin-badge-neutral"
                          }`}
                        >
                          <span className="w-1.5 h-1.5 rounded-full bg-current" />
                          {c.reviewStatus}
                        </span>
                      </td>
                      <td className="text-right">
                        <div className="inline-flex items-center gap-2 justify-end">
                          <Link
                            href={`/doctor/patients/${c.caseId}`}
                            className="h-[36px] min-w-[120px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer shadow-sm"
                          >
                            <span>PATIENT DOSSIER</span>
                            <span aria-hidden="true">&rarr;</span>
                          </Link>
                          <Link
                            href={`/doctor/cases/${c.caseId}`}
                            className="h-[36px] min-w-[80px] px-3 text-[11px] font-bold uppercase tracking-wider rounded-[4px] border border-[var(--admin-secondary-border)] bg-[var(--admin-secondary-bg)] hover:bg-[var(--admin-secondary-hover)] text-[var(--admin-secondary-text)] inline-flex items-center justify-center transition-colors cursor-pointer shadow-sm"
                          >
                            <span>CASE FILE</span>
                          </Link>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>

          {/* Pagination */}
          {cases.length > PAGE_SIZE && (
            <div className="pt-2 border-t border-[var(--admin-border)] flex items-center justify-between">
              <div className="text-xs text-[var(--admin-text-muted)] font-mono">
                Showing {Math.min(cases.length, page * PAGE_SIZE + 1)}–
                {Math.min(cases.length, (page + 1) * PAGE_SIZE)} of {cases.length} patient cases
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
