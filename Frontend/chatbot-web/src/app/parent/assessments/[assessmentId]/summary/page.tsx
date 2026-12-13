"use client";

import { useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  screeningApi,
  type ScreeningResultData,
  type ScreeningResponseItem,
  type MultimodalAssessmentOverview,
} from "@/lib/api/screening-client";
import { reportApi } from "@/lib/api/report-client";
import { formatDate } from "@/lib/utils/date";
import { ReportIcon, ShieldIcon, CheckIcon } from "@/components/admin/admin-icons";

export default function AssessmentSummaryPage({
  params,
}: {
  params: Promise<{ assessmentId: string }>;
}) {
  const { assessmentId } = use(params);

  const [result, setResult] = useState<ScreeningResultData | null>(null);
  const [responses, setResponses] = useState<ScreeningResponseItem[]>([]);
  const [multimodal, setMultimodal] = useState<MultimodalAssessmentOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [downloading, setDownloading] = useState(false);

  useEffect(() => {
    Promise.all([
      screeningApi.getResult(assessmentId).catch(() => null),
      screeningApi.getDoctorScreeningReview(assessmentId)
        .then((detail) => {
          if (detail.result) setResult(detail.result);
          if (detail.responses) setResponses(detail.responses);
        })
        .catch(() => null),
      screeningApi.getMultimodalOverview(assessmentId).catch(() => null),
    ])
      .then(([res, , mm]) => {
        if (res) setResult(res);
        if (mm) setMultimodal(mm);
      })
      .catch((err) => setError(err.message || "Failed to load summary"))
      .finally(() => setLoading(false));
  }, [assessmentId]);

  async function handleDownloadReport() {
    setDownloading(true);
    try {
      const report = await reportApi.generateReport({ assessmentId });
      if (report.status === "AVAILABLE") {
        window.open(reportApi.getDownloadUrl(report.id), "_blank");
      } else {
        alert("Report generation is in progress. Please check again in a few moments.");
      }
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : "Failed to generate report");
    } finally {
      setDownloading(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OUTPUTS // SCREENING SUMMARY"
        title="SCREENING / SUMMARY"
        subtitle="Developmental score calculation, risk classification, and caregiver-reported intake items"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/parent/assessments"
              className="admin-btn-secondary h-[44px] min-w-[150px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs"
            >
              <span>← ALL ASSESSMENTS</span>
            </Link>
            <button
              type="button"
              disabled={downloading}
              onClick={handleDownloadReport}
              className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2 disabled:opacity-50 text-xs uppercase"
            >
              <ReportIcon className="w-4 h-4 text-inherit" />
              <span>{downloading ? "PREPARING PDF…" : "DOWNLOAD PDF REPORT"}</span>
            </button>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full max-w-5xl mx-auto min-w-0">
        <AdminAlert error={error} onRetry={() => window.location.reload()} />

        {loading ? (
          <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading assessment summary and responses…
          </div>
        ) : (
          <div className="space-y-4">
            {/* Clinical Limitations Disclaimer Banner */}
            <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-xs text-[var(--admin-text-secondary)] rounded-[4px] leading-relaxed flex items-start gap-3">
              <ShieldIcon className="w-4 h-4 text-[var(--admin-text-primary)] flex-shrink-0 mt-0.5" />
              <div>
                <strong className="text-[var(--admin-text-primary)]">Notice to Caregivers:</strong> This summary represents an algorithmic developmental screening intake. It is designed to assist licensed clinicians and does not constitute an autonomous medical diagnosis or clinical determination. Formal evaluations are conducted by your assigned care team.
              </div>
            </div>

            {/* Score & Algorithmic Result Strip */}
            {result && (
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                <div className="admin-stat-card !h-[128px] flex flex-col justify-between !p-5">
                  <div>
                    <div className="admin-stat-label">ENDORSED SCORE</div>
                    <div className="admin-stat-value text-[var(--admin-text-primary)]">
                      {result.score !== null && result.score !== undefined ? `${result.score}` : "N/A"}
                    </div>
                    <div className="admin-stat-sub">Threshold items endorsed</div>
                  </div>
                  <div className="pt-2 border-t border-[var(--admin-border-subtle)] text-[10px] text-[var(--admin-text-muted)] font-mono">
                    Scoring Version: {result.scoringVersion}
                  </div>
                </div>

                <div className="admin-stat-card !h-[128px] flex flex-col justify-between !p-5">
                  <div>
                    <div className="admin-stat-label">RISK CLASSIFICATION</div>
                    <div className="admin-stat-value text-amber-500 text-xl font-bold uppercase truncate">
                      {result.interpretation ? result.interpretation.replace(/_/g, " ") : "STANDARD"}
                    </div>
                    <div className="admin-stat-sub">Deterministic screening band</div>
                  </div>
                  <div className="pt-2 border-t border-[var(--admin-border-subtle)] text-[10px] text-[var(--admin-text-muted)] font-mono">
                    Protocol: Validated Algorithm
                  </div>
                </div>

                <div className="admin-stat-card !h-[128px] flex flex-col justify-between !p-5">
                  <div>
                    <div className="admin-stat-label">CLINICAL REVIEW STAGE</div>
                    <div className="admin-stat-value text-blue-400 text-lg font-bold uppercase truncate">
                      {result.clinicianReviewStatus || "PENDING REVIEW"}
                    </div>
                    <div className="admin-stat-sub">Doctor evaluation status</div>
                  </div>
                  <div className="pt-2 border-t border-[var(--admin-border-subtle)] text-[10px] text-[var(--admin-text-muted)] font-mono">
                    Completed: {formatDate(result.completedAt)}
                  </div>
                </div>
              </div>
            )}

            {/* Clinical Summary Narrative */}
            {result?.clinicalSummary && (
              <div className="admin-card space-y-2">
                <h3 className="admin-card-title text-sm font-bold uppercase border-b border-[var(--admin-border)] pb-2">
                  SCREENING INTAKE SUMMARY
                </h3>
                <p className="text-xs text-[var(--admin-text-secondary)] leading-relaxed font-mono whitespace-pre-line pt-1">
                  {result.clinicalSummary}
                </p>
              </div>
            )}

            {/* Caregiver Questionnaire Responses Table */}
            {responses && responses.length > 0 && (
              <div className="admin-card space-y-4">
                <div className="flex items-center justify-between pb-2 border-b border-[var(--admin-border)]">
                  <h3 className="admin-card-title text-sm font-bold uppercase">
                    QUESTIONNAIRE RESPONSES ({responses.length} ITEMS)
                  </h3>
                </div>

                <div className="admin-table-container">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>QUESTION ID</th>
                        <th>RECORDED RESPONSE</th>
                        <th>ORIGINAL INTAKE NOTES</th>
                      </tr>
                    </thead>
                    <tbody>
                      {responses.map((r, idx) => (
                        <tr key={r.questionId || idx}>
                          <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                            {r.questionId}
                          </td>
                          <td>
                            <span className="font-mono text-xs font-semibold text-[var(--admin-text-primary)]">
                              {r.answerValue}
                            </span>
                          </td>
                          <td className="text-xs text-[var(--admin-text-secondary)]">
                            {r.originalResponseText || "—"}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}

            {/* Multimodal Telemetry if present */}
            {multimodal && (
              <div className="admin-card space-y-3">
                <h3 className="admin-card-title text-sm font-bold uppercase border-b border-[var(--admin-border)] pb-2">
                  MODALITY INTAKE & RISK EVALUATION
                </h3>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-1 text-xs">
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] uppercase font-mono block">
                      MODALITIES ANALYZED
                    </span>
                    <span className="font-bold text-[var(--admin-text-primary)]">
                      {multimodal.modalities ? multimodal.modalities.length : 1}
                    </span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] uppercase font-mono block">
                      COMBINED SCORE
                    </span>
                    <span className="font-bold text-[var(--admin-text-primary)] font-mono">
                      {multimodal.combinedRiskScore !== null && multimodal.combinedRiskScore !== undefined
                        ? multimodal.combinedRiskScore
                        : "Standard"}
                    </span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] uppercase font-mono block">
                      INTERPRETATION
                    </span>
                    <span className="font-bold text-[var(--admin-text-primary)] font-mono">
                      {multimodal.combinedInterpretation || "EVALUATED"}
                    </span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] uppercase font-mono block">
                      INTAKE STATUS
                    </span>
                    <span className="font-bold text-emerald-500 font-mono">
                      {multimodal.assessmentStatus || "COMPLETED"}
                    </span>
                  </div>
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
