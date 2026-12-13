"use client";

import { useEffect, useState, useCallback } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  AuditIcon,
  ShieldIcon,
  SearchIcon,
  AlertCircleIcon,
  CheckIcon,
} from "@/components/admin/admin-icons";
import { formatDateTime } from "@/lib/utils/date";
import {
  identityApi,
  type AdminAuditEventSummary,
  type PagedResult,
} from "@/lib/api/identity-client";

const EVENT_TYPES = [
  { value: "ALL", label: "ALL EVENTS" },
  { value: "CASE_ACCESSED", label: "CASE_ACCESSED" },
  { value: "CASE_ACCESS_GRANTED", label: "CASE_ACCESS_GRANTED" },
  { value: "CASE_ACCESS_REVOKED", label: "CASE_ACCESS_REVOKED" },
  { value: "DOCTOR_VERIFICATION_DECIDED", label: "DOCTOR_VERIFICATION_DECIDED" },
  { value: "DOCTOR_ONBOARDING_SUBMITTED", label: "DOCTOR_ONBOARDING_SUBMITTED" },
  { value: "UNVERIFIED_DOCTOR_ACCESS_BLOCKED", label: "UNVERIFIED_DOCTOR_ACCESS_BLOCKED" },
  { value: "USER_STATUS_UPDATED", label: "USER_STATUS_UPDATED" },
  { value: "CONSENT_RECORDED", label: "CONSENT_RECORDED" },
  { value: "ASSESSMENT_STARTED", label: "ASSESSMENT_STARTED" },
];

const OUTCOMES = [
  { value: "ALL", label: "ALL OUTCOMES" },
  { value: "SUCCESS", label: "SUCCESS" },
  { value: "BLOCKED", label: "BLOCKED" },
  { value: "APPROVED", label: "APPROVED" },
  { value: "REJECTED", label: "REJECTED" },
  { value: "ACTIVATED", label: "ACTIVATED" },
  { value: "SUSPENDED", label: "SUSPENDED" },
];

