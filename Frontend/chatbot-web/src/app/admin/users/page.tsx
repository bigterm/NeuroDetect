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
  ShieldIcon,
  SearchIcon,
  AlertCircleIcon,
  CloseIcon,
  DoctorIcon,
  CaregiverIcon,
} from "@/components/admin/admin-icons";
import {
  identityApi,
  type AdminUserSummary,
  type PagedResult,
} from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";

const ROLE_OPTIONS = [
  { value: "ALL", label: "ALL ROLES" },
  { value: "ADMIN", label: "ADMINISTRATORS" },
  { value: "DOCTOR", label: "DOCTORS" },
  { value: "PARENT", label: "PARENTS / CAREGIVERS" },
];

const STATUS_OPTIONS = [
  { value: "ALL", label: "ALL STATES" },
  { value: "ACTIVE", label: "ACTIVE ONLY" },
  { value: "SUSPENDED", label: "SUSPENDED ONLY" },
];

export default function AdminUsersPage() {
  const [data, setData] = useState<PagedResult<AdminUserSummary> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Filters
  const [search, setSearch] = useState("");
  const [role, setRole] = useState("ALL");
  const [status, setStatus] = useState("ALL");
  const [page, setPage] = useState(0);
  const pageSize = 20;

  // Status mutation modal state
  const [selectedUser, setSelectedUser] = useState<AdminUserSummary | null>(null);
  const [actionReason, setActionReason] = useState("");
  const [submittingAction, setSubmittingAction] = useState(false);
  const [modalError, setModalError] = useState<string | null>(null);

  const loadUsers = useCallback(
    (targetPage = page) => {
      setLoading(true);
      setError(null);

      identityApi
        .getAdminUsers({
          search: search.trim() || undefined,
          role: role !== "ALL" ? role : undefined,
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
              : "Failed to load user accounts.";
          setError(safeMessage);
        })
        .finally(() => setLoading(false));
    },
    [search, role, status, page, pageSize]
  );

  useEffect(() => {
    loadUsers(page);
  }, [loadUsers, page]);

  const handleSearchSubmit = () => {
    setPage(0);
    loadUsers(0);
  };

  const handleResetFilters = () => {
    setSearch("");
    setRole("ALL");
    setStatus("ALL");
    setPage(0);
  };

  const handleStatusChangeSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedUser) return;
    if (!actionReason.trim()) {
      setModalError("Administrative justification is required for audit compliance.");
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
      loadUsers(page);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to update account status";
      setModalError(msg);
    } finally {
      setSubmittingAction(false);
    }
  };

  const totalUsers = data?.totalElements ?? 0;
  const users = data?.items ?? [];
  const totalPages = data?.totalPages ?? 0;

  // Real-time metric aggregations from current page + total metadata
  const adminCount = users.filter((u) => u.accountType === "ADMIN").length;
  const doctorCount = users.filter((u) => u.accountType === "DOCTOR").length;
  const parentCount = users.filter((u) => u.accountType === "PARENT").length;
  const suspendedCount = users.filter((u) => !u.active).length;

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="SYSTEM // ACCESS CONTROL"
        title="USER / DIRECTORY"
        subtitle="Manage authorized platform credentials, institutional roles, and access suspension states"
      />

      <div className="flex-1 flex flex-col p-4 sm:p-5 lg:p-6 space-y-4 max-w-[1600px] w-full mx-auto">
        {/* Top Summary Metrics: 4 Equal-Height Institutional KPI Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5 sm:gap-4 flex-shrink-0">
          {/* Card 1: Total Users */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>TOTAL IDENTITIES</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  LEDGER
                </span>
              </div>
              {loading && !data ? (
                <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value">{totalUsers}</div>
              )}
              <div className="admin-stat-sub">Registered platform credentials</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>AUTHENTICATION</span>
              <span className="text-[var(--admin-status-green)] font-semibold">
                &bull; 100% SECURED
              </span>
            </div>
          </div>

          {/* Card 2: Administrators */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>ADMINISTRATORS</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  TIER-1
                </span>
              </div>
              {loading && !data ? (
                <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value">{adminCount}</div>
              )}
              <div className="admin-stat-sub">Root administration authority</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>SYSTEM CONTROL</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                PROTECTED ACCESS
              </span>
            </div>
          </div>

          {/* Card 3: Clinicians */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>CLINICIANS</span>
                <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">
                  DOCTOR
                </span>
              </div>
              {loading && !data ? (
                <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value text-emerald-600 dark:text-emerald-400">
                  {doctorCount}
                </div>
              )}
              <div className="admin-stat-sub">Board-certified medical reviewers</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>CLINICAL REVIEWS</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                ACTIVE REVIEWERS
              </span>
            </div>
          </div>

          {/* Card 4: Caregivers / Suspended Status */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>CAREGIVERS</span>
                <span
                  className={`admin-badge text-[9px] font-mono tracking-wider ${
                    suspendedCount > 0 ? "admin-badge-warning" : "admin-badge-neutral"
                  }`}
                >
                  {suspendedCount > 0 ? `${suspendedCount} SUSPENDED` : "ALL ACTIVE"}
                </span>
              </div>
              {loading && !data ? (
                <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value">{parentCount}</div>
              )}
              <div className="admin-stat-sub">Family guardians &amp; portal accounts</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>PORTAL ACCESS</span>
              <span className="text-[var(--admin-status-green)] font-semibold">
                &bull; SYNCHRONIZED
              </span>
            </div>
          </div>
        </div>

        {/* Filter & Search Toolbar */}
        <div className="admin-card !p-3 sm:!p-4 border border-[var(--admin-border)] flex-shrink-0">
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
              <div className="flex items-center gap-1.5">
                <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono tracking-wider">
                  ROLE:
                </span>
                <AdminSelect
                  value={role}
                  onChange={(val) => {
                    setRole(val);
                    setPage(0);
                  }}
                  options={ROLE_OPTIONS}
                  size="md"
                  className="w-44 sm:w-48"
                  aria-label="Filter users by institutional role"
                />
              </div>

              <div className="flex items-center gap-1.5">
                <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono tracking-wider">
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
                  align="right"
                  className="w-40 sm:w-44"
                  aria-label="Filter users by account status"
                />
              </div>

              {(search.trim() || role !== "ALL" || status !== "ALL") && (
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

        <AdminAlert error={error} onRetry={() => loadUsers(page)} />

        {/* Users Table Workspace: Proportional & Dynamic */}
        <div className="flex-1 flex flex-col justify-between admin-card !p-0 overflow-hidden shadow-[var(--admin-shadow)] border border-[var(--admin-border)] bg-[var(--admin-surface)] min-h-[440px]">
          {loading && !data ? (
            /* Loading Table Skeleton */
            <div className="overflow-x-auto">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[22%] min-w-[180px]">
                      NAME / IDENTITY
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      EMAIL ADDRESS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[13%] min-w-[110px]">
                      ROLE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[18%] min-w-[150px]">
                      KEYCLOAK ID
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[100px]">
                      STATUS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[100px]">
                      CREATED AT
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[15%] min-w-[210px]">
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
                        <div className="h-6 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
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
                        <div className="inline-block h-8 w-44 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : error && users.length === 0 ? (
            /* Backend Request Failure */
            <div className="min-h-[320px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
              <div className="w-12 h-12 rounded-full bg-red-500/10 border border-red-500/30 flex items-center justify-center text-red-500 mb-3">
                <AlertCircleIcon className="w-6 h-6" />
              </div>
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                UNABLE TO LOAD USER DIRECTORY
              </h3>
              <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                {error || "User account records could not be retrieved. Please verify service health."}
              </p>
              <button
                type="button"
                onClick={() => loadUsers(page)}
                className="admin-btn-secondary mt-4 h-9 px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
              >
                RETRY
              </button>
            </div>
          ) : users.length === 0 ? (
            /* Search or Filter Empty vs Empty Database */
            search.trim() || role !== "ALL" || status !== "ALL" ? (
              <div className="min-h-[320px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                  <SearchIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO MATCHING USERS
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  No registered accounts match your current search or filter criteria.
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
              <div className="min-h-[320px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                  <UsersIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO USERS REGISTERED YET
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  User accounts will be populated upon initial sign-in and provisioning.
                </p>
              </div>
            )
          ) : (
            /* Populated Table with Refined Styling */
            <div className="overflow-x-auto flex-1">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[22%] min-w-[180px]">
                      NAME / IDENTITY
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      EMAIL ADDRESS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[13%] min-w-[110px]">
                      ROLE
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[18%] min-w-[150px]">
                      KEYCLOAK ID
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[100px]">
                      STATUS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[11%] min-w-[100px]">
                      CREATED AT
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[15%] min-w-[210px]">
                      ACTIONS
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                  {users.map((u) => {
                    const isAdmin = u.accountType === "ADMIN";
                    return (
                      <tr
                        key={u.id}
                        className="h-16 hover:bg-[var(--admin-surface-hover)] transition-colors group"
                      >
                        <td className="px-4 py-3.5 align-middle">
                          <div className="font-bold text-sm text-[var(--admin-text-primary)]">
                            {u.displayName || "Unspecified User"}
                          </div>
                          <div className="text-[11px] font-mono text-[var(--admin-text-muted)] tracking-wider uppercase mt-0.5">
                            ROLE: {u.accountType}
                          </div>
                        </td>
                        <td className="px-4 py-3.5 align-middle font-mono text-xs text-[var(--admin-text-secondary)]">
                          {u.email || "—"}
                        </td>
                        <td className="px-4 py-3.5 align-middle">
                          <span
                            className={`admin-badge text-[10px] font-mono ${
                              isAdmin
                                ? "admin-badge-neutral border-[var(--admin-border-strong)]"
                                : u.accountType === "DOCTOR"
                                ? "admin-badge-success"
                                : "admin-badge-neutral"
                            }`}
                          >
                            <span className="admin-badge-dot" />
                            {u.accountType}
                          </span>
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
                            className={`admin-badge text-[10px] font-mono ${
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
                            {isAdmin ? (
                              <button
                                type="button"
                                disabled
                                title="Administrators cannot deactivate their own active administrative account."
                                className="h-[36px] min-w-[100px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] border border-[var(--admin-border-subtle)] bg-[var(--admin-surface-subtle)] text-[var(--admin-text-muted)] opacity-50 cursor-not-allowed inline-flex items-center justify-center shadow-none"
                              >
                                SUSPEND
                              </button>
                            ) : (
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
                            )}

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
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}

          {/* Table Footer / Pagination */}
          {totalPages > 1 ? (
            <AdminPagination
              page={page}
              totalPages={totalPages}
              totalElements={totalUsers}
              size={pageSize}
              onPageChange={setPage}
            />
          ) : users.length > 0 ? (
            <div className="p-4 border-t border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-muted)] font-mono">
              Showing <span className="font-bold text-[var(--admin-text-primary)]">{users.length}</span> of{" "}
              <span className="font-bold text-[var(--admin-text-primary)]">{totalUsers}</span> registered user account{totalUsers === 1 ? "" : "s"}
            </div>
          ) : null}
        </div>
      </div>

      {/* Account Status Modal */}
      {selectedUser && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fade-in">
          <div className="admin-card max-w-md w-full space-y-4 !p-5 shadow-2xl border border-[var(--admin-border)]">
            <div className="admin-card-header pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h3
                  className={`admin-card-title text-sm font-bold uppercase tracking-wider ${
                    selectedUser.active ? "text-amber-600 dark:text-amber-400" : "text-emerald-600 dark:text-emerald-400"
                  }`}
                >
                  {selectedUser.active ? "SUSPEND USER ACCOUNT" : "REACTIVATE USER ACCOUNT"}
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] font-mono mt-0.5">
                  {selectedUser.email || selectedUser.displayName} ({selectedUser.accountType})
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSelectedUser(null)}
                className="text-xs text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] cursor-pointer p-1"
                aria-label="Close status modal"
              >
                ✕
              </button>
            </div>

            <div className="p-3.5 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded text-xs space-y-1.5 font-mono">
              <div className="flex justify-between">
                <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">User Identity:</span>
                <span className="font-bold text-[var(--admin-text-primary)]">
                  {selectedUser.displayName || selectedUser.email}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">System Role:</span>
                <span className="font-bold text-[var(--admin-text-primary)]">{selectedUser.accountType}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">Current State:</span>
                <span className={selectedUser.active ? "text-emerald-600 dark:text-emerald-400 font-bold" : "text-red-500 font-bold"}>
                  {selectedUser.active ? "ACTIVE" : "SUSPENDED"}
                </span>
              </div>
            </div>

            <p className="text-xs text-[var(--admin-text-secondary)] leading-relaxed">
              {selectedUser.active
                ? "Suspending this account immediately prevents authentication across all institutional portals. Clinical records and screening data remain intact."
                : "Reactivating this account restores full authentication permissions for the designated institutional role."}
            </p>

            <AdminAlert error={modalError} />

            <form onSubmit={handleStatusChangeSubmit} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                  Administrative Justification <span className="text-red-500">*</span>
                </label>
                <textarea
                  rows={2}
                  value={actionReason}
                  onChange={(e) => setActionReason(e.target.value)}
                  placeholder="Record operational rationale for immutable audit logging..."
                  className="admin-input w-full h-auto py-2 px-3 text-xs font-mono"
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
                  className={`h-[40px] px-5 text-xs font-bold uppercase tracking-wider rounded inline-flex items-center justify-center transition-colors cursor-pointer disabled:opacity-50 shadow-sm ${
                    selectedUser.active
                      ? "border border-amber-500/40 bg-amber-500/10 hover:bg-amber-500/20 text-amber-600 dark:text-amber-400"
                      : "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)]"
                  }`}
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
