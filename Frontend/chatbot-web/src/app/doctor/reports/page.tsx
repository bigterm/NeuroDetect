"use client";

import { useEffect, useState, useCallback, useMemo } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { identityApi, type DoctorCaseSummary } from "@/lib/api/identity-client";
import { reportApi, type ReportSummary } from "@/lib/api/report-client";
import { formatDate } from "@/lib/utils/date";
import { ReportIcon, CheckIcon } from "@/components/admin/admin-icons";

const PAGE_SIZE = 15;

const STATUS_OPTIONS = [
  { value: "", label: "ALL STATUSES" },
  { value: "AVAILABLE", label: "AVAILABLE PDF" },
  { value: "GENERATING", label: "GENERATING" },
  { value: "FAILED", label: "FAILED" },
];

interface ReportWithCase extends ReportSummary {
  patientName?: string;
  assignmentCaseId?: string;
}

export default function DoctorReportsPage() {
  const [reports, setReports] = useState<ReportWithCase[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("");
  const [page, setPage] = useState(0);

  const loadReports = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const cases = await identityApi.getDoctorCases();
      const allReports: ReportWithCase[] = [];

      await Promise.all(cases.map(async (c) => {
        if (!c.clinicalCaseId) return;
        const caseRpts = await reportApi.getCaseReports(c.clinicalCaseId);
        caseRpts.forEach((r) => {
          allReports.push({
            ...r,
            patientName: c.childDisplayName,
            assignmentCaseId: c.caseId,
          });
        });
      }));

      // Sort newest first
      allReports.sort(
        (a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime()
      );
      setReports(allReports);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load clinical report archive";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadReports();
  }, [loadReports]);

  // Filtered reports
  const filteredReports = useMemo(() => {
    return reports.filter((r) => {
      const matchSearch =
        !search ||
        r.reportReference.toLowerCase().includes(search.toLowerCase()) ||
        r.caseReference.toLowerCase().includes(search.toLowerCase()) ||
        (r.patientName && r.patientName.toLowerCase().includes(search.toLowerCase()));
      const matchStatus = !statusFilter || r.status === statusFilter;
      return matchSearch && matchStatus;
    });
  }, [reports, search, statusFilter]);

  const totalReports = reports.length;
  const availableCount = reports.filter((r) => r.status === "AVAILABLE").length;
  const generatingCount = reports.filter((r) => r.status === "GENERATING" || r.status === "PENDING").length;
  const reviewedCount = reports.filter((r) => r.reportType === "CLINICIAN_REVIEWED_REPORT").length;

  const paginatedReports = useMemo(() => {
    const start = page * PAGE_SIZE;
    return filteredReports.slice(start, start + PAGE_SIZE);
  }, [filteredReports, page]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL WORKSPACE // REPORT ARCHIVE"
        title="CLINICAL / REPORTS"
        subtitle="Access and generate authorized diagnostic reports for assigned screening cases"
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadReports} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">TOTAL ARCHIVED REPORTS</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  totalReports
                )}
              </div>
              <div className="admin-stat-sub">Screening documentation files</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>STORAGE VAULT</span>
              <span className="text-emerald-500 font-semibold">• PERSISTED</span>
            </div>
          </div>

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

          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">CLINICIAN SIGN-OFFS</div>
              <div className="admin-stat-value text-blue-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  reviewedCount
                )}
              </div>
              <div className="admin-stat-sub">Formal clinical reviews signed</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>DIAGNOSTIC STATUS</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">REVIEWED</span>
            </div>
          </div>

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
              <div className="admin-stat-sub">PDF rendering in background</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ASYNCHRONOUS ENGINE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {generatingCount > 0 ? "PROCESSING" : "QUEUE EMPTY"}
              </span>
            </div>
          </div>
        </div>

        {/* Reports Ledger Card */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          {/* Toolbar */}
          <div className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">REPORT ARCHIVE LEDGER</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Official developmental evaluation documentation for assigned cases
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
                  placeholder="Filter by report ref, patient name…"
                  aria-label="Search clinical reports"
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
                  aria-label="Filter by report status"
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
                Loading report archive ledger…
              </div>
            ) : filteredReports.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-1">
                <div className="font-bold text-[var(--admin-text-primary)] uppercase">
                  {search || statusFilter ? "NO MATCHING REPORTS FOUND" : "NO REPORTS ARCHIVED"}
                </div>
                <p className="text-xs">
                  {search || statusFilter
                    ? "Try adjusting your search criteria."
                    : "Clinical reports generated from completed reviews will appear here."}
                </p>
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>REPORT REF</th>
                    <th>PATIENT NAME</th>
                    <th>CASE REF</th>
                    <th>DOCUMENT TYPE</th>
                    <th>CREATED AT</th>
                    <th>STATUS</th>
                    <th className="text-right">ACTIONS</th>
                  </tr>
                </thead>
                <tbody>
                  {paginatedReports.map((rpt) => (
                    <tr key={rpt.id}>
                      <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                        {rpt.reportReference}
                      </td>
                      <td className="font-semibold text-[var(--admin-text-primary)]">
                        {rpt.patientName ?? "Patient"}
                      </td>
                      <td className="font-mono text-xs text-[var(--admin-text-secondary)]">
                        {rpt.caseReference}
                      </td>
                      <td>
                        <span className="admin-badge admin-badge-neutral text-[10px]">
                          {rpt.reportType === "CLINICIAN_REVIEWED_REPORT"
                            ? "REVIEWED OPINION"
                            : "UNREVIEWED SUMMARY"}
                        </span>
                      </td>
                      <td className="text-xs font-mono text-[var(--admin-text-secondary)]">
                        {formatDate(rpt.createdAt)}
                      </td>
                      <td>
                        <span
                          className={`admin-badge ${
                            rpt.status === "AVAILABLE"
                              ? "admin-badge-success"
                              : rpt.status === "FAILED"
                              ? "admin-badge-danger"
                              : "admin-badge-warning"
                          }`}
                        >
                          <span className="w-1.5 h-1.5 rounded-full bg-current" />
                          {rpt.status}
                        </span>
                      </td>
                      <td className="text-right">
                        <div className="inline-flex items-center gap-1.5 justify-end">
                          {rpt.status === "AVAILABLE" ? (
                            <a
                              href={reportApi.getDownloadUrl(rpt.id)}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="admin-btn-primary h-8 px-3 text-xs inline-flex items-center gap-1 font-bold"
                            >
                              <span>PDF</span>
                              <span>↓</span>
                            </a>
                          ) : (
                            <Link
                              href={`/doctor/cases/${rpt.assignmentCaseId || rpt.caseId}`}
                              className="admin-btn-secondary h-8 px-2.5 text-xs font-semibold"
                            >
                              VIEW CASE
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
          {filteredReports.length > PAGE_SIZE && (
            <div className="pt-2 border-t border-[var(--admin-border)] flex items-center justify-between">
              <div className="text-xs text-[var(--admin-text-muted)] font-mono">
                Showing {Math.min(filteredReports.length, page * PAGE_SIZE + 1)}–
                {Math.min(filteredReports.length, (page + 1) * PAGE_SIZE)} of{" "}
                {filteredReports.length} reports
              </div>
              <AdminPagination
                page={page}
                totalPages={Math.ceil(filteredReports.length / PAGE_SIZE)}
                size={PAGE_SIZE}
                totalElements={filteredReports.length}
                onPageChange={setPage}
              />
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
