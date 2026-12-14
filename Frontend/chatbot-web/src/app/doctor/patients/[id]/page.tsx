"use client";

import { useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  identityApi,
  type DoctorCaseDetail,
} from "@/lib/api/identity-client";
import { reportApi, type ReportSummary } from "@/lib/api/report-client";
import { formatDate, formatDateTime } from "@/lib/utils/date";
import {
  UsersIcon,
  AssessmentIcon,
  ReviewIcon,
  ReportIcon,
  ShieldIcon,
  CheckIcon,
  AlertCircleIcon,
} from "@/components/admin/admin-icons";

export default function DoctorPatientProfilePage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = use(params);

  const [detail, setDetail] = useState<DoctorCaseDetail | null>(null);
  const [reports, setReports] = useState<ReportSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setLoading(true);
    setError(null);

    identityApi.getDoctorCaseDetail(id)
      .then(async (caseDetail) => {
        setDetail(caseDetail);
        setReports(
          caseDetail.clinicalCaseId
            ? await reportApi.getCaseReports(caseDetail.clinicalCaseId)
            : [],
        );
      })
      .catch((err) => {
        const msg =
          err instanceof Error ? err.message : "Failed to load pediatric patient chart.";
        setError(msg);
      })
      .finally(() => setLoading(false));
  }, [id]);

  if (loading) {
    return (
      <div className="flex-1 flex flex-col min-h-0">
        <AdminHeader
          eyebrow="PATIENT DOSSIER // PEDIATRIC RECORD"
          title="PATIENT / CHART"
          subtitle="Loading longitudinal pediatric patient dossier and clinical care history…"
        />
        <div className="flex-1 p-6 flex items-center justify-center">
          <div className="text-xs font-mono uppercase tracking-wider text-[var(--admin-text-muted)] animate-pulse">
            Retrieving clinical chart &amp; verified caregiver consent…
          </div>
        </div>
      </div>
    );
  }

  if (error || !detail) {
    return (
      <div className="flex-1 flex flex-col min-h-0">
        <AdminHeader
          eyebrow="PATIENT DOSSIER // PEDIATRIC RECORD"
          title="PATIENT / CHART"
          subtitle="Error loading patient clinical record"
        />
        <div className="p-6 max-w-4xl">
          <AdminAlert error={error || "Patient chart not found."} />
          <div className="mt-4">
            <Link
              href="/doctor/patients"
              className="admin-btn-secondary h-9 px-4 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-1.5"
            >
              <span>&larr;</span>
              <span>Back to Patients Roster</span>
            </Link>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="PATIENT DOSSIER // PEDIATRIC RECORD"
        title="PATIENT / CHART"
        subtitle={`Longitudinal profile, verified legal consent, and clinical care history for ${detail.childDisplayName}`}
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/doctor/patients"
              className="admin-btn-secondary h-[44px] px-4 text-xs font-bold uppercase tracking-wider rounded inline-flex items-center gap-1.5"
            >
              <span>&larr;</span>
              <span>ROSTER</span>
            </Link>
            {detail.clinicalCaseId && (
              <Link
                href={`/doctor/messages?caseId=${detail.clinicalCaseId}`}
                className="admin-btn-secondary h-[44px] px-4 text-xs font-bold uppercase tracking-wider rounded inline-flex items-center gap-1.5"
              >
                <span>MESSAGE CAREGIVER</span>
              </Link>
            )}
            {detail.clinicalCaseId ? (
              <Link
                href={`/doctor/cases/${detail.caseId}`}
                className="admin-btn-primary h-[44px] min-w-[170px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
              >
                <ReviewIcon className="w-4 h-4 text-inherit" />
                <span>CLINICAL REVIEW &rarr;</span>
              </Link>
            ) : (
              <span
                aria-disabled="true"
                title="A completed screening is required before review can begin."
                className="admin-btn-primary h-[44px] min-w-[170px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2 opacity-50"
              >
                <ReviewIcon className="w-4 h-4 text-inherit" />
                <span>SCREENING REQUIRED</span>
              </span>
            )}
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-4 sm:p-5 lg:p-6 space-y-4 max-w-[1600px] w-full mx-auto min-h-0">
        {/* Top 4 KPI Metrics */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Patient Status */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">PATIENT STATUS</div>
              <div className="admin-stat-value text-base mt-1 flex items-center gap-2">
                <span className="w-2.5 h-2.5 rounded-full bg-emerald-500" />
                <span>CONSENTED CASE</span>
              </div>
              <div className="admin-stat-sub font-mono text-[11px] mt-0.5">
                REF: {detail.caseReference}
              </div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>LEGAL GUARDIAN</span>
              <span className="text-emerald-500 font-semibold">• ACTIVE</span>
            </div>
          </div>

          {/* Card 2: Care Grant Access */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">CLINICAL CARE GRANT</div>
              <div className="admin-stat-value text-base mt-1 font-mono">
                {detail.permission || "VIEW_CASE"}
              </div>
              <div className="admin-stat-sub">Authorized Clinical Reviewer</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ASSIGNED DATE</span>
              <span className="text-[var(--admin-text-secondary)] font-semibold">
                {formatDate(detail.assignedAt)}
              </span>
            </div>
          </div>

          {/* Card 3: Screening Status */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">SCREENING INTAKE</div>
              <div className="admin-stat-value text-base mt-1 font-mono">
                {detail.assessmentStatus || "SUBMITTED"}
              </div>
              <div className="admin-stat-sub">
                {detail.questionHistory?.length || 0} intake items recorded
              </div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>TRIAGE STAGE</span>
              <span className="text-amber-500 font-semibold">
                {detail.reviewStatus}
              </span>
            </div>
          </div>

          {/* Card 4: Reports Generated */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">DIAGNOSTIC REPORTS</div>
              <div className="admin-stat-value">{reports.length}</div>
              <div className="admin-stat-sub">Official clinician-reviewed PDFs</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>LATEST REPORT</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {reports.length > 0 ? "AVAILABLE" : "PENDING REVIEW"}
              </span>
            </div>
          </div>
        </div>

        {/* Two-Column Clinical Chart Layout */}
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 flex-1 min-h-0">
          {/* Left Column (1/3): Patient Demographics & Consent Dossier */}
          <div className="space-y-4">
            {/* Patient Demographic Card */}
            <div className="admin-card space-y-4">
              <div className="flex items-center gap-3 pb-3 border-b border-[var(--admin-border)]">
                <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center font-bold text-lg text-[var(--admin-text-primary)]">
                  {detail.childDisplayName?.charAt(0) || "P"}
                </div>
                <div>
                  <h2 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                    {detail.childDisplayName}
                  </h2>
                  <div className="text-xs font-mono text-[var(--admin-text-muted)]">
                    Age: {detail.childAge}
                  </div>
                </div>
              </div>

              <div className="space-y-2.5 text-xs font-mono">
                <div className="flex justify-between py-1 border-b border-[var(--admin-border-subtle)]">
                  <span className="text-[var(--admin-text-muted)]">CASE REFERENCE</span>
                  <span className="font-bold text-[var(--admin-text-primary)]">
                    {detail.caseReference}
                  </span>
                </div>
                <div className="flex justify-between py-1 border-b border-[var(--admin-border-subtle)]">
                  <span className="text-[var(--admin-text-muted)]">PATIENT ID</span>
                  <span className="text-[var(--admin-text-secondary)]">
                    {detail.childId.slice(0, 13)}…
                  </span>
                </div>
                <div className="flex justify-between py-1 border-b border-[var(--admin-border-subtle)]">
                  <span className="text-[var(--admin-text-muted)]">CHRONOLOGICAL AGE</span>
                  <span className="text-[var(--admin-text-primary)]">{detail.childAge}</span>
                </div>
                <div className="flex justify-between py-1 border-b border-[var(--admin-border-subtle)]">
                  <span className="text-[var(--admin-text-muted)]">INTAKE CONVERSATION</span>
                  <span className="text-[var(--admin-text-secondary)]">
                    {detail.conversationId ? `${detail.conversationId.slice(0, 10)}…` : "Standard Form"}
                  </span>
                </div>
              </div>
            </div>

            {/* Verified Legal Consent Dossier */}
            <div className="admin-card space-y-3">
              <div className="flex items-center justify-between pb-2 border-b border-[var(--admin-border)]">
                <div className="flex items-center gap-2">
                  <ShieldIcon className="w-4 h-4 text-emerald-500" />
                  <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                    LEGAL CONSENT RECORD
                  </h3>
                </div>
                <span className="admin-badge admin-badge-success text-[9px] font-mono">
                  &bull; VERIFIED
                </span>
              </div>

              <div className="space-y-2 text-xs font-mono">
                <div className="flex justify-between py-1 border-b border-[var(--admin-border-subtle)]">
                  <span className="text-[var(--admin-text-muted)]">CONSENT STATE</span>
                  <span className="font-bold text-emerald-500">ACTIVE &bull; NON-REVOKED</span>
                </div>
                <div className="flex justify-between py-1 border-b border-[var(--admin-border-subtle)]">
                  <span className="text-[var(--admin-text-muted)]">GRANTED AT</span>
                  <span className="text-[var(--admin-text-secondary)]">
                    {detail.consentGrantedAt ? formatDateTime(detail.consentGrantedAt) : "On Record"}
                  </span>
                </div>
                <div className="flex justify-between py-1">
                  <span className="text-[var(--admin-text-muted)]">REGULATION SCOPE</span>
                  <span className="text-[var(--admin-text-secondary)]">Pediatric ASD/ADHD Protocol</span>
                </div>
              </div>

              <p className="text-[11px] text-[var(--admin-text-muted)] pt-2 border-t border-[var(--admin-border-subtle)] leading-relaxed">
                Caregiver consent was collected in accordance with institutional human research and clinical screening guidelines.
              </p>
            </div>
          </div>

          {/* Right Column (2/3): Screening Trajectory & Questionnaire Items */}
          <div className="lg:col-span-2 space-y-4">
            {/* Assessment Telemetry & Summary */}
            {detail.assessmentSummary ? (
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                  <div className="flex items-center gap-2">
                    <AssessmentIcon className="w-4 h-4 text-[var(--admin-text-primary)]" />
                    <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                      SCREENING ASSESSMENT TELEMETRY
                    </h3>
                  </div>
                  <span className="admin-badge admin-badge-neutral text-[10px] font-mono">
                    STATUS: {detail.assessmentStatus}
                  </span>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
                    <div className="text-[10px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                      AGE AT INTAKE
                    </div>
                    <div className="text-sm font-bold text-[var(--admin-text-primary)] mt-1 font-mono">
                      {detail.assessmentSummary.ageMonths ? `${detail.assessmentSummary.ageMonths} mo` : detail.childAge}
                    </div>
                  </div>
                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
                    <div className="text-[10px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                      FIRST CONCERN AGE
                    </div>
                    <div className="text-sm font-bold text-[var(--admin-text-primary)] mt-1 font-mono">
                      {detail.assessmentSummary.firstConcernAgeMonths ? `${detail.assessmentSummary.firstConcernAgeMonths} mo` : "Not Specified"}
                    </div>
                  </div>
                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]">
                    <div className="text-[10px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                      CLINICAL TRIAGE
                    </div>
                    <div className="text-sm font-bold text-amber-500 mt-1">
                      {detail.reviewStatus}
                    </div>
                  </div>
                </div>

                {detail.assessmentSummary.presentingConcerns && (
                  <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-secondary)] leading-relaxed">
                    <strong className="text-[var(--admin-text-primary)] font-semibold">
                      Presenting Concerns:{" "}
                    </strong>
                    {detail.assessmentSummary.presentingConcerns}
                  </div>
                )}
              </div>
            ) : null}

            {/* Intake Questionnaire History Ledger */}
            <div className="admin-card space-y-3">
              <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                <div>
                  <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                    INTAKE QUESTIONNAIRE RESPONSES ({detail.questionHistory?.length || 0})
                  </h3>
                  <p className="text-[11px] text-[var(--admin-text-muted)] mt-0.5">
                    Chronological transcript of verified caregiver-completed screening items
                  </p>
                </div>
                <Link
                  href={`/doctor/cases/${detail.caseId}`}
                  className="h-8 px-3 text-xs font-bold uppercase tracking-wider rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] hover:bg-[var(--admin-surface-hover)] inline-flex items-center gap-1 transition-colors"
                >
                  <span>FULL WORKSHEET &rarr;</span>
                </Link>
              </div>

              {detail.questionHistory && detail.questionHistory.length > 0 ? (
                <div className="overflow-x-auto max-h-[380px] overflow-y-auto">
                  <table className="admin-table w-full">
                    <thead>
                      <tr>
                        <th className="w-[10%]">#</th>
                        <th className="w-[55%]">QUESTION PROMPT</th>
                        <th className="w-[20%]">RESPONSE</th>
                        <th className="w-[15%] text-right">RECORDED</th>
                      </tr>
                    </thead>
                    <tbody>
                      {detail.questionHistory.map((q, idx) => (
                        <tr key={q.questionId || idx}>
                          <td className="font-mono text-xs text-[var(--admin-text-muted)]">
                            Q{idx + 1}
                          </td>
                          <td className="text-xs text-[var(--admin-text-primary)] font-medium">
                            {q.prompt}
                          </td>
                          <td>
                            <span className="admin-badge admin-badge-neutral text-[10px] font-mono">
                              {q.confirmedOptionLabel || q.confirmedOptionCode}
                            </span>
                          </td>
                          <td className="text-right text-xs font-mono text-[var(--admin-text-muted)]">
                            {formatDate(q.confirmedAt)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : (
                <div className="p-8 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                  No questionnaire intake items have been submitted yet.
                </div>
              )}
            </div>

            {/* Diagnostic Reports Shelf */}
            <div className="admin-card space-y-3">
              <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                <div className="flex items-center gap-2">
                  <ReportIcon className="w-4 h-4 text-[var(--admin-text-primary)]" />
                  <h3 className="text-xs font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                    CLINICAL REPORTS &amp; ARTIFACTS
                  </h3>
                </div>
                <Link
                  href="/doctor/reports"
                  className="text-xs font-bold text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] uppercase tracking-wider font-mono"
                >
                  ALL REPORTS &rarr;
                </Link>
              </div>

              {reports.length > 0 ? (
                <div className="space-y-2">
                  {reports.map((rpt) => (
                    <div
                      key={rpt.id}
                      className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] flex items-center justify-between text-xs"
                    >
                      <div className="flex items-center gap-3">
                        <ReportIcon className="w-4 h-4 text-emerald-500" />
                        <div>
                          <div className="font-semibold text-[var(--admin-text-primary)]">
                            {rpt.reportType.replace(/_/g, " ")} (v{rpt.reportVersion})
                          </div>
                          <div className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                            REF: {rpt.reportReference} &bull; Generated: {formatDate(rpt.generatedAt)}
                          </div>
                        </div>
                      </div>
                      <a
                        href={reportApi.getDownloadUrl(rpt.id)}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="admin-btn-secondary h-8 px-3 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-1.5"
                      >
                        <span>PDF</span>
                        <span>&darr;</span>
                      </a>
                    </div>
                  ))}
                </div>
              ) : (
                <div className="p-6 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                  No finalized reports generated. Complete clinical review to authorize report issuance.
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
