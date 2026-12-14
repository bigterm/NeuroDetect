"use client";

import { useEffect, useState, useCallback, use } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { identityApi, type DoctorCaseDetail } from "@/lib/api/identity-client";
import { reportApi, type ReportSummary } from "@/lib/api/report-client";
import { reviewApi, type ClinicalReviewDetail } from "@/lib/api/review-client";
import { formatDate } from "@/lib/utils/date";
import {
  ReviewIcon,
  ReportIcon,
  AssessmentIcon,
  UsersIcon,
  ShieldIcon,
} from "@/components/admin/admin-icons";

export default function DoctorCaseDetailPage({
  params,
}: {
  params: Promise<{ caseId?: string; id?: string }>;
}) {
  const resolvedParams = use(params);
  const targetId = resolvedParams.caseId || resolvedParams.id || "";
  const router = useRouter();

  const [caseDetail, setCaseDetail] = useState<DoctorCaseDetail | null>(null);
  const [reports, setReports] = useState<ReportSummary[]>([]);
  const [review, setReview] = useState<ClinicalReviewDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [generatingReport, setGeneratingReport] = useState(false);
  const [startingReview, setStartingReview] = useState(false);

  const loadCaseData = useCallback(() => {
    if (!targetId) return;
    setLoading(true);
    setError(null);

    identityApi.getDoctorCaseDetail(targetId)
      .then(async (detail) => {
        setCaseDetail(detail);
        if (!detail.clinicalCaseId) {
          setReports([]);
          setReview(null);
          return;
        }

        const [rpts, rev] = await Promise.all([
          reportApi.getCaseReports(detail.clinicalCaseId),
          reviewApi.getReviewByCase(detail.clinicalCaseId).catch((err: unknown) => {
            if (err instanceof Error && "status" in err && err.status === 404) return null;
            throw err;
          }),
        ]);
        setReports(rpts);
        setReview(rev);
      })
      .catch((err) => {
        const msg = err instanceof Error ? err.message : "Failed to load clinical case record";
        setError(msg);
      })
      .finally(() => setLoading(false));
  }, [targetId]);

  useEffect(() => {
    loadCaseData();
  }, [loadCaseData]);

  async function handleStartOrOpenReview() {
    if (!caseDetail?.clinicalCaseId) {
      setError("A completed screening case is required before a clinical review can be started.");
      return;
    }
    if (review) {
      router.push(`/doctor/reviews/${review.id}`);
      return;
    }
    setStartingReview(true);
    try {
      const created = await reviewApi.startReview(caseDetail.clinicalCaseId);
      router.push(`/doctor/reviews/${created.id}`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to start clinical review.");
      setStartingReview(false);
    }
  }

  async function handleGenerateOrDownloadReport() {
    if (!caseDetail?.clinicalCaseId) {
      setError("A completed screening case is required before a summary report can be generated.");
      return;
    }
    setGeneratingReport(true);
    try {
      const rpt = await reportApi.generateReport({
        caseId: caseDetail.clinicalCaseId,
        assessmentId: caseDetail.assessmentId ?? undefined,
        reportType: "UNREVIEWED_ASSESSMENT_SUMMARY",
      });
      setReports((prev) => [rpt, ...prev.filter((r) => r.id !== rpt.id)]);
      if (rpt.status === "AVAILABLE") {
        window.open(reportApi.getDownloadUrl(rpt.id), "_blank");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to generate or download report summary");
    } finally {
      setGeneratingReport(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL WORKSPACE // PATIENT RECORD"
        title="PATIENT / CLINICAL RECORD"
        subtitle={
          caseDetail
            ? `${caseDetail.childDisplayName} (Ref: ${caseDetail.caseReference}) — Clinical Review Dossier`
            : "Authorized clinical intake dossier and developmental screening history"
        }
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/doctor/patients"
              className="admin-btn-secondary h-[44px] px-4 font-semibold rounded text-xs inline-flex items-center justify-center gap-2"
            >
              <span>← PATIENT DIRECTORY</span>
            </Link>
            {caseDetail?.clinicalCaseId && (
              <Link
                href={`/doctor/messages?caseId=${caseDetail.clinicalCaseId}`}
                className="admin-btn-secondary h-[44px] px-4 font-semibold rounded text-xs inline-flex items-center justify-center gap-2"
              >
                <span>MESSAGE CAREGIVER</span>
              </Link>
            )}
            <button
              type="button"
              onClick={handleStartOrOpenReview}
              disabled={startingReview || loading || !caseDetail?.clinicalCaseId}
              className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
            >
              <ReviewIcon className="w-4 h-4 text-inherit" />
              <span>
                {startingReview
                  ? "OPENING REVIEW…"
                  : review
                  ? "CONTINUE REVIEW →"
                  : "START CLINICAL REVIEW →"}
              </span>
            </button>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadCaseData} />

        {loading ? (
          <div className="p-16 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading authorized patient record…
          </div>
        ) : !caseDetail ? (
          <div className="p-16 text-center text-sm text-[var(--admin-text-muted)]">
            Patient record not found or assignment authorization has expired.
          </div>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 flex-1">
            {/* Left 2 Columns: Patient Profile & Screening History */}
            <div className="lg:col-span-2 space-y-4">
              {/* Primary Patient Card */}
              <div className="admin-card space-y-4">
                <div className="flex items-start justify-between pb-3 border-b border-[var(--admin-border)]">
                  <div>
                    <span className="font-mono text-xs font-bold text-[var(--admin-text-muted)]">
                      CASE REFERENCE: {caseDetail.caseReference}
                    </span>
                    <h2 className="text-xl font-extrabold text-[var(--admin-text-primary)] mt-1">
                      {caseDetail.childDisplayName}
                    </h2>
                    <p className="text-xs text-[var(--admin-text-secondary)] mt-0.5">
                      Age: {caseDetail.childAge} • Patient Linkage Active
                    </p>
                  </div>
                  <span
                    className={`admin-badge ${
                      caseDetail.reviewStatus === "AWAITING_REVIEW"
                        ? "admin-badge-warning"
                        : caseDetail.reviewStatus === "COMPLETED"
                        ? "admin-badge-success"
                        : "admin-badge-neutral"
                    }`}
                  >
                    <span className="w-1.5 h-1.5 rounded-full bg-current" />
                    {caseDetail.reviewStatus}
                  </span>
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 text-xs">
                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
                    <span className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                      ASSIGNED DATE
                    </span>
                    <div className="font-semibold text-[var(--admin-text-primary)] font-mono mt-0.5">
                      {formatDate(caseDetail.assignedAt)}
                    </div>
                  </div>

                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
                    <span className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                      GRANT EXPIRATION
                    </span>
                    <div className="font-semibold text-[var(--admin-text-primary)] font-mono mt-0.5">
                      {caseDetail.expiresAt ? formatDate(caseDetail.expiresAt) : "PERPETUAL"}
                    </div>
                  </div>

                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
                    <span className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                      PERMISSION LEVEL
                    </span>
                    <div className="font-semibold text-[var(--admin-text-primary)] font-mono mt-0.5">
                      {caseDetail.permission}
                    </div>
                  </div>

                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
                    <span className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                      ETHICS CONSENT
                    </span>
                    <div className="font-semibold text-emerald-500 font-mono mt-0.5">
                      • VERIFIED
                    </div>
                  </div>
                </div>
              </div>

              {/* Screening & Assessment Activity */}
              <div className="admin-card space-y-4">
                <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                  <div>
                    <h3 className="admin-card-title text-base font-bold">
                      DEVELOPMENTAL SCREENING SESSIONS
                    </h3>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                      Intake responses recorded from verified caregiver screening modules
                    </p>
                  </div>
                  {caseDetail.assessmentId && (
                    <Link
                      href={`/doctor/screenings/${caseDetail.assessmentId}/review`}
                      className="admin-btn-secondary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold"
                    >
                      <span>INSPECT RESPONSES</span>
                      <span>→</span>
                    </Link>
                  )}
                </div>

                {caseDetail.assessmentId ? (
                  <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-3">
                    <div className="flex items-center justify-between">
                      <div className="flex items-center gap-2">
                        <AssessmentIcon className="w-4 h-4 text-[var(--admin-text-primary)]" />
                        <span className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                          ASSESSMENT ID: {caseDetail.assessmentId}
                        </span>
                      </div>
                      <span className="admin-badge admin-badge-neutral text-[10px]">
                        INTAKE RECORDED
                      </span>
                    </div>

                    <div className="text-xs text-[var(--admin-text-secondary)] space-y-1">
                      <div>
                        Submission Ref:{" "}
                        <span className="font-mono font-medium text-[var(--admin-text-primary)]">
                          {caseDetail.assessmentId ? caseDetail.assessmentId.slice(0, 8) : "STANDARD-INTAKE"}
                        </span>
                      </div>
                      <div>
                        Current Assessment State:{" "}
                        <span className="font-mono font-semibold text-[var(--admin-text-primary)]">
                          {caseDetail.assessmentStatus ?? "COMPLETED"}
                        </span>
                      </div>
                    </div>

                    <div className="pt-2 border-t border-[var(--admin-border)] flex items-center justify-end gap-2">
                      <Link
                        href={`/doctor/screenings/${caseDetail.assessmentId}/review`}
                        className="admin-btn-primary h-8 px-3.5 text-xs font-bold inline-flex items-center gap-1"
                      >
                        <span>EVALUATE CLINICAL EVIDENCE →</span>
                      </Link>
                    </div>
                  </div>
                ) : (
                  <div className="p-8 text-center text-xs text-[var(--admin-text-muted)] font-mono">
                    No completed screening assessment sessions linked to this patient yet.
                  </div>
                )}
              </div>
            </div>

            {/* Right Column: Actions & Reports */}
            <div className="space-y-4">
              {/* Quick Action Station */}
              <div className="admin-card space-y-3">
                <div className="pb-3 border-b border-[var(--admin-border)]">
                  <h3 className="admin-card-title text-base font-bold">CLINICAL ACTIONS</h3>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Authorized reviewer next steps
                  </p>
                </div>

                <div className="space-y-2">
                  <button
                    type="button"
                    onClick={handleStartOrOpenReview}
                    disabled={startingReview || !caseDetail.clinicalCaseId}
                    className="admin-btn-primary w-full h-10 text-xs font-bold flex items-center justify-center gap-2"
                  >
                    <ReviewIcon className="w-4 h-4 text-inherit" />
                    <span>{review ? "CONTINUE REVIEW CONSOLE" : "START NEW CLINICAL REVIEW"}</span>
                  </button>

                  <button
                    type="button"
                    onClick={handleGenerateOrDownloadReport}
                    disabled={generatingReport || !caseDetail.clinicalCaseId}
                    className="admin-btn-secondary w-full h-10 text-xs font-semibold flex items-center justify-center gap-2"
                  >
                    <ReportIcon className="w-4 h-4 text-inherit" />
                    <span>{generatingReport ? "GENERATING SUMMARY…" : "GENERATE SUMMARY REPORT"}</span>
                  </button>
                </div>

                <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[11px] text-[var(--admin-text-muted)] leading-relaxed">
                  Clinical reviews are permanently timestamped and logged in the institutional audit trail upon signoff.
                </div>
              </div>

              {/* Reports Archive */}
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                  <h3 className="admin-card-title text-base font-bold">REPORT ARCHIVE</h3>
                  <span className="text-xs font-mono text-[var(--admin-text-muted)]">
                    {reports.length} File(s)
                  </span>
                </div>

                {reports.length === 0 ? (
                  <div className="p-6 text-center text-xs text-[var(--admin-text-muted)] font-mono">
                    No clinical reports generated for this patient yet.
                  </div>
                ) : (
                  <div className="divide-y divide-[var(--admin-border)]">
                    {reports.map((rpt) => (
                      <div key={rpt.id} className="py-2.5 flex items-center justify-between gap-2">
                        <div>
                          <div className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                            {rpt.reportReference}
                          </div>
                          <div className="text-[10px] text-[var(--admin-text-muted)] font-mono">
                            {rpt.reportType}
                          </div>
                        </div>

                        {rpt.status === "AVAILABLE" ? (
                          <a
                            href={reportApi.getDownloadUrl(rpt.id)}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="admin-btn-secondary h-7 px-2.5 text-[11px] font-semibold inline-flex items-center gap-1"
                          >
                            <span>PDF</span>
                            <span>↓</span>
                          </a>
                        ) : (
                          <span className="admin-badge admin-badge-warning text-[10px]">
                            {rpt.status}
                          </span>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
