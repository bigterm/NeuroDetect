"use client";

import { useCallback, useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { caseApi, type CaseDetail, type CaseStatus } from "@/lib/api/case-client";
import { reportApi, type ReportSummary } from "@/lib/api/report-client";
import { reviewApi, type ClinicalReviewDetail } from "@/lib/api/review-client";
import { formatDate } from "@/lib/utils/date";
import {
  ReviewIcon,
  ReportIcon,
  AssessmentIcon,
  ShieldIcon,
  CheckIcon,
} from "@/components/admin/admin-icons";

function getStatusBadge(status: CaseStatus) {
  switch (status) {
    case "SUBMITTED":
      return { label: "SUBMITTED", badgeClass: "admin-badge-neutral" };
    case "AWAITING_ASSIGNMENT":
      return { label: "AWAITING CLINICIAN", badgeClass: "admin-badge-warning" };
    case "ASSIGNED":
      return { label: "ASSIGNED TO DOCTOR", badgeClass: "admin-badge-neutral" };
    case "UNDER_REVIEW":
      return { label: "UNDER REVIEW", badgeClass: "admin-badge-warning" };
    case "REVIEW_COMPLETED":
      return { label: "REVIEW COMPLETED", badgeClass: "admin-badge-success" };
    case "CLOSED":
      return { label: "FINALIZED", badgeClass: "admin-badge-neutral" };
    default:
      return { label: status, badgeClass: "admin-badge-neutral" };
  }
}

export default function ParentCaseDetailPage({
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
  const [generatingReport, setGeneratingReport] = useState(false);

  const loadCase = useCallback(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      caseApi.getCaseDetail(caseId),
      reportApi.getCaseReports(caseId).catch(() => []),
      reviewApi.getReviewByCase(caseId).catch(() => null),
    ])
      .then(([detail, rpts, rev]) => {
        setCaseRecord(detail);
        setReports(rpts);
        setReview(rev);
      })
      .catch((err) => setError(err.message || "Failed to load case details"))
      .finally(() => setLoading(false));
  }, [caseId]);

  useEffect(() => {
    loadCase();
  }, [loadCase]);

  async function handleGenerateReport() {
    if (!caseRecord) return;
    setGeneratingReport(true);
    try {
      const rpt = await reportApi.generateReport({
        caseId: caseRecord.id,
        assessmentId: caseRecord.assessmentId,
        reportType: "UNREVIEWED_ASSESSMENT_SUMMARY",
      });
      setReports((prev) => [rpt, ...prev.filter((r) => r.id !== rpt.id)]);
      if (rpt.status === "AVAILABLE") {
        window.open(reportApi.getDownloadUrl(rpt.id), "_blank");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to generate report summary");
    } finally {
      setGeneratingReport(false);
    }
  }

  const badge = caseRecord ? getStatusBadge(caseRecord.status) : null;
  const releasedReport = reports.find(
    (r) => r.reportType === "CLINICIAN_REVIEWED_REPORT" && r.status === "AVAILABLE"
  );

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL RECORDS // CASE FILE"
        title={caseRecord?.caseReference ? `${caseRecord.caseReference} / CASE` : "CASE / DETAILS"}
        subtitle="Clinical screening intake, assigned review status, and authorized diagnostic reports"
        actions={
          <div className="flex items-center gap-2.5">
            {caseRecord?.assignedDoctorName && (
              <Link
                href={`/parent/messages?caseId=${caseRecord.id}`}
                className="admin-btn-primary h-[44px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs"
              >
                <span>MESSAGE DOCTOR</span>
              </Link>
            )}
            <Link
              href="/parent/cases"
              className="admin-btn-secondary h-[44px] min-w-[150px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs"
            >
              <span>← ALL CASES</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full max-w-5xl mx-auto min-w-0">
        <AdminAlert error={error} onRetry={loadCase} />

        {loading ? (
          <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading case records and clinical status…
          </div>
        ) : caseRecord && (
          <div className="space-y-4">
            {/* Top Overview Strip */}
            <div className="admin-card !p-5 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
              <div>
                <div className="flex items-center gap-2.5">
                  <h2 className="text-xl font-bold text-[var(--admin-text-primary)]">
                    {caseRecord.caseReference || `Case #${caseRecord.id.slice(0, 8)}`}
                  </h2>
                  {badge && (
                    <span className={`admin-badge ${badge.badgeClass}`}>
                      <span className="w-1.5 h-1.5 rounded-full bg-current" />
                      {badge.label}
                    </span>
                  )}
                </div>
                <p className="text-xs text-[var(--admin-text-muted)] font-mono mt-1">
                  Participant: {caseRecord.childDisplayName || caseRecord.childReference || caseRecord.submissionReference} • Created: {formatDate(caseRecord.createdAt)}
                </p>
              </div>

              {releasedReport ? (
                <a
                  href={reportApi.getDownloadUrl(releasedReport.id)}
                  target="_blank"
                  rel="noreferrer"
                  className="admin-btn-primary h-10 px-5 text-xs font-bold uppercase tracking-wider inline-flex items-center justify-center gap-2 self-start sm:self-auto"
                >
                  <ReportIcon className="w-4 h-4 text-inherit" />
                  <span>DOWNLOAD APPROVED REPORT</span>
                </a>
              ) : (
                <button
                  type="button"
                  disabled={generatingReport}
                  onClick={handleGenerateReport}
                  className="admin-btn-secondary h-10 px-5 text-xs font-bold uppercase tracking-wider inline-flex items-center justify-center gap-2 self-start sm:self-auto disabled:opacity-50"
                >
                  <ReportIcon className="w-4 h-4 text-inherit" />
                  <span>{generatingReport ? "GENERATING…" : "SUMMARY REPORT"}</span>
                </button>
              )}
            </div>

            {/* Two-Column Clinical Breakdown */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              {/* Left Column: Case Information */}
              <div className="admin-card space-y-4">
                <h3 className="admin-card-title text-sm font-bold uppercase border-b border-[var(--admin-border)] pb-2">
                  CASE SPECIFICATIONS
                </h3>

                <div className="space-y-3 text-xs">
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] uppercase font-mono block">
                      CASE ID
                    </span>
                    <span className="font-mono font-bold text-[var(--admin-text-primary)]">
                      {caseRecord.id}
                    </span>
                  </div>

                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] uppercase font-mono block">
                      LINKED ASSESSMENT ID
                    </span>
                    <span className="font-mono text-[var(--admin-text-secondary)]">
                      {caseRecord.assessmentId}
                    </span>
                  </div>

                  <div className="pt-2 border-t border-[var(--admin-border-subtle)]">
                    <span className="text-[var(--admin-text-muted)] text-[10px] uppercase font-mono block">
                      ASSIGNED CLINICIAN
                    </span>
                    <span className="font-semibold text-[var(--admin-text-primary)]">
                      {caseRecord.assignedDoctorName
                        ? `Clinician: ${caseRecord.assignedDoctorName}`
                        : "Awaiting clinical reviewer assignment"}
                    </span>
                  </div>
                </div>
              </div>

              {/* Right Column: Review Status */}
              <div className="admin-card space-y-4">
                <h3 className="admin-card-title text-sm font-bold uppercase border-b border-[var(--admin-border)] pb-2">
                  CLINICAL REVIEW WORKFLOW
                </h3>

                <div className="space-y-3 text-xs">
                  {caseRecord.status === "AWAITING_ASSIGNMENT" || caseRecord.status === "SUBMITTED" ? (
                    <div className="p-4 bg-amber-500/10 border border-amber-500/20 text-amber-600 rounded-[4px] space-y-1">
                      <p className="font-bold uppercase text-[11px]">Awaiting Clinical Review</p>
                      <p className="text-xs text-[var(--admin-text-secondary)] leading-normal">
                        Your screening submission has been safely received. It is awaiting assignment to a board-certified clinical reviewer for formal evaluation.
                      </p>
                    </div>
                  ) : caseRecord.status === "UNDER_REVIEW" || caseRecord.status === "ASSIGNED" ? (
                    <div className="p-4 bg-blue-500/10 border border-blue-500/20 text-blue-500 rounded-[4px] space-y-1">
                      <p className="font-bold uppercase text-[11px]">Under Clinical Review</p>
                      <p className="text-xs text-[var(--admin-text-secondary)] leading-normal">
                        A clinical reviewer is actively evaluating the developmental questionnaire responses and recorded observations.
                      </p>
                    </div>
                  ) : (
                    <div className="p-4 bg-emerald-500/10 border border-emerald-500/20 text-emerald-600 rounded-[4px] space-y-1">
                      <p className="font-bold uppercase text-[11px]">Review Finalized</p>
                      <p className="text-xs text-[var(--admin-text-secondary)] leading-normal">
                        The clinical evaluation has been completed and authorized for release. You can download the signed clinical report.
                      </p>
                    </div>
                  )}

                  {review && (
                    <div className="pt-2 border-t border-[var(--admin-border-subtle)] text-[11px] text-[var(--admin-text-muted)] font-mono">
                      Review Record: {review.id.slice(0, 8)}… • Status: {review.reviewStatus}
                    </div>
                  )}
                </div>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
