"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminSearchInput } from "@/components/admin/AdminSearchInput";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { DoctorIcon, CloseIcon } from "@/components/admin/admin-icons";
import {
  identityApi,
  type AdminDoctorQueueItem,
  type PagedResult,
} from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";

const STATUS_OPTIONS = [
  { value: "ALL", label: "All Statuses" },
  { value: "PENDING", label: "Pending Review" },
  { value: "APPROVED", label: "Approved / Active" },
  { value: "SUSPENDED", label: "Suspended" },
  { value: "REJECTED", label: "Rejected" },
];

const DECISION_OPTIONS = [
  { value: "APPROVED", label: "Approved (Grant Clinical Review Rights)" },
  { value: "SUSPENDED", label: "Suspended (Temporarily Revoke Access)" },
  { value: "REJECTED", label: "Rejected (Deny Credentials)" },
  { value: "PENDING", label: "Pending (Keep in Verification Queue)" },
];

export default function AdminDoctorsPage() {
  const [data, setData] = useState<PagedResult<AdminDoctorQueueItem> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Filters
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("ALL");
  const [page, setPage] = useState(0);

  // Quick Decision Drawer state
  const [selectedDoctor, setSelectedDoctor] = useState<AdminDoctorQueueItem | null>(null);
  const [decisionStatus, setDecisionStatus] = useState<"APPROVED" | "REJECTED" | "SUSPENDED" | "PENDING">("APPROVED");
  const [decisionNotes, setDecisionNotes] = useState("");
  const [submittingDecision, setSubmittingDecision] = useState(false);
  const [drawerError, setDrawerError] = useState<string | null>(null);

  const loadDoctors = (targetPage = page) => {
    setLoading(true);
    identityApi
      .getAdminDoctorsQueue({
        search: search.trim() || undefined,
        status: status !== "ALL" ? status : undefined,
        page: targetPage,
        size: 20,
      })
      .then((res) => {
        setData(res);
        setError(null);
      })
      .catch((err) => setError(err.message || "Failed to load doctor verification queue"))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadDoctors(page);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [page, status]);

  const handleSearchSubmit = () => {
    setPage(0);
    loadDoctors(0);
  };

  const handleResetFilters = () => {
    setSearch("");
    setStatus("ALL");
    setPage(0);
    setLoading(true);
    identityApi
      .getAdminDoctorsQueue({
        page: 0,
        size: 20,
      })
      .then((res) => {
        setData(res);
        setError(null);
      })
      .catch((err) => setError(err.message || "Failed to load doctor verification queue"))
      .finally(() => setLoading(false));
  };

  const handleDecisionSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedDoctor) return;
    if (!decisionNotes.trim()) {
      setDrawerError("Administrative review notes are required.");
      return;
    }

    setSubmittingDecision(true);
    setDrawerError(null);
    try {
      await identityApi.reviewAdminDoctorVerification(selectedDoctor.id, {
        status: decisionStatus,
        notes: decisionNotes.trim(),
      });
      setSelectedDoctor(null);
      setDecisionNotes("");
      loadDoctors(page);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to record doctor verification decision";
      setDrawerError(msg);
    } finally {
      setSubmittingDecision(false);
    }
  };

  const totalDoctors = data?.totalElements ?? 0;
  const approvedDoctors = data?.items.filter((d) => d.doctorVerificationStatus === "APPROVED").length ?? 0;
  const pendingDoctors = data?.items.filter((d) => d.doctorVerificationStatus === "PENDING").length ?? 0;
  const suspendedDoctors = data?.items.filter((d) => d.doctorVerificationStatus === "SUSPENDED").length ?? 0;

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="CORE MANAGEMENT // CLINICAL STAFF"
        title="DOCTOR / MANAGEMENT"
        subtitle="Medical professional credentials, verification queue, and operational status"
      />

      <div className="p-4 sm:p-6 space-y-4 max-w-[1600px] w-full mx-auto">
        {/* Top Summary Metrics: 4 equal-height institutional KPI cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5 sm:gap-4">
          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">TOTAL REGISTERED</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : (
              <div className="admin-stat-value">{totalDoctors}</div>
            )}
            <div className="admin-stat-sub">Clinician applicant pool</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">ACTIVE / VERIFIED</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : (
              <div className="admin-stat-value">{approvedDoctors}</div>
            )}
            <div className="admin-stat-sub">Board-certified reviewers</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">PENDING VERIFICATION</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : (
              <div className="admin-stat-value">{pendingDoctors}</div>
            )}
            <div className="admin-stat-sub">Action required in queue</div>
          </div>

          <div className="admin-stat-card !h-[132px] sm:!h-[136px] flex flex-col justify-between !p-5">
            <span className="admin-stat-label">SUSPENDED / INACTIVE</span>
            {loading && !data ? (
              <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
            ) : (
              <div className="admin-stat-value">{suspendedDoctors}</div>
            )}
            <div className="admin-stat-sub">Restricted clinical access</div>
          </div>
        </div>

        {/* Filters & Search Toolbar: STRICTLY SAME SINGLE HORIZONTAL ROW */}
        <div className="admin-card !p-3 sm:!px-4">
          <div className="flex flex-row items-center justify-between gap-4 w-full">
            <div className="flex-1 max-w-md">
              <AdminSearchInput
                value={search}
                onChange={setSearch}
                onSubmit={handleSearchSubmit}
                placeholder="Search by name, email, or registration number..."
                size="md"
              />
            </div>

            <div className="flex items-center gap-2.5 shrink-0">
              <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider shrink-0">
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
                className="w-48 sm:w-52"
                aria-label="Filter clinicians by status"
              />
            </div>
          </div>
        </div>

        <AdminAlert error={error} onRetry={() => loadDoctors(page)} />

        {/* Doctor Table: FULLY DYNAMIC HEIGHT (Hugs content, zero artificial blank space) */}
        <div className="admin-card !p-0 overflow-hidden shadow-[var(--admin-shadow)]">
          {loading && !data ? (
            /* Skeleton Table Loading State */
            <div className="overflow-x-auto">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      DOCTOR NAME
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[12%] min-w-[120px]">
                      REGISTRATION #
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[16%] min-w-[140px]">
                      SPECIALTY
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      HOSPITAL AFFILIATION
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[10%] min-w-[110px]">
                      VERIFICATION
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[8%] min-w-[85px]">
                      STATUS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[8%] min-w-[95px]">
                      SUBMITTED
                    </th>
                    <th className="px-4 py-3 text-right text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] w-[16%] min-w-[200px]">
                      ACTIONS
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {[1, 2, 3].map((i) => (
                    <tr key={i} className="h-[68px] border-b border-[var(--admin-border-subtle)]">
                      <td className="px-4 py-3.5">
                        <div className="h-5 w-36 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-24 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-28 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-4 w-32 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-6 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-6 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5">
                        <div className="h-3.5 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                      </td>
                      <td className="px-4 py-3.5 text-right">
                        <div className="inline-flex gap-2">
                          <div className="h-8 w-18 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                          <div className="h-8 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : !data || data.items.length === 0 ? (
            /* Dedicated Empty State with Reset Filters */
            <div className="flex flex-col items-center justify-center p-12 text-center">
              <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                <DoctorIcon className="w-6 h-6" />
              </div>
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                No Clinicians Found
              </h3>
              <p className="text-xs text-[var(--admin-text-muted)] mt-1 max-w-sm">
                No clinician records match the specified search query or status criteria.
              </p>
              {(search.trim() || status !== "ALL") && (
                <button
                  type="button"
                  onClick={handleResetFilters}
                  className="admin-btn-secondary mt-4 h-8 px-3.5 text-xs font-semibold"
                >
                  Reset Filters
                </button>
              )}
            </div>
          ) : (
            /* Full Doctor Table (Dynamic Content Height) */
            <div className="overflow-x-auto">
              <table className="admin-table w-full">
                <thead>
                  <tr className="h-11">
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      DOCTOR NAME
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[12%] min-w-[120px]">
                      REGISTRATION #
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[16%] min-w-[140px]">
                      SPECIALTY
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[20%] min-w-[170px]">
                      HOSPITAL AFFILIATION
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[10%] min-w-[110px]">
                      VERIFICATION
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[8%] min-w-[85px]">
                      STATUS
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[8%] min-w-[95px]">
                      SUBMITTED
                    </th>
                    <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[16%] min-w-[200px]">
                      ACTIONS
                    </th>
                  </tr>
                </thead>
                <tbody>
                  {data.items.map((doc) => (
                    <tr
                      key={doc.id}
                      className="h-[68px] border-b border-[var(--admin-border-subtle)] hover:bg-[var(--admin-surface-hover)] transition-colors"
                    >
                      {/* Doctor Name Only (No redundant email) */}
                      <td className="px-4 py-3.5 align-middle">
                        <div className="text-[15px] sm:text-base font-semibold text-[var(--admin-text-primary)] leading-snug truncate max-w-[280px]" title={doc.displayName || "Unspecified Name"}>
                          {doc.displayName || "Unspecified Name"}
                        </div>
                      </td>
                      {/* Prominent Registration Number */}
                      <td className="px-4 py-3.5 align-middle font-mono text-sm font-semibold text-[var(--admin-text-primary)] tabular-nums">
                        {doc.medicalRegistrationNumber || "—"}
                      </td>
                      {/* Specialty */}
                      <td className="px-4 py-3.5 align-middle text-[13px] sm:text-sm text-[var(--admin-text-secondary)] font-medium">
                        {doc.specialty || "General Pediatrics"}
                      </td>
                      {/* Hospital Affiliation */}
                      <td className="px-4 py-3.5 align-middle text-[13px] sm:text-sm text-[var(--admin-text-secondary)]" title={doc.hospitalAffiliation || "Independent Practice"}>
                        <div className="truncate max-w-[240px]">
                          {doc.hospitalAffiliation || "Independent Practice"}
                        </div>
                      </td>
                      {/* Verification Status */}
                      <td className="px-4 py-3.5 align-middle">
                        <span
                          className={`h-[25px] px-2.5 text-[11px] font-semibold tracking-wider uppercase inline-flex items-center gap-1.5 rounded admin-badge ${
                            doc.doctorVerificationStatus === "APPROVED"
                              ? "admin-badge-success"
                              : doc.doctorVerificationStatus === "PENDING"
                              ? "admin-badge-warning"
                              : "admin-badge-error"
                          }`}
                        >
                          <span className="admin-badge-dot" />
                          {doc.doctorVerificationStatus}
                        </span>
                      </td>
                      {/* Account Status */}
                      <td className="px-4 py-3.5 align-middle">
                        <span
                          className={`h-[25px] px-2.5 text-[11px] font-semibold tracking-wider uppercase inline-flex items-center gap-1.5 rounded admin-badge ${
                            doc.active ? "admin-badge-success" : "admin-badge-neutral"
                          }`}
                        >
                          <span className="admin-badge-dot" />
                          {doc.active ? "ACTIVE" : "INACTIVE"}
                        </span>
                      </td>
                      {/* Submitted Date */}
                      <td className="px-4 py-3.5 align-middle text-xs text-[var(--admin-text-muted)] font-mono tabular-nums">
                        {formatDate(doc.verificationSubmittedAt)}
                      </td>
                      {/* Row Actions: Profile as Primary Action */}
                      <td className="px-4 py-3.5 align-middle text-right">
                        <div className="inline-flex items-center justify-end gap-2.5">
                          <Link
                            href={`/admin/doctors/${doc.id}`}
                            className="h-[36px] min-w-[100px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer shadow-sm"
                          >
                            <span>PROFILE</span>
                            <span aria-hidden="true">&rarr;</span>
                          </Link>
                          <button
                            type="button"
                            onClick={() => {
                              setSelectedDoctor(doc);
                              setDecisionStatus(
                                doc.doctorVerificationStatus === "PENDING"
                                  ? "APPROVED"
                                  : (doc.doctorVerificationStatus as any)
                              );
                              setDecisionNotes(doc.verificationNotes || "");
                            }}
                            className="h-[36px] min-w-[100px] px-3.5 text-[11px] font-bold uppercase tracking-wider rounded-[4px] border border-[var(--admin-secondary-border)] bg-[var(--admin-secondary-bg)] hover:bg-[var(--admin-secondary-hover)] text-[var(--admin-secondary-text)] inline-flex items-center justify-center transition-colors cursor-pointer shadow-sm"
                          >
                            REVIEW
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* Roster Workspace Footer (Directly below table rows, no artificial blank space) */}
          {data && data.items.length > 0 && (
            <div className="flex items-center justify-between px-4 py-3 border-t border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-muted)] font-mono">
              <div>
                Showing <strong className="text-[var(--admin-text-primary)]">{data.items.length}</strong>{" "}
                {data.items.length === 1 ? "clinician" : "clinicians"}
                {data.totalElements > data.items.length ? (
                  <> of <strong className="text-[var(--admin-text-primary)]">{data.totalElements}</strong> total records</>
                ) : null}
              </div>

              {data.totalPages > 1 && (
                <AdminPagination
                  page={data.page}
                  totalPages={data.totalPages}
                  totalElements={data.totalElements}
                  size={data.size}
                  onPageChange={setPage}
                  className="!border-0 !p-0 !bg-transparent"
                />
              )}
            </div>
          )}
        </div>
      </div>

      {/* Clinician Review & Decision Modal */}
      {selectedDoctor && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm">
          <div className="admin-card max-w-lg w-full !p-5 space-y-4 shadow-2xl border-[var(--admin-border-strong)]">
            <div className="admin-card-header pb-2.5 border-b border-[var(--admin-border)] flex items-start justify-between">
              <div>
                <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                  CLINICIAN CREDENTIAL REVIEW
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Dr. {selectedDoctor.displayName} ({selectedDoctor.email})
                </p>
              </div>
              <button
                type="button"
                onClick={() => setSelectedDoctor(null)}
                className="text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] p-1 cursor-pointer transition-colors"
                aria-label="Close dialog"
              >
                <CloseIcon className="w-4 h-4" />
              </button>
            </div>

            <div className="p-3.5 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded text-xs space-y-1.5 font-mono text-[var(--admin-text-secondary)]">
              <div>
                <span className="font-bold text-[var(--admin-text-primary)]">Medical Reg #:</span>{" "}
                {selectedDoctor.medicalRegistrationNumber || "Not recorded"}
              </div>
              <div>
                <span className="font-bold text-[var(--admin-text-primary)]">Specialty:</span>{" "}
                {selectedDoctor.specialty || "General Pediatrics"}
              </div>
              <div>
                <span className="font-bold text-[var(--admin-text-primary)]">Hospital:</span>{" "}
                {selectedDoctor.hospitalAffiliation || "Unspecified"}
              </div>
            </div>

            <AdminAlert error={drawerError} />

            <form onSubmit={handleDecisionSubmit} className="space-y-3.5 pt-1">
              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider">
                  Verification Decision
                </label>
                <AdminSelect
                  value={decisionStatus}
                  onChange={(val) => setDecisionStatus(val as any)}
                  options={DECISION_OPTIONS}
                  className="w-full"
                  size="md"
                  aria-label="Select clinician verification decision"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider">
                  Administrative Justification / Audit Notes
                </label>
                <textarea
                  rows={3}
                  value={decisionNotes}
                  onChange={(e) => setDecisionNotes(e.target.value)}
                  placeholder="Record verification check findings, license verification notes, or decision justification..."
                  className="admin-input w-full h-24 py-2 px-3 text-xs font-mono leading-relaxed resize-none"
                  required
                />
              </div>

              <div className="flex justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
                <button
                  type="button"
                  onClick={() => setSelectedDoctor(null)}
                  className="h-[40px] px-5 text-xs font-bold uppercase tracking-wider rounded border border-[var(--admin-secondary-border)] bg-[var(--admin-secondary-bg)] hover:bg-[var(--admin-secondary-hover)] text-[var(--admin-secondary-text)] transition-colors cursor-pointer"
                >
                  CANCEL
                </button>
                <button
                  type="submit"
                  className="h-[40px] px-6 text-xs font-bold uppercase tracking-wider rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] transition-colors cursor-pointer disabled:opacity-50 shadow-sm"
                  disabled={submittingDecision}
                >
                  {submittingDecision ? "RECORDING…" : "RECORD DECISION"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
