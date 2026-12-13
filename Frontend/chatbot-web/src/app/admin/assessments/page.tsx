"use client";

import { useEffect, useState, useCallback, useMemo } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { caseApi, type CaseSummary } from "@/lib/api/case-client";
import { identityApi, type AdminDashboardStats } from "@/lib/api/identity-client";
import { AssessmentIcon, AssignmentIcon } from "@/components/admin/admin-icons";
import { formatDate } from "@/lib/utils/date";

const STATUS_OPTIONS = [
  { value: "", label: "ALL STATUSES" },
  { value: "SUBMITTED", label: "SUBMITTED" },
  { value: "AWAITING_ASSIGNMENT", label: "AWAITING ASSIGNMENT" },
  { value: "ASSIGNED", label: "ASSIGNED" },
  { value: "UNDER_REVIEW", label: "UNDER REVIEW" },
  { value: "REVIEW_COMPLETED", label: "REVIEW COMPLETED" },
];

export default function AdminAssessmentsPage() {
  const [cases, setCases] = useState<CaseSummary[]>([]);
  const [stats, setStats] = useState<AdminDashboardStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [page, setPage] = useState(0);
  const pageSize = 15;

  const loadData = useCallback(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      caseApi.getAdminCases({
        search: search.trim() || undefined,
        status: statusFilter || undefined,
        page,
        size: pageSize,
      }),
      identityApi.getAdminDashboardStats().catch(() => null),
    ])
      .then(([caseRes, statRes]) => {
        setCases(caseRes.items || []);
        setStats(statRes);
      })
      .catch((err) => setError(err.message || "Failed to load assessment operations"))
      .finally(() => setLoading(false));
  }, [search, statusFilter, page]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const totalAssessments = stats
    ? Object.values(stats.assessmentsByStatus).reduce((a, b) => a + b, 0)
    : cases.length;
  const completed = stats?.assessmentsByStatus["COMPLETED"] ?? cases.filter((c) => c.status === "REVIEW_COMPLETED").length;
  const active = stats?.assessmentsByStatus["ACTIVE"] ?? cases.filter((c) => c.status === "ASSIGNED" || c.status === "UNDER_REVIEW").length;
  const submitted = stats?.assessmentsByStatus["SUBMITTED"] ?? cases.filter((c) => c.status === "SUBMITTED" || c.status === "AWAITING_ASSIGNMENT").length;

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OPERATIONS // SCREENING SESSIONS"
        title="ASSESSMENT / SESSIONS"
        subtitle="Institution-wide operational ledger of pediatric ASD/ADHD screening sessions, responses, and intake states"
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
        <AdminAlert error={error} onRetry={loadData} />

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
                  totalAssessments
                )}
              </div>
              <div className="admin-stat-sub">Initiated screening instances</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>SYSTEM REACHABILITY</span>
              <span className="text-emerald-500 font-semibold">• 100% CURRENT</span>
            </div>
          </div>

          {/* Card 2: In Progress / Active */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">IN PROGRESS / ACTIVE</div>
              <div className="admin-stat-value text-blue-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  active
                )}
              </div>
              <div className="admin-stat-sub">Caregivers currently responding</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ACTIVE INTAKE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">LIVE SESSIONS</span>
            </div>
          </div>

          {/* Card 3: Submitted for Review */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">SUBMITTED FOR REVIEW</div>
              <div className="admin-stat-value text-amber-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  submitted
                )}
              </div>
              <div className="admin-stat-sub">Awaiting clinical interpretation</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>TRIAGE STATUS</span>
              <span className="font-semibold text-amber-500">PENDING DOCTOR</span>
            </div>
          </div>

          {/* Card 4: Completed & Archived */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">COMPLETED & ARCHIVED</div>
              <div className="admin-stat-value text-emerald-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  completed
                )}
              </div>
              <div className="admin-stat-sub">Signed clinical review finalized</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>FINAL ARCHIVE</span>
              <span className="font-semibold text-emerald-500">REPORT GENERATED</span>
            </div>
          </div>
        </div>

        {/* Workspace Card */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          {/* Toolbar */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">SCREENING SESSIONS REGISTRY</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Standardized intake records and behavioral response states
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
                  aria-label="Search assessment sessions"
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
                  aria-label="Filter by assessment status"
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
                Loading assessment operational ledger…
              </div>
            ) : cases.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)]">
                No assessment sessions match the specified filters.
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>ASSESSMENT ID</th>
                    <th>PARTICIPANT / CHILD</th>
                    <th>CASE REFERENCE</th>
                    <th>ASSIGNED CLINICIAN</th>
                    <th>LATEST STATE</th>
                    <th>LOGGED AT</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {cases.map((c) => (
                    <tr key={c.id}>
                      <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                        {c.assessmentId ? `${c.assessmentId.slice(0, 8)}…` : "—"}
                      </td>
                      <td>
                        <div className="font-semibold text-[var(--admin-text-primary)]">
                          {c.childDisplayName || "Unspecified"}
                        </div>
                        <div className="text-[10px] text-[var(--admin-text-muted)] font-mono">
                          REF: {c.childReference || "—"}
                        </div>
                      </td>
                      <td className="font-mono text-[11px] text-[var(--admin-text-secondary)]">
                        {c.caseReference}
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
                        {c.createdAt ? formatDate(c.createdAt) : "—"}
                      </td>
                      <td className="text-right">
                        <Link
                          href={`/admin/cases/${c.id}`}
                          className="admin-btn-secondary h-[32px] px-3.5 inline-flex items-center text-xs font-semibold"
                        >
                          Dossier →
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
              Showing <span className="font-bold text-[var(--admin-text-primary)]">{cases.length}</span> assessment session record(s)
            </div>

            {cases.length >= pageSize && (
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="admin-btn-secondary h-[32px] px-3 text-xs disabled:opacity-50"
                >
                  Previous
                </button>
                <span className="font-mono text-xs text-[var(--admin-text-primary)] font-bold">
                  Page {page + 1}
                </span>
                <button
                  type="button"
                  onClick={() => setPage((p) => p + 1)}
                  className="admin-btn-secondary h-[32px] px-3 text-xs"
                >
                  Next
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
