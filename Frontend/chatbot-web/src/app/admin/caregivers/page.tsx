"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  UsersIcon,
  SearchIcon,
  AlertCircleIcon,
  CloseIcon,
  CaregiverIcon,
} from "@/components/admin/admin-icons";
import {
  identityApi,
  type AdminUserSummary,
  type PagedResult,
} from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";

const STATUS_OPTIONS = [
  { value: "ALL", label: "All Statuses" },
  { value: "ACTIVE", label: "Active Only" },
  { value: "SUSPENDED", label: "Suspended Only" },
];

export default function AdminCaregiversPage() {
  const [data, setData] = useState<PagedResult<AdminUserSummary> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Filters
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("ALL");
  const [page, setPage] = useState(0);
  const pageSize = 20;

  // Status mutation modal state
  const [selectedUser, setSelectedUser] = useState<AdminUserSummary | null>(null);
  const [actionReason, setActionReason] = useState("");
  const [submittingAction, setSubmittingAction] = useState(false);
  const [modalError, setModalError] = useState<string | null>(null);

  const loadCaregivers = useCallback(
    (targetPage = page) => {
      setLoading(true);
      setError(null);

      identityApi
        .getAdminUsers({
          role: "PARENT",
          search: search.trim() || undefined,
          status: status !== "ALL" ? status : undefined,
          page: targetPage,
          size: pageSize,
        })
        .then((res) => {
          setData(res);
        })
        .catch((err) => {
          const safeMessage =
            err instanceof Error && err.message
              ? err.message
              : "Failed to load caregiver records.";
          setError(safeMessage);
        })
        .finally(() => setLoading(false));
    },
    [search, status, page, pageSize]
  );

  useEffect(() => {
    loadCaregivers(page);
  }, [loadCaregivers, page]);

  const handleSearchSubmit = () => {
    setPage(0);
    loadCaregivers(0);
  };

  const handleResetFilters = () => {
    setSearch("");
    setStatus("ALL");
    setPage(0);
  };

  const handleStatusChangeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedUser) return;
    if (!actionReason.trim()) {
      setModalError("Administrative justification is required.");
      return;
    }

    setSubmittingAction(true);
    setModalError(null);

    const nextActiveState = !selectedUser.active;

    try {
      await identityApi.updateAdminUserStatus(selectedUser.id, {
        active: nextActiveState,
        reason: actionReason.trim(),
      });

      setSelectedUser(null);
      setActionReason("");
      loadCaregivers(page);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to update account status";
      setModalError(msg);
    } finally {
      setSubmittingAction(false);
    }
  };

  const totalCaregivers = data?.totalElements ?? 0;
  const caregivers = data?.items ?? [];
  const activeCount = caregivers.filter((u) => u.active).length;
  const suspendedCount = caregivers.filter((u) => !u.active).length;
  const totalPages = data?.totalPages ?? 0;

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="CORE MANAGEMENT // CAREGIVERS"
        title="CAREGIVER / DIRECTORY"
        subtitle="Manage registered family guardians, portal accounts, and child linkage permissions"
      />

      <div className="p-4 sm:p-6 space-y-4 max-w-[1600px] w-full mx-auto">
        {/* Top Summary Metrics: 4 equal-height institutional KPI cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5 sm:gap-4">
          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">TOTAL CAREGIVERS</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
            ) : (
              <div className="admin-stat-value">{totalCaregivers}</div>
            )}
            <div className="admin-stat-sub">Parent &amp; guardian pool</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">ACTIVE GUARDIANS</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
            ) : (
              <div className="admin-stat-value text-emerald-600 dark:text-emerald-400">
                {activeCount}
              </div>
            )}
            <div className="admin-stat-sub">Screening consent enabled</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">PORTAL ACCESS</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
            ) : (
              <div className="admin-stat-value">{activeCount}</div>
            )}
            <div className="admin-stat-sub">Identity ledger synchronized</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">SUSPENDED / INACTIVE</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : error ? (
              <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
            ) : (
              <div className="admin-stat-value text-red-600 dark:text-red-400">
                {suspendedCount}
              </div>
            )}
            <div className="admin-stat-sub">Access temporarily withheld</div>
          </div>
        </div>

        {/* Filter & Search Toolbar */}
        <div className="admin-card !p-3 sm:!p-4 border border-[var(--admin-border)]">
          <div className="flex flex-col sm:flex-row gap-3 sm:gap-4 items-stretch sm:items-center justify-between">
            <div className="flex-1 max-w-md">
              <AdminSearchInput
                value={search}
                onChange={setSearch}
                onSubmit={handleSearchSubmit}
                placeholder="Search by name, email, or Keycloak ID..."
                size="md"
              />
            </div>

            <div className="flex items-center gap-2.5 flex-wrap">
              <span className="text-xs uppercase font-bold text-[var(--admin-text-muted)] font-mono tracking-wider">
                STATUS:
              </span>
              <AdminSelect
                value={status}
                onChange={(val) => {
                  setStatus(val);
                  setPage(0);
                }}
                options={STATUS_OPTIONS}
                size="md"
                className="w-48 sm:w-52"
                aria-label="Filter caregiver accounts by status"
              />
              {(search.trim() || status !== "ALL") && (
                <button
                  type="button"
                  onClick={handleResetFilters}
                  className="admin-btn-secondary h-[42px] px-3.5 text-xs font-bold uppercase tracking-wider cursor-pointer"
                >
                  Clear Filters
                </button>
              )}
            </div>
          </div>
        </div>

        <AdminAlert error={error} onRetry={() => loadCaregivers(page)} />

        {/* Caregiver Table Workspace: DYNAMIC HEIGHT & CANONICAL STATES */}
        <div className="admin-card !p-0 overflow-hidden shadow-[var(--admin-shadow)] border border-[var(--admin-border)] bg-[var(--admin-surface)]">
          {loading && !data ? (
            /* STATE A — LOADING: Structured Skeleton Table */
            <div className="overflow-x-auto">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[24%] min-w-[200px]">
                      CAREGIVER NAME
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[22%] min-w-[180px]">
                      EMAIL ADDRESS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      KEYCLOAK ID
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[110px]">
                      ACCOUNT STATE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[110px]">
                      REGISTERED DATE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[12%] min-w-[200px]">
                      ACTIONS
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {[1, 2, 3].map((i) => (
                    <tr key={i} className="h-16 border-b border-[var(--admin-border-subtle)]">
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-36 bg-[var(--admin-border-subtle)] animate-pulse rounded mb-1" />
                        <div className="h-3 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-32 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-28 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-6 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-3.5 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5 text-right">
                        <div className="inline-block h-7 w-28 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : error && caregivers.length === 0 ? (
            /* STATE E — BACKEND REQUEST FAILURE */
            <div className="min-h-[300px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
              <div className="w-12 h-12 rounded-full bg-red-500/10 border border-red-500/30 flex items-center justify-center text-red-500 mb-3">
                <AlertCircleIcon className="w-6 h-6" />
              </div>
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                UNABLE TO LOAD CAREGIVER DIRECTORY
              </h3>
              <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                {error || "Caregiver account records could not be retrieved. Please verify service health."}
              </p>
              <button
                type="button"
                onClick={() => loadCaregivers(page)}
                className="admin-btn-secondary mt-4 h-9 px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
              >
                RETRY
              </button>
            </div>
          ) : caregivers.length === 0 ? (
            /* STATE C & D: Filter Empty vs Genuine Empty Database */
            search.trim() || status !== "ALL" ? (
              /* STATE D — SEARCH OR FILTER RETURNS ZERO MATCHES */
              <div className="min-h-[300px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                  <SearchIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO MATCHING CAREGIVERS
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  No caregiver accounts match your current search or filter criteria.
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
              /* STATE C — DATABASE EMPTY (ZERO CAREGIVERS) */
              <div className="min-h-[300px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                  <CaregiverIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO CAREGIVERS REGISTERED YET
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  Family guardian accounts will appear here once registered through the patient portal.
                </p>
              </div>
            )
          ) : (
            /* STATE B — DATA LOADED: Clean Dynamic Table with No Empty Void */
            <div className="overflow-x-auto">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[24%] min-w-[200px]">
                      CAREGIVER NAME
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[22%] min-w-[180px]">
                      EMAIL ADDRESS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      KEYCLOAK ID
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[110px]">
                      ACCOUNT STATE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[110px]">
                      REGISTERED DATE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[12%] min-w-[200px]">
                      ACTIONS
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                  {caregivers.map((u) => (
                    <tr
                      key={u.id}
                      className="h-16 hover:bg-[var(--admin-surface-hover)] transition-colors group"
                    >
                      <td className="px-4 py-3.5 align-middle">
                        <div className="font-bold text-sm text-[var(--admin-text-primary)]">
                          {u.displayName || "Unspecified Guardian"}
                        </div>
                        <div className="text-[11px] font-mono text-[var(--admin-text-muted)] tracking-wider uppercase mt-0.5">
                          ROLE: {u.accountType || "PARENT"}
                        </div>
                      </td>
                      <td className="px-4 py-3.5 align-middle font-mono text-xs text-[var(--admin-text-secondary)]">
                        {u.email || "—"}
                      </td>
                      <td className="px-4 py-3.5 align-middle font-mono text-xs text-[var(--admin-text-muted)]">
                        {u.keycloakSubject ? (
                          <span title={u.keycloakSubject}>
                            {u.keycloakSubject.slice(0, 16)}&hellip;
                          </span>
                        ) : (
                          "—"
                        )}
                      </td>
                      <td className="px-4 py-3.5 align-middle">
                        <span
                          className={`admin-badge ${
                            u.active ? "admin-badge-success" : "admin-badge-error"
                          }`}
                        >
                          <span className="admin-badge-dot" />
                          {u.active ? "ACTIVE" : "SUSPENDED"}
                        </span>
                      </td>
                      <td className="px-4 py-3.5 align-middle text-xs text-[var(--admin-text-muted)] font-mono tabular-nums">
                        {formatDate(u.createdAt)}
                      </td>
                      <td className="px-4 py-3.5 align-middle text-right">
                        <div className="inline-flex items-center justify-end gap-2.5">
                          <button
                            type="button"
                            onClick={() => {
                              setSelectedUser(u);
                              setActionReason("");
                              setModalError(null);
                            }}
                            className={`h-[36px] min-w-[100px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] border border-[var(--admin-secondary-border)] bg-[var(--admin-secondary-bg)] hover:bg-[var(--admin-secondary-hover)] inline-flex items-center justify-center transition-colors cursor-pointer shadow-sm ${
                              u.active
                                ? "text-amber-600 hover:text-amber-700 dark:text-amber-400 dark:hover:text-amber-300"
                                : "text-emerald-600 hover:text-emerald-700 dark:text-emerald-400 dark:hover:text-emerald-300"
                            }`}
                          >
                            {u.active ? "SUSPEND" : "REACTIVATE"}
                          </button>
                          <Link
                            href={`/admin/users/${u.id}`}
                            className="h-[36px] min-w-[100px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer shadow-sm"
                          >
                            <span>PROFILE</span>
                            <span aria-hidden="true">&rarr;</span>
                          </Link>
                        </div>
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
              totalElements={totalCaregivers}
              size={pageSize}
              onPageChange={setPage}
            />
          ) : totalCaregivers > 0 && !loading && !error ? (
            <div className="px-4 py-3 border-t border-[var(--admin-border-subtle)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-muted)] font-mono flex items-center justify-between">
              <div>
                Showing <strong className="text-[var(--admin-text-primary)]">{caregivers.length}</strong> of{" "}
                <strong className="text-[var(--admin-text-primary)]">{totalCaregivers}</strong> registered caregiver account{totalCaregivers === 1 ? "" : "s"}
              </div>
            </div>
          ) : null}
        </div>
      </div>

      {/* Suspend / Reactivate Modal */}
      {selectedUser && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/75 backdrop-blur-sm animate-fadeIn">
          <div className="admin-card max-w-md w-full space-y-4 !p-6 shadow-2xl border border-[var(--admin-border-strong)] bg-[var(--admin-surface)]">
            <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                {selectedUser.active ? "SUSPEND CAREGIVER ACCOUNT" : "REACTIVATE CAREGIVER ACCOUNT"}
              </h3>
              <button
                type="button"
                onClick={() => setSelectedUser(null)}
                className="w-6 h-6 flex items-center justify-center rounded text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] hover:bg-[var(--admin-surface-hover)] transition-colors cursor-pointer"
                aria-label="Close modal"
              >
                <CloseIcon className="w-3.5 h-3.5" />
              </button>
            </div>

            <div className="p-3 rounded border border-[var(--admin-border-subtle)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-secondary)]">
              <span className="font-bold text-[var(--admin-text-primary)]">Target Guardian: </span>
              <strong>{selectedUser.displayName || "Unspecified"}</strong> ({selectedUser.email || "No email"})
            </div>

            <AdminAlert error={modalError} />

            <form onSubmit={handleStatusChangeSubmit} className="space-y-4 pt-1">
              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold tracking-wider text-[var(--admin-text-muted)] font-mono">
                  Administrative Reason (Required)
                </label>
                <textarea
                  rows={3}
                  value={actionReason}
                  onChange={(e) => setActionReason(e.target.value)}
                  placeholder="Record policy or clinical justification for account status change..."
                  className="admin-input w-full h-auto py-2 px-3 text-xs font-mono resize-none focus:ring-1 focus:ring-[var(--admin-focus)]"
                  required
                />
              </div>

              <div className="flex justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
                <button
                  type="button"
                  onClick={() => setSelectedUser(null)}
                  className="admin-btn-secondary h-[40px] px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
                  disabled={submittingAction}
                >
                  CANCEL
                </button>
                <button
                  type="submit"
                  className={
                    selectedUser.active
                      ? "admin-btn-secondary text-amber-600 dark:text-amber-400 border-amber-500/40 hover:bg-amber-500/10 h-[40px] px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
                      : "admin-btn-primary h-[40px] px-5 text-xs font-bold uppercase tracking-wider cursor-pointer shadow-sm"
                  }
                  disabled={submittingAction}
                >
                  {submittingAction
                    ? "UPDATING…"
                    : selectedUser.active
                    ? "CONFIRM SUSPENSION"
                    : "CONFIRM REACTIVATION"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
