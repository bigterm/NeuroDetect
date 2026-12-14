"use client";

import { useEffect, useState, useMemo, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { caseApi } from "@/lib/api/case-client";
import { reportApi, type ReportSummary } from "@/lib/api/report-client";
import { ReportIcon } from "@/components/admin/admin-icons";
import { formatDateTime } from "@/lib/utils/date";

interface ReportTableRow {
  report: ReportSummary;
  caseRef: string;
  childName?: string | null;
}

export default function AdminReportsPage() {
  const [reportRows, setReportRows] = useState<ReportTableRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [retryingId, setRetryingId] = useState<string | null>(null);

  const loadReports = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [casesRes, adminReports] = await Promise.all([
        caseApi.getAdminCases({ size: 100 }),
        typeof reportApi.listAdminReports === "function"
          ? reportApi.listAdminReports().catch(() => null)
          : Promise.resolve(null),
      ]);
      const caseMap = new Map(
        (casesRes.items || []).map((c) => [c.id, c]),
      );
      const rows: ReportTableRow[] = [];

      if (adminReports && adminReports.length > 0) {
        for (const r of adminReports) {
          const matchedCase = caseMap.get(r.caseId);
          rows.push({
            report: r,
            caseRef: matchedCase?.caseReference ?? r.caseId.slice(0, 8).toUpperCase(),
            childName: matchedCase?.childDisplayName ?? null,
          });
        }
      } else {
        await Promise.all(
          (casesRes.items || []).map(async (c) => {
            try {
              const reps = await reportApi.getCaseReports(c.id);
              reps.forEach((r) => {
                rows.push({
                  report: r,
                  caseRef: c.caseReference,
                  childName: c.childDisplayName,
                });
              });
            } catch {
              // Case might have no reports
            }
          }),
        );
      }

      // Sort by newest generated
      rows.sort(
        (a, b) =>
          new Date(b.report.createdAt).getTime() - new Date(a.report.createdAt).getTime()
      );
      setReportRows(rows);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load report directory";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadReports();
  }, [loadReports]);

  const availableCount = reportRows.filter((r) => r.report.status === "AVAILABLE").length;
  const generatingCount = reportRows.filter((r) => r.report.status === "GENERATING").length;
  const failedCount = reportRows.filter((r) => r.report.status === "FAILED").length;

  const filteredRows = useMemo(() => {
    return reportRows.filter((r) => {
      const term = search.toLowerCase();
      const matchesSearch =
        !search.trim() ||
        r.report.reportReference.toLowerCase().includes(term) ||
        r.caseRef.toLowerCase().includes(term) ||
        (r.childName && r.childName.toLowerCase().includes(term));

      const matchesStatus = !statusFilter || r.report.status === statusFilter;
      return matchesSearch && matchesStatus;
    });
  }, [reportRows, search, statusFilter]);

  const handleRetry = async (reportId: string) => {
    setRetryingId(reportId);
    try {
      await reportApi.retryReport(reportId);
      await loadReports();
    } catch {
      // Retry failed
    } finally {
      setRetryingId(null);
    }
  };

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OPERATIONS // ARCHIVES"
        title="REPORT / VAULT"
        subtitle="Clinical diagnostic reports, assessment summaries, and document download registry"
        actions={
          <button
            type="button"
            onClick={loadReports}
            disabled={loading}
            className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
          >
            <ReportIcon className="w-4 h-4 text-inherit" />
            <span>{loading ? "REFRESHING…" : "REFRESH ARCHIVE"}</span>
          </button>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadReports} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Total Reports */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">TOTAL ARCHIVED REPORTS</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  reportRows.length
                )}
              </div>
              <div className="admin-stat-sub">Archived diagnostic documents</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>STORAGE VAULT</span>
              <span className="text-emerald-500 font-semibold">• PERSISTED</span>
            </div>
          </div>

          {/* Card 2: Available PDFs */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">AVAILABLE PDFS</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  availableCount
                )}
              </div>
              <div className="admin-stat-sub">Ready for clinician download</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>PDF GENERATION</span>
              <span className="font-semibold text-emerald-500">READY</span>
            </div>
          </div>

          {/* Card 3: Generating Queue */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">GENERATING QUEUE</div>
              <div className="admin-stat-value text-amber-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  generatingCount
                )}
              </div>
              <div className="admin-stat-sub">PDF rendering in progress</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ASYNCHRONOUS PIPELINE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {generatingCount > 0 ? "PROCESSING" : "QUEUE EMPTY"}
              </span>
            </div>
          </div>

          {/* Card 4: Failed Jobs */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">FAILED JOBS</div>
              <div className={`admin-stat-value ${failedCount > 0 ? "text-red-500" : "text-[var(--admin-text-primary)]"}`}>
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  failedCount
                )}
              </div>
              <div className="admin-stat-sub">Eligible for manual retry</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>RESILIENCY</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {failedCount === 0 ? "NOMINAL" : "RETRY REQUIRED"}
              </span>
            </div>
          </div>
        </div>

        {/* Workspace Card */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          {/* Toolbar */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">REPORT ARCHIVE LEDGER</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Official clinical diagnostic documentation records
              </p>
            </div>

            <div className="flex flex-wrap items-center gap-2.5">
              <div className="flex-1 min-w-[280px] sm:min-w-[340px] max-w-md">
                <AdminSearchInput
                  value={search}
                  onChange={setSearch}
                  placeholder="Filter by report ref, case ref..."
                  aria-label="Search clinical reports"
                />
              </div>

              <div className="w-full sm:w-48">
                <AdminSelect
                  value={statusFilter}
                  onChange={setStatusFilter}
                  options={[
                    { value: "", label: "ALL STATUSES" },
                    { value: "AVAILABLE", label: "AVAILABLE" },
                    { value: "GENERATING", label: "GENERATING" },
                    { value: "FAILED", label: "FAILED" },
                  ]}
                  aria-label="Filter by report status"
                />
              </div>

              {(search || statusFilter) && (
                <button
                  type="button"
                  onClick={() => {
                    setSearch("");
                    setStatusFilter("");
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
                Querying institutional report archives…
              </div>
            ) : filteredRows.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)]">
                {reportRows.length === 0
                  ? "No clinical reports currently recorded in repository."
                  : "No clinical reports match the specified criteria."}
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>REPORT REFERENCE</th>
                    <th>CASE REF / PATIENT</th>
                    <th>REPORT TYPE</th>
                    <th>VERSION</th>
                    <th>STATUS</th>
                    <th>GENERATED AT</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {filteredRows.map(({ report: r, caseRef, childName }) => (
                    <tr key={r.id}>
                      <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                        {r.reportReference}
                      </td>
                      <td>
                        <div className="font-semibold text-[var(--admin-text-primary)]">
                          {caseRef}
                        </div>
                        <div className="text-[10px] text-[var(--admin-text-muted)] font-mono">
                          {childName || "—"}
                        </div>
                      </td>
                      <td className="text-xs">
                        <span className="admin-badge admin-badge-neutral text-[10px]">
                          <span className="admin-badge-dot" />
                          {r.reportType}
                        </span>
                      </td>
                      <td className="font-mono text-xs text-[var(--admin-text-secondary)]">
                        v{r.reportVersion}
                      </td>
                      <td>
                        <span
                          className={`admin-badge ${
                            r.status === "AVAILABLE"
                              ? "admin-badge-success"
                              : r.status === "GENERATING"
                              ? "admin-badge-warning"
                              : "admin-badge-error"
                          }`}
                        >
                          <span className="admin-badge-dot" />
                          {r.status}
                        </span>
                      </td>
                      <td className="text-xs text-[var(--admin-text-muted)] font-mono tabular-nums">
                        {r.generatedAt ? formatDateTime(r.generatedAt) : "Pending"}
                      </td>
                      <td className="text-right">
                        {r.status === "AVAILABLE" ? (
                          <div className="inline-flex items-center gap-2">
                            <span
                              className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]"
                              title="DPDP privacy policy restricts raw child PDF downloads to assigned Doctors and Caregivers"
                            >
                              DPDP PROTECTED
                            </span>
                            <Link
                              href={`/admin/cases/${r.caseId}`}
                              className="admin-btn-secondary h-[32px] px-3 inline-flex items-center text-xs font-semibold"
                            >
                              View Case →
                            </Link>
                          </div>
                        ) : (
                          <button
                            type="button"
                            onClick={() => handleRetry(r.id)}
                            disabled={retryingId === r.id}
                            className="admin-btn-secondary h-[32px] px-3.5 inline-flex items-center text-xs font-semibold"
                          >
                            {retryingId === r.id ? "Retrying…" : "Retry"}
                          </button>
                        )}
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
              Showing <span className="font-bold text-[var(--admin-text-primary)]">{filteredRows.length}</span> of{" "}
              <span className="font-bold text-[var(--admin-text-primary)]">{reportRows.length}</span> diagnostic clinical report(s)
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
