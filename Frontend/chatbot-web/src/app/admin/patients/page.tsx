"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  AssignmentIcon,
  UsersIcon,
  SearchIcon,
  AlertCircleIcon,
} from "@/components/admin/admin-icons";
import { caseApi, type CaseSummary, type PagedResult } from "@/lib/api/case-client";
import { screeningApi, type AdaptiveBeliefState } from "@/lib/api/screening-client";
import { formatDate } from "@/lib/utils/date";

const STATUS_OPTIONS = [
  { value: "", label: "All Statuses" },
  { value: "SUBMITTED", label: "Submitted" },
  { value: "AWAITING_ASSIGNMENT", label: "Awaiting Assignment" },
  { value: "ASSIGNED", label: "Assigned" },
  { value: "UNDER_REVIEW", label: "Under Review" },
  { value: "REVIEW_COMPLETED", label: "Review Completed" },
  { value: "CLOSED", label: "Closed" },
];

export default function AdminPatientsPage() {
  const [data, setData] = useState<PagedResult<CaseSummary> | null>(null);
  const [aiSignals, setAiSignals] = useState<Record<string, AdaptiveBeliefState>>({});
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [isAuthError, setIsAuthError] = useState(false);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState<string>("");
  const [page, setPage] = useState(0);
  const pageSize = 15;

  const loadCases = useCallback(
    (targetPage = page) => {
      setLoading(true);
      setError(null);
      setIsAuthError(false);

      caseApi
        .getAdminCases({
          search: search.trim() || undefined,
          status: statusFilter || undefined,
          page: targetPage,
          size: pageSize,
        })
        .then((res) => {
          setData(res);
          // Only fetch adaptive state for legacy cases that don't have persisted AI ratings on the case row yet
          const missingAi = (res?.items ?? []).filter((c) => !c.aiPredictedCategory);
          if (missingAi.length > 0) {
            void Promise.all(
              missingAi.map((c) =>
                screeningApi
                  .getAdaptiveState(c.assessmentId)
                  .then((state) => [c.assessmentId, state] as const)
                  .catch(() => null),
              ),
            ).then((entries) => {
              const map: Record<string, AdaptiveBeliefState> = {};
              for (const entry of entries) {
                if (entry) map[entry[0]] = entry[1];
              }
              setAiSignals(map);
            });
          }
        })
        .catch((err: unknown) => {
          const is401 =
            (err && typeof err === "object" && "status" in err && (err as { status: number }).status === 401) ||
            (err instanceof Error && /401|session|unauthenticated|sign in/i.test(err.message));
          setIsAuthError(!!is401);

          const safeMessage =
            err instanceof Error && err.message
              ? err.message
              : "Unable to load patient records.";
          setError(safeMessage);
        })
        .finally(() => setLoading(false));
    },
    [search, statusFilter, page, pageSize]
  );

  useEffect(() => {
    loadCases(page);
  }, [loadCases, page]);

  const handleResetFilters = () => {
    setSearch("");
    setStatusFilter("");
    setPage(0);
  };

  const totalElements = data?.totalElements ?? 0;
  const totalPages = data?.totalPages ?? 0;
  const cases = data?.items ?? [];

  const awaitingCount = cases.filter((c) => c.status === "AWAITING_ASSIGNMENT").length;
  const underReviewCount = cases.filter((c) => c.status === "UNDER_REVIEW").length;
  const completedCount = cases.filter((c) => c.status === "REVIEW_COMPLETED").length;

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="CORE MANAGEMENT // CLINICAL REGISTRY"
        title="PATIENT / REGISTRY"
        subtitle="Manage patient records, caregiver relationships, and clinical assignments"
        actions={
          <Link
            href="/admin/assignments"
            className="admin-btn-primary admin-btn-lg shadow-sm"
            aria-label="Assign Cases"
          >
            <AssignmentIcon className="w-4 h-4 text-inherit" />
            <span>+ ASSIGN CASES</span>
          </Link>
        }
      />

      <div className="p-4 sm:p-6 space-y-4 max-w-[1600px] w-full mx-auto">
        {/* Top Summary Metrics: 4 equal-height institutional KPI cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5 sm:gap-4">
          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">TOTAL PATIENT CASES</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)] font-mono">&mdash;</div>
            ) : (
              <div className="admin-stat-value tabular-nums font-mono text-[var(--admin-text-primary)]">
                {totalElements}
              </div>
            )}
            <div className="admin-stat-sub">Registered clinical files</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">AWAITING ASSIGNMENT</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)] font-mono">&mdash;</div>
            ) : (
              <div className="admin-stat-value tabular-nums font-mono text-[var(--admin-text-primary)]">
                {awaitingCount}
              </div>
            )}
            <div className="admin-stat-sub">Needs verified clinician</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">UNDER CLINICAL REVIEW</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)] font-mono">&mdash;</div>
            ) : (
              <div className="admin-stat-value tabular-nums font-mono text-[var(--admin-text-primary)]">
                {underReviewCount}
              </div>
            )}
            <div className="admin-stat-sub">Active doctor assessment</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">REVIEW COMPLETED</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)] font-mono">&mdash;</div>
            ) : (
              <div className="admin-stat-value tabular-nums font-mono text-[var(--admin-text-primary)]">
                {completedCount}
              </div>
            )}
            <div className="admin-stat-sub">Final sign-off archived</div>
          </div>
        </div>

        {/* Filters & Search Toolbar: STRICTLY SAME SINGLE HORIZONTAL ROW */}
        <div className="admin-card !p-3 sm:!px-4">
          <div className="flex flex-row items-center justify-between gap-4 w-full">
            <div className="flex-1 max-w-md">
              <AdminSearchInput
                value={search}
                onChange={(val) => {
                  setSearch(val);
                  setPage(0);
                }}
                onSubmit={() => {
                  setPage(0);
                  loadCases(0);
                }}
                placeholder="Search by case ref, child name, or doctor..."
                size="md"
              />
            </div>

            <div className="flex items-center gap-2.5 shrink-0">
              <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider shrink-0 font-mono">
                STATUS:
              </span>
              <AdminSelect
                value={statusFilter}
                onChange={(val) => {
                  setStatusFilter(val);
                  setPage(0);
                }}
                options={STATUS_OPTIONS}
                size="md"
                align="right"
                className="w-48 sm:w-52"
                aria-label="Filter patient cases by status"
              />
            </div>
          </div>
        </div>

        <AdminAlert error={error} onRetry={() => loadCases(page)} />

        {/* Patient / Case Table Workspace: FULLY DYNAMIC HEIGHT & 5 CANONICAL STATES */}
        <div className="admin-card !p-0 overflow-hidden shadow-[var(--admin-shadow)]">
          {loading && !data ? (
            /* STATE A — LOADING: Structured Skeleton Table */
            <div className="overflow-x-auto">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[22%] min-w-[180px]">
                      PATIENT / CHILD
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[14%] min-w-[130px]">
                      CASE REFERENCE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[12%] min-w-[120px]">
                      SCREENING ID
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[18%] min-w-[150px]">
                      ASSIGNED DOCTOR
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[12%] min-w-[120px]">
                      LATEST STATUS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[16%] min-w-[155px]">
                      AI PREDICTION (0–10)
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[10%] min-w-[100px]">
                      REGISTERED DATE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[12%] min-w-[140px]">
                      ACTIONS
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {[1, 2, 3].map((i) => (
                    <tr key={i} className="h-[68px] border-b border-[var(--admin-border-subtle)]">
                      <td className="px-4 py-3.5">
                        <div className="h-5 w-36 bg-[var(--admin-border-subtle)] animate-pulse rounded mb-1" />
                        <div className="h-3 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-28 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-24 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-32 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-6 w-24 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-3.5 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5 text-right">
                        <div className="inline-block h-7 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : error && cases.length === 0 ? (
            /* STATE E — BACKEND REQUEST FAILURE: Sanitized, Typed Diagnostic Card */
            <div className="min-h-[320px] sm:min-h-[340px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
              <div className="w-12 h-12 rounded-full bg-red-500/10 border border-red-500/30 flex items-center justify-center text-red-500 mb-3">
                <AlertCircleIcon className="w-6 h-6" />
              </div>
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                UNABLE TO LOAD PATIENT RECORDS
              </h3>
              <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                {isAuthError
                  ? "Your session has expired. Please sign in again."
                  : error || "Patient information could not be retrieved. Please try again."}
              </p>
              {isAuthError ? (
                <Link
                  href="/login?returnTo=/admin/patients"
                  className="admin-btn-primary mt-4 h-9 px-5 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-2"
                >
                  <span>Sign In &rarr;</span>
                </Link>
              ) : (
                <button
                  type="button"
                  onClick={() => loadCases(page)}
                  className="admin-btn-secondary mt-4 h-9 px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
                >
                  RETRY
                </button>
              )}
            </div>
          ) : cases.length === 0 ? (
            /* STATE C & D: Differentiate Filter Empty vs Genuine Empty Database */
            search.trim() || statusFilter ? (
              /* STATE D — SEARCH OR FILTER RETURNS ZERO MATCHES */
              <div className="min-h-[320px] sm:min-h-[340px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                  <SearchIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO MATCHING PATIENTS
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  No patient records match your current search or filters.
                </p>
                <button
                  type="button"
                  onClick={handleResetFilters}
                  className="admin-btn-secondary mt-4 h-9 px-4 text-xs font-bold uppercase tracking-wider cursor-pointer"
                >
                  CLEAR FILTERS
                </button>
              </div>
            ) : (
              /* STATE C — SUCCESSFUL RESPONSE WITH ZERO PATIENTS */
              <div className="min-h-[320px] sm:min-h-[340px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                  <UsersIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO PATIENTS REGISTERED YET
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  Patient records will appear here once they are registered in NeuroAI.
                </p>
              </div>
            )
          ) : (
            /* STATE B — SUCCESSFUL RESPONSE WITH PATIENTS: Full Roster Table */
            <div className="overflow-x-auto">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[22%] min-w-[180px]">
                      PATIENT / CHILD
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[14%] min-w-[130px]">
                      CASE REFERENCE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[12%] min-w-[120px]">
                      SCREENING ID
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[18%] min-w-[150px]">
                      ASSIGNED DOCTOR
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[12%] min-w-[120px]">
                      LATEST STATUS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[16%] min-w-[155px]">
                      AI PREDICTION (0–10)
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[10%] min-w-[100px]">
                      REGISTERED DATE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[12%] min-w-[140px]">
                      ACTIONS
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {cases.map((c) => (
                    <tr
                      key={c.id}
                      className="h-[68px] border-b border-[var(--admin-border-subtle)] hover:bg-[var(--admin-surface-hover)] transition-colors"
                    >
                      <td className="px-4 py-3.5 align-middle">
                        <div
                          className="text-[15px] sm:text-base font-semibold text-[var(--admin-text-primary)] leading-snug truncate max-w-[240px]"
                          title={c.childDisplayName || "Unspecified Participant"}
                        >
                          {c.childDisplayName || "Unspecified Participant"}
                        </div>
                        <div className="text-[11px] text-[var(--admin-text-muted)] font-mono mt-0.5">
                          REF: {c.childReference || "—"}
                        </div>
                      </td>
                      <td className="px-4 py-3.5 align-middle font-mono text-sm font-semibold text-[var(--admin-text-primary)] tabular-nums">
                        {c.caseReference}
                      </td>
                      <td className="px-4 py-3.5 align-middle font-mono text-xs text-[var(--admin-text-secondary)]">
                        {c.submissionReference || c.assessmentId.slice(0, 8)}
                      </td>
                      <td className="px-4 py-3.5 align-middle text-[13px] sm:text-sm">
                        {c.assignedDoctorName ? (
                          <span className="font-semibold text-[var(--admin-text-primary)]">
                            Dr. {c.assignedDoctorName}
                          </span>
                        ) : (
                          <span className="admin-badge admin-badge-warning text-[10px]">
                            <span className="admin-badge-dot" />
                            UNASSIGNED
                          </span>
                        )}
                      </td>
                      <td className="px-4 py-3.5 align-middle">
                        <span
                          className={`admin-badge ${
                            c.status === "REVIEW_COMPLETED"
                              ? "admin-badge-success"
                              : c.status === "AWAITING_ASSIGNMENT"
                              ? "admin-badge-warning"
                              : c.status === "UNDER_REVIEW"
                              ? "admin-badge-info"
                              : "admin-badge-neutral"
                          }`}
                        >
                          <span className="admin-badge-dot" />
                          {c.status.replace(/_/g, " ")}
                        </span>
                      </td>
                      <td className="px-4 py-3.5 align-middle font-mono text-xs">
                        {(() => {
                          const cat =
                            c.aiPredictedCategory ||
                            aiSignals[c.assessmentId]?.aiPredictedCategory ||
                            aiSignals[c.assessmentId]?.leadingCategory;
                          const asd =
                            c.asdRating ??
                            aiSignals[c.assessmentId]?.asdRating ??
                            (aiSignals[c.assessmentId]
                              ? Math.round((aiSignals[c.assessmentId].asdProbability ?? 0) * 100) / 10
                              : null);
                          const adhd =
                            c.adhdRating ??
                            aiSignals[c.assessmentId]?.adhdRating ??
                            (aiSignals[c.assessmentId]
                              ? Math.round((aiSignals[c.assessmentId].adhdProbability ?? 0) * 100) / 10
                              : null);
                          if (!cat) {
                            return <span className="text-[var(--admin-text-muted)]">—</span>;
                          }
                          return (
                            <div className="space-y-0.5">
                              <span className="font-bold text-[var(--admin-text-primary)] uppercase">
                                {cat.replace("_", " + ")}
                              </span>
                              {asd !== null && adhd !== null && (
                                <div className="text-[10px] text-[var(--admin-text-muted)] tabular-nums">
                                  ASD {asd.toFixed(1)} · ADHD {adhd.toFixed(1)}
                                </div>
                              )}
                            </div>
                          );
                        })()}
                      </td>
                      <td className="px-4 py-3.5 align-middle text-xs text-[var(--admin-text-muted)] font-mono tabular-nums">
                        {formatDate(c.createdAt)}
                      </td>
                      <td className="px-4 py-3.5 align-middle text-right">
                        <Link
                          href={`/admin/cases/${c.id}`}
                          className="h-[36px] min-w-[110px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer shadow-sm"
                        >
                          <span>CASE DETAILS</span>
                          <span aria-hidden="true">&rarr;</span>
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* Table Footer / Pagination */}
          {totalPages > 1 ? (
            <AdminPagination
              page={page}
              totalPages={totalPages}
              totalElements={totalElements}
              size={pageSize}
              onPageChange={setPage}
            />
          ) : totalElements > 0 && !loading && !error ? (
            <div className="px-4 py-3 border-t border-[var(--admin-border-subtle)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-muted)] font-mono">
              Showing <strong className="text-[var(--admin-text-primary)]">{cases.length}</strong> of{" "}
              <strong className="text-[var(--admin-text-primary)]">{totalElements}</strong> patient cases
            </div>
          ) : null}
        </div>
      </div>
    </div>
  );
}
