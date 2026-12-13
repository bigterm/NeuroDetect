"use client";

import { useEffect, useState, use, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { caseApi, type CaseDetail, type CaseStatus } from "@/lib/api/case-client";
import { reportApi, type ReportSummary } from "@/lib/api/report-client";
import { reviewApi, type ClinicalReviewDetail } from "@/lib/api/review-client";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { formatDateTime } from "@/lib/utils/date";

const ALLOWED_TRANSITIONS: Record<CaseStatus, CaseStatus[]> = {
  SUBMITTED: ["AWAITING_ASSIGNMENT", "CLOSED"],
  AWAITING_ASSIGNMENT: ["ASSIGNED", "CLOSED"],
  ASSIGNED: ["UNDER_REVIEW", "CLOSED"],
  UNDER_REVIEW: ["REVIEW_COMPLETED", "CLOSED"],
  REVIEW_COMPLETED: ["CLOSED"],
  CLOSED: [],
};

export default function AdminCaseDetailPage({
  params,
}: {
  params: Promise<{ caseId: string }>;
}) {
  const { caseId } = use(params);
  const [caseRecord, setCaseRecord] = useState<CaseDetail | null>(null);
  const [reports, setReports] = useState<ReportSummary[]>([]);
  const [review, setReview] = useState<ClinicalReviewDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Status update state
  const [targetStatus, setTargetStatus] = useState<CaseStatus | "">("");
  const [reason, setReason] = useState("");
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [updateError, setUpdateError] = useState<string | null>(null);
  const [updateSuccess, setUpdateSuccess] = useState<string | null>(null);

  const loadData = useCallback(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      caseApi.getCaseDetail(caseId),
      reportApi.getCaseReports(caseId).catch(() => [] as ReportSummary[]),
      reviewApi.getReviewByCase(caseId).catch(() => null),
    ])
      .then(([cd, rep, rev]) => {
        setCaseRecord(cd);
        setReports(rep);
        setReview(rev);
      })
      .catch((err) => setError(err.message || "Failed to load case detail"))
      .finally(() => setLoading(false));
  }, [caseId]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleStatusUpdate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!caseRecord || !targetStatus) return;
    if (!reason.trim()) {
      setUpdateError("Administrative justification is required.");
      return;
    }

    setUpdatingStatus(true);
    setUpdateError(null);
    setUpdateSuccess(null);

    try {
      const updated = await caseApi.updateCaseStatus(caseRecord.id, {
        targetStatus,
        reason: reason.trim(),
        expectedVersion: caseRecord.version,
      });
      setCaseRecord(updated);
      setUpdateSuccess(`Case status transitioned to ${targetStatus}.`);
      setTargetStatus("");
      setReason("");
      loadData();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to update case status";
      setUpdateError(msg);
    } finally {
      setUpdatingStatus(false);
    }
  };

  const allowedNextStatuses: CaseStatus[] = caseRecord
    ? ALLOWED_TRANSITIONS[caseRecord.status] ?? []
    : [];

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="CLINICAL OPERATIONS // CASE DOSSIER"
        title={caseRecord ? caseRecord.caseReference : "CASE RECORD"}
        subtitle={`System Case ID: ${caseId}`}
        actions={
          <Link href="/admin/cases" className="admin-btn-secondary">
            &larr; Back to Cases
          </Link>
        }
      />

      <div className="p-3 sm:p-4 space-y-3 max-w-[1500px] w-full">
        {loading ? (
          <div className="p-8 text-center text-xs text-[var(--admin-text-muted)] font-mono uppercase tracking-wider">
            Loading case dossier&hellip;
          </div>
        ) : error || !caseRecord ? (
          <AdminAlert error={error || "Case record not found."} />
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-3">
            {/* Left 2 Cols: Clinical Overview & Timeline */}
            <div className="lg:col-span-2 space-y-3">
              {/* Primary Metadata Card */}
              <div className="admin-card">
                <div className="admin-card-header">
                  <h2 className="admin-card-title">CASE METADATA</h2>
                  <span
                    className={`admin-badge ${
                      caseRecord.status === "REVIEW_COMPLETED"
                        ? "admin-badge-success"
                        : caseRecord.status === "AWAITING_ASSIGNMENT"
                        ? "admin-badge-warning"
                        : "admin-badge-neutral"
                    }`}
                  >
                    <span className="admin-badge-dot" />
                    {caseRecord.status}
                  </span>

                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs font-mono">
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">PARTICIPANT / CHILD</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {caseRecord.childDisplayName || "Unspecified"}
                    </span>
                    <span className="text-[10px] text-[var(--admin-text-muted)] block mt-0.5">
                      REF: {caseRecord.childReference || "—"}
                    </span>
                  </div>

                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">ASSIGNED CLINICIAN</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {caseRecord.assignedDoctorName ? `Dr. ${caseRecord.assignedDoctorName}` : "Unassigned"}
                    </span>
                    <span className="text-[10px] text-[var(--admin-text-muted)] block mt-0.5">
                      {caseRecord.assignedDoctorName ? "Certified Reviewer" : "Pending Assignment"}
                    </span>
                  </div>

                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">SCREENING ASSESSMENT ID</span>
                    <span className="text-xs font-bold text-[var(--admin-text-primary)] break-all">
                      {caseRecord.assessmentId}
                    </span>
                  </div>

                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">SUBMISSION REFERENCE</span>
                    <span className="text-xs font-bold text-[var(--admin-text-primary)] font-mono">
                      {caseRecord.submissionReference}
                    </span>
                  </div>
                </div>

                <div className="mt-6 pt-4 border-t border-[var(--admin-border)] flex items-center justify-between text-xs text-[var(--admin-text-muted)] font-mono">
                  <span>Created: {formatDateTime(caseRecord.createdAt)}</span>
                  <span>Version: #{caseRecord.version}</span>
                </div>
              </div>

              {/* Status History Timeline */}
              <div className="admin-card">
                <div className="admin-card-header">
                  <h2 className="admin-card-title">STATUS TRANSITION AUDIT TRAIL</h2>
                  <span className="text-xs text-[var(--admin-text-muted)] font-mono">
                    {caseRecord.history?.length ?? 0} transitions
                  </span>
                </div>

                {!caseRecord.history || caseRecord.history.length === 0 ? (
                  <p className="text-xs text-[var(--admin-text-muted)] py-4 text-center">
                    No transition history recorded yet.
                  </p>
                ) : (
                  <div className="admin-table-container">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>TIMESTAMP</th>
                          <th>FROM</th>
                          <th>TO</th>
                          <th>CHANGED BY</th>
                          <th>JUSTIFICATION</th>
                        </tr>
                      </thead>
                      <tbody>
                        {caseRecord.history.map((h) => (
                          <tr key={h.id}>
                            <td className="font-mono text-xs text-[var(--admin-text-muted)] tabular-nums">
                              {formatDateTime(h.createdAt)}
                            </td>
                            <td>
                              <span className="admin-badge admin-badge-neutral text-[10px]">
                                {h.fromStatus || "START"}
                              </span>
                            </td>
                            <td>
                              <span className="admin-badge admin-badge-neutral text-[10px]">
                                {h.toStatus}
                              </span>
                            </td>
                            <td className="font-mono text-xs text-[var(--admin-text-secondary)]">
                              {h.changedBy?.slice(0, 16)}&hellip;
                            </td>
                            <td className="text-xs text-[var(--admin-text-secondary)] max-w-xs truncate">
                              {h.reason || "—"}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>

              {/* Associated Clinical Reports */}
              <div className="admin-card">
                <div className="admin-card-header">
                  <h2 className="admin-card-title">ASSOCIATED REPORTS</h2>
                  <span className="text-xs text-[var(--admin-text-muted)] font-mono">
                    {reports.length} generated
                  </span>
                </div>

                {reports.length === 0 ? (
                  <p className="text-xs text-[var(--admin-text-muted)] py-4 text-center">
                    No clinical reports generated for this case yet.
                  </p>
                ) : (
                  <div className="admin-table-container">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>REPORT REF</th>
                          <th>TYPE</th>
                          <th>STATUS</th>
                          <th>GENERATED AT</th>
                          <th className="text-right">ACTION</th>
                        </tr>
                      </thead>
                      <tbody>
                        {reports.map((r) => (
                          <tr key={r.id}>
                            <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                              {r.reportReference}
                            </td>
                            <td className="text-xs">{r.reportType}</td>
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
                                {r.status}
                              </span>
                            </td>
                            <td className="text-xs text-[var(--admin-text-muted)] font-mono tabular-nums">
                              {r.generatedAt ? formatDateTime(r.generatedAt) : "—"}
                            </td>
                            <td className="text-right">
                              {r.status === "AVAILABLE" ? (
                                <a
                                  href={reportApi.getDownloadUrl(r.id)}
                                  target="_blank"
                                  rel="noopener noreferrer"
                                  className="admin-btn-secondary text-[11px] h-7 px-2.5"
                                >
                                  Download PDF
                                </a>
                              ) : (
                                <span className="text-xs text-[var(--admin-text-muted)]">—</span>
                              )}
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </div>

            {/* Right Col: Administrative Status Control */}
            <div className="space-y-3">
              <div className="admin-card">
                <div className="admin-card-header">
                  <h3 className="admin-card-title">STATUS TRANSITION</h3>
                </div>

                {updateSuccess && (
                  <div className="mb-4 p-3 rounded border border-emerald-500/30 bg-emerald-500/10 text-emerald-400 text-xs">
                    {updateSuccess}
                  </div>
                )}
                <AdminAlert error={updateError} className="mb-3" />

                {allowedNextStatuses.length === 0 ? (
                  <p className="text-xs text-[var(--admin-text-muted)]">
                    This case is in final state (<strong>{caseRecord.status}</strong>). No further transitions allowed.
                  </p>
                ) : (
                  <form onSubmit={handleStatusUpdate} className="space-y-3">
                    <div className="space-y-1">
                      <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)]">
                        Target State
                      </label>
                      <AdminSelect
                        value={targetStatus}
                        onChange={(val) => setTargetStatus(val as CaseStatus)}
                        options={[
                          { value: "", label: "-- Select Next State --" },
                          ...allowedNextStatuses.map((s) => ({ value: s, label: s })),
                        ]}
                        className="w-full"
                        size="md"
                      />
                    </div>

                    <div className="space-y-1">
                      <label className="text-xs uppercase font-bold text-[var(--admin-text-muted)]">
                        Administrative Rationale
                      </label>
                      <textarea
                        rows={3}
                        value={reason}
                        onChange={(e) => setReason(e.target.value)}
                        placeholder="State clinical or workflow reason for status transition..."
                        className="admin-input w-full h-auto py-2"
                        required
                      />
                    </div>

                    <button
                      type="submit"
                      disabled={updatingStatus || !targetStatus}
                      className="admin-btn-primary w-full"
                    >
                      {updatingStatus ? "Transitioning..." : "Apply Status Transition"}
                    </button>
                  </form>
                )}
              </div>

              {/* Quick Assignment Link */}
              <div className="admin-card">
                <h3 className="admin-card-title mb-2">CLINICAL ASSIGNMENT</h3>
                <p className="text-xs text-[var(--admin-text-secondary)] mb-4">
                  Current doctor: <strong>{caseRecord.assignedDoctorName ? `Dr. ${caseRecord.assignedDoctorName}` : "None"}</strong>
                </p>
                <Link
                  href={`/admin/assignments`}
                  className="admin-btn-secondary w-full text-center"
                >
                  Manage Assignments &rarr;
                </Link>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