export default function AdminAuditPage() {
  const [data, setData] = useState<PagedResult<AdminAuditEventSummary>>({
    items: [],
    page: 0,
    size: 50,
    totalElements: 0,
    totalPages: 0,
  });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Filters
  const [eventType, setEventType] = useState("ALL");
  const [outcome, setOutcome] = useState("ALL");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);

  // Detail Modal
  const [selectedEvent, setSelectedEvent] = useState<AdminAuditEventSummary | null>(null);
  const [copiedPayload, setCopiedPayload] = useState(false);

  const loadAuditEvents = useCallback(
    (targetPage = page) => {
      setLoading(true);
      setError(null);

      identityApi
        .getAdminAuditEvents({
          eventType: eventType !== "ALL" ? eventType : undefined,
          outcome: outcome !== "ALL" ? outcome : undefined,
          search: search.trim() || undefined,
          page: targetPage,
          size: 50,
        })
        .then((res) => {
          setData(res);
        })
        .catch((err) => {
          const safeMsg =
            err instanceof Error && err.message
              ? err.message
              : "Failed to load audit logs from immutable store.";
          setError(safeMsg);
        })
        .finally(() => setLoading(false));
    },
    [eventType, outcome, search, page]
  );

  useEffect(() => {
    loadAuditEvents(page);
  }, [loadAuditEvents, page]);

  const handleSearchSubmit = () => {
    setPage(0);
    loadAuditEvents(0);
  };

  const handleResetFilters = () => {
    setSearch("");
    setEventType("ALL");
    setOutcome("ALL");
    setPage(0);
  };

  const handleCopyPayload = () => {
    if (!selectedEvent?.detailsJson) return;
    navigator.clipboard.writeText(selectedEvent.detailsJson);
    setCopiedPayload(true);
    setTimeout(() => setCopiedPayload(false), 2000);
  };

  const totalEvents = data.totalElements;
  const events = data.items;
  const totalPages = data.totalPages;

  // Real-time metric aggregations from current loaded batch
  const securityActionCount = events.filter((e) =>
    e.eventType.includes("ACCESS") || e.eventType.includes("STATUS")
  ).length;
  const successCount = events.filter(
    (e) => e.outcome === "SUCCESS" || e.outcome === "APPROVED" || e.outcome === "ACTIVATED"
  ).length;
  const blockedCount = events.filter(
    (e) => e.outcome === "BLOCKED" || e.outcome === "REJECTED" || e.outcome === "SUSPENDED"
  ).length;

  return (
    <div className="flex-1 flex flex-col min-h-0 lg:h-screen lg:max-h-screen lg:overflow-hidden">
      <AdminHeader
        eyebrow="SYSTEM // AUDIT TRAIL"
        title="SYSTEM / AUDIT"
        subtitle="Cryptographically verifiable, immutable ledger of administrative and security events"
      />

      <div className="flex-1 flex flex-col min-h-0 p-3 sm:p-4 lg:p-5 space-y-3 sm:space-y-3.5 max-w-[1600px] w-full mx-auto lg:overflow-hidden">
        {/* Top Summary Metrics: 4 Equal-Height Institutional KPI Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-3 flex-shrink-0">
          {/* Card 1: Total Audit Events */}
          <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>TOTAL AUDIT EVENTS</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  LEDGER
                </span>
              </div>
              {loading && events.length === 0 ? (
                <div className="h-7 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value text-xl sm:text-2xl">{totalEvents}</div>
              )}
              <div className="admin-stat-sub text-[10px]">Cryptographically logged events</div>
            </div>
            <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>CHAIN INTEGRITY</span>
              <span className="text-[var(--admin-status-green)] font-semibold">
                &bull; APPEND-ONLY
              </span>
            </div>
          </div>

          {/* Card 2: Security & Access Actions */}
          <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>SECURITY &amp; ACCESS</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  AUTH
                </span>
              </div>
              {loading && events.length === 0 ? (
                <div className="h-7 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value text-xl sm:text-2xl">{securityActionCount}</div>
              )}
              <div className="admin-stat-sub text-[10px]">Clinical grant &amp; role events</div>
            </div>
            <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>AUTHORIZATION</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                ROLE MONITORED
              </span>
            </div>
          </div>

          {/* Card 3: Success Verified */}
          <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>VERIFIED SUCCESS</span>
                <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">
                  PASSED
                </span>
              </div>
              {loading && events.length === 0 ? (
                <div className="h-7 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value text-xl sm:text-2xl text-emerald-600 dark:text-emerald-400">
                  {successCount}
                </div>
              )}
              <div className="admin-stat-sub text-[10px]">Permitted institutional actions</div>
            </div>
            <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>EXECUTION</span>
              <span className="text-[var(--admin-status-green)] font-semibold">
                &bull; VALIDATED
              </span>
            </div>
          </div>

          {/* Card 4: Anomalies / Blocked Actions */}
          <div className="admin-stat-card !h-[105px] sm:!h-[110px] flex flex-col justify-between !p-3.5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>BLOCKED / ANOMALIES</span>
                <span
                  className={`admin-badge text-[9px] font-mono tracking-wider ${
                    blockedCount > 0 ? "admin-badge-warning" : "admin-badge-neutral"
                  }`}
                >
                  {blockedCount > 0 ? `${blockedCount} BLOCKED` : "ZERO BLOCKS"}
                </span>
              </div>
              {loading && events.length === 0 ? (
                <div className="h-7 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : error ? (
                <div className="admin-stat-value text-[var(--admin-text-muted)]">&mdash;</div>
              ) : (
                <div className="admin-stat-value text-xl sm:text-2xl text-amber-500 dark:text-amber-400">
                  {blockedCount}
                </div>
              )}
              <div className="admin-stat-sub text-[10px]">Restricted or rejected events</div>
            </div>
            <div className="pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ZERO TRUST</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                BARRIERS ACTIVE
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
                placeholder="Filter by actor, target ID, or event code..."
                size="md"
              />
            </div>

            <div className="flex items-center gap-2.5 flex-wrap">
              <div className="flex items-center gap-1.5">
                <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono tracking-wider">
                  EVENT:
                </span>
                <AdminSelect
                  value={eventType}
                  onChange={(val) => {
                    setEventType(val);
                    setPage(0);
                  }}
                  options={EVENT_TYPES}
                  size="md"
                  className="w-52 sm:w-56"
                  aria-label="Filter audit logs by event type"
                />
              </div>

              <div className="flex items-center gap-1.5">
                <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono tracking-wider">
                  OUTCOME:
                </span>
                <AdminSelect
                  value={outcome}
                  onChange={(val) => {
                    setOutcome(val);
                    setPage(0);
                  }}
                  options={OUTCOMES}
                  size="md"
                  align="right"
                  className="w-40 sm:w-44"
                  aria-label="Filter audit logs by execution outcome"
                />
              </div>

              {(search.trim() || eventType !== "ALL" || outcome !== "ALL") && (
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

        <AdminAlert error={error} onRetry={() => loadAuditEvents(page)} />

        {/* Audit Table Workspace: Strictly constrained to viewport with internal vertical scrolling */}
        <div className="flex-1 min-h-0 flex flex-col justify-between admin-card !p-0 overflow-hidden shadow-[var(--admin-shadow)] border border-[var(--admin-border)] bg-[var(--admin-surface)]">
          {loading && events.length === 0 ? (
            /* Loading Table Skeleton */
            <div className="admin-table-container flex-1 min-h-0 overflow-y-auto overflow-x-auto border-none rounded-none shadow-none">
              <table className="admin-table w-full">
                <thead className="sticky top-0 z-10 bg-[var(--admin-surface-subtle)] shadow-sm">
                  <tr className="h-10 border-b border-[var(--admin-border)]">
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[20%] min-w-[180px]">
                      TIMESTAMP
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[22%] min-w-[180px]">
                      EVENT TYPE
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[18%] min-w-[150px]">
                      ACTOR SUBJECT
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[18%] min-w-[150px]">
                      TARGET
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[12%] min-w-[110px]">
                      OUTCOME
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-right w-[10%] min-w-[90px]">
                      INSPECT
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {[1, 2, 3, 4, 5].map((i) => (
                    <tr key={i} className="h-12 border-b border-[var(--admin-border-subtle)]">
                      <td className="px-4 py-2.5">
                        <div className="h-3.5 w-36 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-2.5">
                        <div className="h-3.5 w-32 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-2.5">
                        <div className="h-3.5 w-28 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-2.5">
                        <div className="h-3.5 w-24 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-2.5">
                        <div className="h-5 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-2.5 text-right">
                        <div className="inline-block h-7 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : error && events.length === 0 ? (
            /* Backend Request Failure */
            <div className="min-h-[320px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
              <div className="w-12 h-12 rounded-full bg-red-500/10 border border-red-500/30 flex items-center justify-center text-red-500 mb-3">
                <AlertCircleIcon className="w-6 h-6" />
              </div>
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                UNABLE TO LOAD AUDIT LOGS
              </h3>
              <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                {error || "Audit event store is temporarily unreachable. Please retry."}
              </p>
              <button
                type="button"
                onClick={() => loadAuditEvents(page)}
                className="admin-btn-secondary mt-4 h-9 px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
              >
                RETRY
              </button>
            </div>
          ) : events.length === 0 ? (
            /* Search or Filter Empty vs Empty Database */
            search.trim() || eventType !== "ALL" || outcome !== "ALL" ? (
              <div className="min-h-[320px] flex flex-col items-center justify-center p-8 sm:p-12 text-center">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                  <SearchIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO MATCHING AUDIT RECORDS
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  No security or administrative events match your current query filters.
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
                  <AuditIcon className="w-6 h-6" />
                </div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  NO AUDIT EVENTS RECORDED YET
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                  Immutable security events will appear here once administrative or clinical actions occur.
                </p>
              </div>
            )
          ) : (
            /* Populated Table with Sticky Header and Internal Scroll */
            <div className="admin-table-container flex-1 min-h-0 overflow-y-auto overflow-x-auto border-none rounded-none shadow-none">
              <table className="admin-table w-full">
                <thead className="sticky top-0 z-10 bg-[var(--admin-surface-subtle)] shadow-sm">
                  <tr className="h-10 border-b border-[var(--admin-border)]">
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[20%] min-w-[180px]">
                      TIMESTAMP
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[22%] min-w-[180px]">
                      EVENT TYPE
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[18%] min-w-[150px]">
                      ACTOR SUBJECT
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[18%] min-w-[150px]">
                      TARGET
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-left w-[12%] min-w-[110px]">
                      OUTCOME
                    </th>
                    <th className="px-4 py-2.5 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] text-right w-[10%] min-w-[90px]">
                      INSPECT
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                  {events.map((e) => {
                    const isSuccess =
                      e.outcome === "SUCCESS" || e.outcome === "APPROVED" || e.outcome === "ACTIVATED";
                    const isError =
                      e.outcome === "BLOCKED" || e.outcome === "REJECTED" || e.outcome === "SUSPENDED";

                    return (
                      <tr
                        key={e.id}
                        className="h-12 hover:bg-[var(--admin-surface-hover)] transition-colors group"
                      >
                        <td className="px-4 py-2 align-middle text-[11px] font-mono text-[var(--admin-text-muted)] tabular-nums whitespace-nowrap">
                          {formatDateTime(e.occurredAt)}
                        </td>
                        <td className="px-4 py-2 align-middle">
                          <div className="font-bold text-xs text-[var(--admin-text-primary)] font-mono">
                            {e.eventType}
                          </div>
                        </td>
                        <td className="px-4 py-2 align-middle font-mono text-xs text-[var(--admin-text-secondary)]">
                          {e.actorSubject ? (
                            <span title={e.actorSubject}>
                              {e.actorSubject.slice(0, 16)}&hellip;
                            </span>
                          ) : (
                            "—"
                          )}
                        </td>
                        <td className="px-4 py-2 align-middle font-mono text-xs text-[var(--admin-text-muted)]">
                          {e.targetType ? `${e.targetType}:${e.targetId?.slice(0, 8) || "—"}` : "—"}
                        </td>
                        <td className="px-4 py-2 align-middle">
                          <span
                            className={`admin-badge text-[10px] font-mono ${
                              isSuccess
                                ? "admin-badge-success"
                                : isError
                                ? "admin-badge-error"
                                : "admin-badge-neutral"
                            }`}
                          >
                            <span className="admin-badge-dot" />
                            {e.outcome}
                          </span>
                        </td>
                        <td className="px-4 py-2 align-middle text-right">
                          <button
                            type="button"
                            onClick={() => setSelectedEvent(e)}
                            className="h-[30px] px-3 text-[10px] font-bold uppercase tracking-wider rounded border border-[var(--admin-secondary-border)] bg-[var(--admin-secondary-bg)] hover:bg-[var(--admin-secondary-hover)] text-[var(--admin-text-primary)] inline-flex items-center justify-center transition-colors cursor-pointer shadow-sm"
                          >
                            DETAILS
                          </button>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}

          {/* Table Footer / Pagination — Fixed anchor at bottom of card */}
          {totalPages > 1 ? (
            <div className="flex-shrink-0 border-t border-[var(--admin-border)]">
              <AdminPagination
                page={page}
                totalPages={totalPages}
                totalElements={totalEvents}
                size={50}
                onPageChange={setPage}
              />
            </div>
          ) : events.length > 0 ? (
            <div className="p-3 border-t border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-muted)] font-mono flex-shrink-0">
              Showing <span className="font-bold text-[var(--admin-text-primary)]">{events.length}</span> of{" "}
              <span className="font-bold text-[var(--admin-text-primary)]">{totalEvents}</span> immutable audit record{totalEvents === 1 ? "" : "s"}
            </div>
          ) : null}
        </div>
      </div>

      {/* JSON Payload Inspection Modal */}
      {selectedEvent && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fade-in">
          <div className="admin-card max-w-2xl w-full space-y-4 !p-5 shadow-2xl border border-[var(--admin-border)]">
            <div className="admin-card-header pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h3 className="admin-card-title text-sm font-bold uppercase tracking-wider font-mono">
                  {selectedEvent.eventType}
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] font-mono mt-0.5 tabular-nums">
                  ID: {selectedEvent.id} &middot; {formatDateTime(selectedEvent.occurredAt)}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSelectedEvent(null)}
                className="text-xs text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] cursor-pointer p-1"
                aria-label="Close audit event inspector"
              >
                ✕
              </button>
            </div>

            <div className="grid grid-cols-2 gap-3 font-mono text-xs">
              <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                <span className="text-[10px] uppercase font-bold text-[var(--admin-text-muted)] block mb-1">
                  Actor Subject:
                </span>
                <span className="text-[var(--admin-text-primary)] font-bold break-all text-[11px]">
                  {selectedEvent.actorSubject}
                </span>
              </div>
              <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                <span className="text-[10px] uppercase font-bold text-[var(--admin-text-muted)] block mb-1">
                  Outcome Status:
                </span>
                <span
                  className={`font-bold text-[11px] ${
                    selectedEvent.outcome === "SUCCESS" || selectedEvent.outcome === "APPROVED"
                      ? "text-emerald-600 dark:text-emerald-400"
                      : "text-red-500"
                  }`}
                >
                  {selectedEvent.outcome}
                </span>
              </div>
              <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                <span className="text-[10px] uppercase font-bold text-[var(--admin-text-muted)] block mb-1">
                  Target Entity:
                </span>
                <span className="text-[var(--admin-text-primary)] font-bold text-[11px]">
                  {selectedEvent.targetType || "—"}
                </span>
              </div>
              <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                <span className="text-[10px] uppercase font-bold text-[var(--admin-text-muted)] block mb-1">
                  Target Identifier:
                </span>
                <span className="text-[var(--admin-text-primary)] font-bold font-mono text-[11px]">
                  {selectedEvent.targetId || "—"}
                </span>
              </div>
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <span className="text-[11px] font-bold font-mono text-[var(--admin-text-muted)] uppercase">
                  Event Payload JSON:
                </span>
                <button
                  type="button"
                  onClick={handleCopyPayload}
                  className="text-[11px] font-mono text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)] cursor-pointer"
                >
                  {copiedPayload ? "✓ Copied" : "Copy JSON"}
                </button>
              </div>
              <pre className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded text-[11px] font-mono text-[var(--admin-text-secondary)] overflow-x-auto max-h-56 whitespace-pre-wrap">
                {selectedEvent.detailsJson || "{}"}
              </pre>
            </div>

            <div className="flex justify-end pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setSelectedEvent(null)}
                className="admin-btn-secondary h-[40px] px-6 text-xs font-bold uppercase tracking-wider cursor-pointer"
              >
                CLOSE INSPECTOR
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
