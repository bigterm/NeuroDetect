"use client";

import { useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  screeningApi,
  type AdaptiveBeliefState,
  type DoctorScreeningReviewDetail,
  type MultimodalAssessmentOverview,
} from "@/lib/api/screening-client";
import { formatDate } from "@/lib/utils/date";
import {
  AssessmentIcon,
  ReviewIcon,
  CpuIcon,
  CheckIcon,
} from "@/components/admin/admin-icons";

export default function DoctorAssessmentDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = use(params);

  const [detail, setDetail] = useState<DoctorScreeningReviewDetail | null>(null);
  const [multimodal, setMultimodal] = useState<MultimodalAssessmentOverview | null>(null);
  const [adaptiveState, setAdaptiveState] = useState<AdaptiveBeliefState | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<"responses" | "scoring" | "ai">("responses");

  useEffect(() => {
    if (!id) return;
    setLoading(true);
    setError(null);

    Promise.all([
      screeningApi.getDoctorScreeningReview(id),
      screeningApi.getDoctorMultimodalOverview(id).catch(() => null),
      screeningApi.getAdaptiveState(id).catch(() => null),
    ])
      .then(([det, mm, adaptive]) => {
        setDetail(det);
        setMultimodal(mm);
        if (adaptive) setAdaptiveState(adaptive);
      })
      .catch((err) => {
        const msg = err instanceof Error ? err.message : "Failed to load assessment details";
        setError(msg);
      })
      .finally(() => setLoading(false));
  }, [id]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OPERATIONS // EVIDENCE REVIEW"
        title="ASSESSMENT / DETAIL"
        subtitle={
          detail
            ? `${detail.questionnaireCode ?? "Standard Screener"} (v${detail.questionnaireVersion ?? 1}) • Status: ${detail.status}`
            : "Clinical evidence review workspace"
        }
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/doctor/assessments"
              className="admin-btn-secondary h-[44px] px-4 font-semibold rounded text-xs inline-flex items-center justify-center gap-2"
            >
              <span>← ASSESSMENTS</span>
            </Link>
            <Link
              href={`/doctor/screenings/${id}/review`}
              className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
            >
              <ReviewIcon className="w-4 h-4 text-inherit" />
              <span>RECORD CLINICAL OPINION →</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert
          error={error}
          onRetry={() => {
            setLoading(true);
            setError(null);
            screeningApi.getDoctorScreeningReview(id)
              .then(setDetail)
              .catch((err) => setError(err.message))
              .finally(() => setLoading(false));
          }}
        />

        {loading ? (
          <div className="p-16 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading standardized assessment evidence…
          </div>
        ) : !detail ? (
          <div className="p-16 text-center text-sm text-[var(--admin-text-muted)]">
            Assessment session not found or unauthorized.
          </div>
        ) : (
          <div className="space-y-4 flex-1 flex flex-col">
            {/* Header Metadata Strip */}
            <div className="admin-card">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
                <div>
                  <span className="font-mono text-xs font-bold text-[var(--admin-text-muted)]">
                    ASSESSMENT ID: {detail.sessionId}
                  </span>
                  <h2 className="text-lg font-bold text-[var(--admin-text-primary)] mt-0.5">
                    {detail.questionnaireCode ?? "Standard Screening Instrument"}
                  </h2>
                  <div className="text-xs text-[var(--admin-text-secondary)] mt-0.5">
                    <span>Patient ID: {detail.patientId.slice(0, 8)}… • </span>
                    Intake Version: v{detail.questionnaireVersion ?? 1}
                  </div>
                </div>

                <div className="flex items-center gap-2">
                  <span className="admin-badge admin-badge-success">
                    <span className="w-1.5 h-1.5 rounded-full bg-current" />
                    {detail.status}
                  </span>
                </div>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 pt-3 text-xs font-mono">
                <div>
                  <span className="text-[10px] text-[var(--admin-text-muted)] uppercase">STARTED AT</span>
                  <div className="font-semibold text-[var(--admin-text-primary)]">
                    {formatDate(detail.startedAt)}
                  </div>
                </div>
                <div>
                  <span className="text-[10px] text-[var(--admin-text-muted)] uppercase">SUBMITTED AT</span>
                  <div className="font-semibold text-[var(--admin-text-primary)]">
                    {detail.completedAt ? formatDate(detail.completedAt) : "—"}
                  </div>
                </div>
                <div>
                  <span className="text-[10px] text-[var(--admin-text-muted)] uppercase">RESPONSES</span>
                  <div className="font-semibold text-[var(--admin-text-primary)]">
                    {detail.responses?.length ?? 0} Recorded
                  </div>
                </div>
                <div>
                  <span className="text-[10px] text-[var(--admin-text-muted)] uppercase">EVALUATION</span>
                  <div className="font-semibold text-emerald-500">• CLINICAL READY</div>
                </div>
              </div>
            </div>

            {/* Navigation Tabs */}
            <div className="flex items-center gap-1 border-b border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setActiveTab("responses")}
                className={`px-4 py-2 text-xs font-bold border-b-2 transition-colors ${
                  activeTab === "responses"
                    ? "border-[var(--admin-action-bg)] text-[var(--admin-text-primary)]"
                    : "border-transparent text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                }`}
              >
                QUESTIONNAIRE RESPONSES ({detail.responses?.length ?? 0})
              </button>
              <button
                type="button"
                onClick={() => setActiveTab("scoring")}
                className={`px-4 py-2 text-xs font-bold border-b-2 transition-colors ${
                  activeTab === "scoring"
                    ? "border-[var(--admin-action-bg)] text-[var(--admin-text-primary)]"
                    : "border-transparent text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                }`}
              >
                SCORING & CLINICAL CONTEXT
              </button>
              {(multimodal || adaptiveState) && (
                <button
                  type="button"
                  onClick={() => setActiveTab("ai")}
                  className={`px-4 py-2 text-xs font-bold border-b-2 transition-colors ${
                    activeTab === "ai"
                      ? "border-[var(--admin-action-bg)] text-[var(--admin-text-primary)]"
                      : "border-transparent text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                  }`}
                >
                  AI MODEL PREDICTION &amp; 0–10 RATINGS
                </button>
              )}
            </div>

            {/* Tab 1: Questionnaire Responses */}
            {activeTab === "responses" && (
              <div className="admin-card space-y-3 flex-1 flex flex-col">
                <div className="pb-2 border-b border-[var(--admin-border)] flex items-center justify-between">
                  <span className="text-xs font-bold uppercase text-[var(--admin-text-primary)]">
                    Caregiver Recorded Item Responses
                  </span>
                  <span className="text-[11px] font-mono text-[var(--admin-text-muted)]">
                    Validated Screen: {detail.questionnaireCode ?? "Standard Screener"}
                  </span>
                </div>

                {!detail.responses || detail.responses.length === 0 ? (
                  <div className="p-8 text-center text-xs text-[var(--admin-text-muted)] font-mono">
                    No submitted responses recorded for this screening session.
                  </div>
                ) : (
                  <div className="divide-y divide-[var(--admin-border)]">
                    {detail.responses.map((r, idx) => (
                      <div key={idx} className="py-3 flex flex-col sm:flex-row sm:items-start justify-between gap-3 text-xs">
                        <div className="space-y-1 max-w-2xl">
                          <div className="flex items-center gap-2">
                            <span className="font-mono font-bold text-[var(--admin-text-muted)]">
                              {idx + 1}.
                            </span>
                            <span className="font-medium text-[var(--admin-text-primary)]">
                              {r.questionText || `Question Item (${r.questionId})`}
                            </span>
                          </div>
                          {r.originalResponseText && (
                            <div className="text-[11px] text-[var(--admin-text-secondary)] italic pl-6">
                              Response: {r.originalResponseText}
                            </div>
                          )}
                        </div>

                        <div className="flex items-center gap-2 shrink-0 sm:self-center">
                          <span className="font-mono text-xs font-bold px-3 py-1 rounded bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-[var(--admin-text-primary)]">
                            {r.answerValue ?? "—"}
                          </span>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            )}

            {/* Tab 2: Scoring & Summary */}
            {activeTab === "scoring" && (
              <div className="admin-card space-y-4">
                <div className="pb-3 border-b border-[var(--admin-border)]">
                  <h3 className="admin-card-title text-base font-bold">STANDARDIZED SCORING CONTEXT</h3>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Deterministic calculation derived strictly from validated clinical rules
                  </p>
                </div>

                {detail.result ? (
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                    <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-1">
                      <div className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                        CALCULATED TOTAL SCORE
                      </div>
                      <div className="text-3xl font-extrabold font-mono text-[var(--admin-text-primary)]">
                        {detail.result.score ?? "—"}
                      </div>
                    </div>

                    <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-1">
                      <div className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                        STANDARDIZED STRATIFICATION
                      </div>
                      <div className="text-lg font-bold text-[var(--admin-text-primary)] font-mono">
                        {detail.result.interpretation ?? "STANDARD"}
                      </div>
                    </div>

                    <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-1">
                      <div className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                        CLINICAL TRIAGE RECOMMENDATION
                      </div>
                      <div className="text-xs text-[var(--admin-text-secondary)] font-medium">
                        {detail.result.clinicalSummary ?? "Comprehensive clinical evaluation recommended."}
                      </div>
                    </div>
                  </div>
                ) : (
                  <div className="p-6 text-center text-xs text-[var(--admin-text-muted)] font-mono">
                    Scoring calculation pending independent clinician evaluation.
                  </div>
                )}

                <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs text-[var(--admin-text-muted)] leading-relaxed">
                  Screening scores serve as standardized developmental indicators and do not constitute an autonomous clinical diagnosis.
                </div>
              </div>
            )}

            {/* Tab 3: AI Model Prediction & 0-10 Category Ratings */}
            {activeTab === "ai" && (multimodal || adaptiveState) && (
              <div className="admin-card space-y-4">
                <div className="pb-3 border-b border-[var(--admin-border)] flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <h3 className="admin-card-title text-base font-bold">AI MODEL PREDICTION &amp; 0–10 RATINGS</h3>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                      Model: {adaptiveState?.aiModelVersion || "NeuroAI Adaptive Engine"} · Non-diagnostic clinical decision support
                    </p>
                  </div>
                  {adaptiveState && (
                    <span className="px-2.5 py-1 rounded-[4px] border border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] font-mono text-xs font-bold uppercase text-[var(--admin-text-primary)]">
                      {(adaptiveState.aiPredictedCategory || adaptiveState.leadingCategory || "NORMAL").replace("_", " + ")} · {Math.round((adaptiveState.confidence ?? 0) * 100)}%
                    </span>
                  )}
                </div>

                {adaptiveState && (
                  <div className="space-y-3">
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                      {[
                        { label: "ASD", val: adaptiveState.asdRating ?? Math.round((adaptiveState.asdProbability ?? 0) * 100) / 10 },
                        { label: "ADHD", val: adaptiveState.adhdRating ?? Math.round((adaptiveState.adhdProbability ?? 0) * 100) / 10 },
                        { label: "ASD + ADHD", val: adaptiveState.asdAdhdRating ?? Math.round((adaptiveState.asdAdhdProbability ?? 0) * 100) / 10 },
                        { label: "NORMAL", val: adaptiveState.normalRating ?? Math.round((adaptiveState.healthyProbability ?? 0) * 100) / 10 },
                      ].map((cat) => (
                        <div key={cat.label} className="p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-1.5">
                          <div className="flex items-center justify-between text-xs font-mono">
                            <span className="font-bold text-[var(--admin-text-primary)]">{cat.label}</span>
                            <span className="font-extrabold text-[var(--admin-text-primary)]">{cat.val.toFixed(1)}/10</span>
                          </div>
                          <div className="h-1.5 w-full rounded-full bg-[var(--admin-border)] overflow-hidden">
                            <div
                              className="h-full bg-[var(--admin-action-bg)]"
                              style={{ width: `${Math.min(100, Math.max(0, cat.val * 10))}%` }}
                            />
                          </div>
                        </div>
                      ))}
                    </div>
                    {adaptiveState.aiRationale && (
                      <p className="text-xs font-mono text-[var(--admin-text-secondary)] p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)]">
                        {adaptiveState.aiRationale}
                      </p>
                    )}
                  </div>
                )}

                <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[11px] text-[var(--admin-text-muted)] leading-relaxed">
                  AI-generated findings are supporting decision-support evidence and require independent clinical interpretation.
                </div>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
