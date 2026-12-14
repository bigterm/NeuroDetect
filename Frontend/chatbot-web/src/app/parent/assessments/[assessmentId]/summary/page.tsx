"use client";

import { useCallback, useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  screeningApi,
  type AdaptiveBeliefState,
  type ScreeningResultData,
  type MultimodalAssessmentOverview,
} from "@/lib/api/screening-client";
import { identityApi } from "@/lib/api/identity-client";
import { conversationApi } from "@/lib/api/conversation-client";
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
  const [responses, setResponses] = useState<
    Array<{ questionText: string; answerLabel: string; recordedAt?: string | null }>
  >([]);
  const [multimodal, setMultimodal] = useState<MultimodalAssessmentOverview | null>(null);
  const [adaptiveState, setAdaptiveState] = useState<AdaptiveBeliefState | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [downloading, setDownloading] = useState(false);

  const loadSummary = useCallback(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      screeningApi.getResult(assessmentId).catch(() => null),
      screeningApi.getMultimodalOverview(assessmentId).catch(() => null),
      screeningApi.getAdaptiveState(assessmentId).catch(() => null),
      identityApi.getParentAssessments().catch(() => []),
    ])
      .then(async ([res, mm, adaptive, parentAssessments]) => {
        if (res) setResult(res);
        if (mm) setMultimodal(mm);
        if (adaptive) setAdaptiveState(adaptive);

        const matched = parentAssessments.find(
          (a) => a.assessmentId === assessmentId || a.id === assessmentId,
        );
        if (matched?.conversationId) {
          const pageData = await conversationApi
            .messages(matched.conversationId, 0, 200)
            .catch(() => null);
          if (pageData?.messages && pageData.messages.length > 0) {
            const promptByQuestion = new Map<string, string>();
            const paired: Array<{ questionText: string; answerLabel: string; recordedAt?: string | null }> = [];
            for (const msg of pageData.messages) {
              if (msg.type === "QUESTION" && msg.questionId) {
                promptByQuestion.set(msg.questionId, msg.text);
              } else if (msg.type === "USER_ANSWER" && msg.questionId) {
                const prompt = promptByQuestion.get(msg.questionId);
                if (prompt) {
                  paired.push({
                    questionText: prompt,
                    answerLabel: msg.text,
                    recordedAt: msg.createdAt,
                  });
                }
              }
            }
            if (paired.length > 0) {
              setResponses(paired);
            }
          }
        }
      })
      .catch((err) => setError(err.message || "Failed to load summary"))
      .finally(() => setLoading(false));
  }, [assessmentId]);

  useEffect(() => {
    loadSummary();
  }, [loadSummary]);

  async function handleDownloadReport() {
    setDownloading(true);
    setError(null);
    try {
      const report = await reportApi.generateReport({ assessmentId });
      if (report.status === "AVAILABLE") {
        window.open(reportApi.getDownloadUrl(report.id), "_blank");
      } else {
        setError("Report generation is in progress. Please try again in a few moments.");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to generate report");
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
        <AdminAlert error={error} onRetry={loadSummary} />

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
                        <th className="w-16">#</th>
                        <th>QUESTION</th>
                        <th className="w-44 text-right">YOUR ANSWER</th>
                      </tr>
                    </thead>
                    <tbody>
                      {responses.map((r, idx) => (
                        <tr key={idx}>
                          <td className="font-mono text-xs text-[var(--admin-text-muted)]">
                            {idx + 1}
                          </td>
                          <td className="text-xs font-medium text-[var(--admin-text-primary)] leading-snug">
                            {r.questionText}
                          </td>
                          <td className="text-right">
                            <span className="admin-badge admin-badge-neutral font-mono text-[11px]">
                              {r.answerLabel}
                            </span>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}

            {/* AI Model Prediction & 0-10 Category Ratings */}
            {adaptiveState && (
              <div className="admin-card space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-2 pb-2 border-b border-[var(--admin-border)]">
                  <div>
                    <h3 className="admin-card-title text-sm font-bold uppercase">
                      AI MODEL PREDICTION &amp; CATEGORY RATINGS (0 – 10 SCALE)
                    </h3>
                    <p className="text-[11px] font-mono text-[var(--admin-text-muted)] mt-0.5">
                      Model: {adaptiveState.aiModelVersion || "NeuroAI Adaptive Engine"} · Non-diagnostic screening signal
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="px-2.5 py-1 rounded-[4px] border border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] font-mono text-xs font-bold uppercase text-[var(--admin-text-primary)]">
                      PREDICTION: {(adaptiveState.aiPredictedCategory || adaptiveState.leadingCategory || "NORMAL").replace("_", " + ")}
                    </span>
                    <span className="px-2 py-1 rounded-[4px] border border-[var(--admin-border)] font-mono text-xs text-[var(--admin-text-secondary)]">
                      {Math.round((adaptiveState.confidence ?? 0) * 100)}% CONFIDENCE
                    </span>
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
                  {[
                    {
                      label: "ASD",
                      sub: "Autism Spectrum",
                      rating: adaptiveState.asdRating ?? Math.round((adaptiveState.asdProbability ?? 0) * 100) / 10,
                    },
                    {
                      label: "ADHD",
                      sub: "Attention / Activity",
                      rating: adaptiveState.adhdRating ?? Math.round((adaptiveState.adhdProbability ?? 0) * 100) / 10,
                    },
                    {
                      label: "ASD + ADHD",
                      sub: "Combined Overlap",
                      rating: adaptiveState.asdAdhdRating ?? Math.round((adaptiveState.asdAdhdProbability ?? 0) * 100) / 10,
                    },
                    {
                      label: "NORMAL",
                      sub: "Typical Development",
                      rating: adaptiveState.normalRating ?? Math.round((adaptiveState.healthyProbability ?? 0) * 100) / 10,
                    },
                  ].map((cat) => (
                    <div
                      key={cat.label}
                      className="p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-2"
                    >
                      <div className="flex items-baseline justify-between gap-2">
                        <div>
                          <span className="font-mono text-xs font-bold text-[var(--admin-text-primary)] block">
                            {cat.label}
                          </span>
                          <span className="text-[10px] text-[var(--admin-text-muted)]">{cat.sub}</span>
                        </div>
                        <span className="font-mono text-sm font-extrabold tabular-nums text-[var(--admin-text-primary)]">
                          {cat.rating.toFixed(1)}
                          <span className="text-[10px] font-normal text-[var(--admin-text-muted)]"> / 10</span>
                        </span>
                      </div>
                      <div className="h-1.5 w-full rounded-full bg-[var(--admin-border)] overflow-hidden">
                        <div
                          className="h-full bg-[var(--admin-action-bg)] transition-all"
                          style={{ width: `${Math.min(100, Math.max(0, cat.rating * 10))}%` }}
                        />
                      </div>
                    </div>
                  ))}
                </div>

                {adaptiveState.aiRationale && (
                  <p className="text-xs font-mono text-[var(--admin-text-secondary)] pt-1 border-t border-[var(--admin-border-subtle)]">
                    {adaptiveState.aiRationale}
                  </p>
                )}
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
