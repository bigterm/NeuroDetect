"use client";

import { useCallback, useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSelect } from "@/components/admin/AdminSelect";
import {
  screeningApi,
  type AdaptiveBeliefState,
  type DoctorScreeningReviewDetail,
  type DoctorReviewInput,
  type MultimodalAssessmentOverview,
} from "@/lib/api/screening-client";
import { formatDate } from "@/lib/utils/date";
import {
  ReviewIcon,
  AssessmentIcon,
  CheckIcon,
} from "@/components/admin/admin-icons";

const DECISION_OPTIONS = [
  { value: "CONFIRMED_SCREENING", label: "CONFIRMED DEVELOPMENTAL RISK SCREEN" },
  { value: "INCONCLUSIVE_REQUIRES_FOLLOWUP", label: "INCONCLUSIVE — REQUIRES IN-PERSON FOLLOWUP" },
  { value: "RULED_OUT_DEVELOPMENTAL_DELAY", label: "RULED OUT — WITHIN EXPECTED PARAMETERS" },
  { value: "ESCALATE_TO_MULTIDISCIPLINARY_TEAM", label: "ESCALATE TO MULTIDISCIPLINARY TEAM" },
];

const CATEGORY_OPTIONS = [
  { value: "ASD", label: "ASD" },
  { value: "ADHD", label: "ADHD" },
  { value: "ASD_ADHD", label: "ASD + ADHD" },
  { value: "NORMAL", label: "NORMAL" },
] as const;

type VerifiedCategory = (typeof CATEGORY_OPTIONS)[number]["value"];

function normalizeAiCategory(raw?: string | null): VerifiedCategory {
  const upper = (raw || "").trim().toUpperCase().replace("+", "_").replace(/\s+/g, "_");
  if (upper === "ASD") return "ASD";
  if (upper === "ADHD") return "ADHD";
  if (upper === "ASD_ADHD" || upper === "BOTH" || upper === "COMBINED") return "ASD_ADHD";
  return "NORMAL";
}

export default function DoctorScreeningReviewPage({
  params,
}: {
  params: Promise<{ sessionId: string }>;
}) {
  const { sessionId } = use(params);

  const [detail, setDetail] = useState<DoctorScreeningReviewDetail | null>(null);
  const [multimodal, setMultimodal] = useState<MultimodalAssessmentOverview | null>(null);
  const [adaptiveState, setAdaptiveState] = useState<AdaptiveBeliefState | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Doctor review form state
  const [aiVerdict, setAiVerdict] = useState<"CORRECT" | "OVERRIDE">("CORRECT");
  const [verifiedCategory, setVerifiedCategory] = useState<VerifiedCategory>("NORMAL");
  const [clinicalNotes, setClinicalNotes] = useState("");
  const [reviewDecision, setReviewDecision] = useState<DoctorReviewInput["reviewDecision"]>("CONFIRMED_SCREENING");
  const [doctorName, setDoctorName] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  const loadScreeningReview = useCallback(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      screeningApi.getDoctorScreeningReview(sessionId),
      screeningApi.getDoctorMultimodalOverview(sessionId).catch(() => null),
      screeningApi.getAdaptiveState(sessionId).catch(() => null),
    ])
      .then(([data, mm, adaptive]) => {
        setDetail(data);
        if (mm) setMultimodal(mm);
        if (adaptive) {
          setAdaptiveState(adaptive);
          setVerifiedCategory(
            normalizeAiCategory(adaptive.aiPredictedCategory || adaptive.leadingCategory),
          );
        }
        if (data.reviews && data.reviews.length > 0) {
          const latest = data.reviews[0];
          const rawNotes = latest.clinicalNotes || "";
          const verdictMatch = rawNotes.match(
            /^\[AI_VERDICT:\s*(CORRECT|OVERRIDE)\s*\|\s*AI_PREDICTED:\s*[^|]+\|\s*DOCTOR_VERIFIED:\s*([^\]]+)\]\s*\n?/,
          );
          if (verdictMatch) {
            setAiVerdict(verdictMatch[1] === "OVERRIDE" ? "OVERRIDE" : "CORRECT");
            setVerifiedCategory(normalizeAiCategory(verdictMatch[2]));
            setClinicalNotes(rawNotes.slice(verdictMatch[0].length));
          } else {
            setClinicalNotes(rawNotes);
          }
          if (latest.reviewDecision) {
            setReviewDecision(latest.reviewDecision as DoctorReviewInput["reviewDecision"]);
          }
          if (latest.doctorName) {
            setDoctorName(latest.doctorName);
          }
        }
      })
      .catch((err) => setError(err.message || "Failed to load screening review evidence"))
      .finally(() => setLoading(false));
  }, [sessionId]);

  useEffect(() => {
    loadScreeningReview();
  }, [loadScreeningReview]);

  const aiPredicted = normalizeAiCategory(
    adaptiveState?.aiPredictedCategory || adaptiveState?.leadingCategory,
  );

  async function handleSubmitReview(e: React.FormEvent) {
    e.preventDefault();
    if (!clinicalNotes.trim()) {
      setError("Please enter independent clinical notes before signing off.");
      return;
    }

    setSubmitting(true);
    setError(null);
    setSuccessMsg(null);
    const verdictPrefix = `[AI_VERDICT: ${aiVerdict} | AI_PREDICTED: ${aiPredicted} | DOCTOR_VERIFIED: ${verifiedCategory}]`;
    const strippedNotes = clinicalNotes
      .trim()
      .replace(/^\[AI_VERDICT:[^\]]*\]\s*\n?/, "")
      .trim();
    const finalNotes = `${verdictPrefix}\n${strippedNotes}`;
    try {
      const updated = await screeningApi.submitDoctorScreeningReview(sessionId, {
        clinicalNotes: finalNotes,
        reviewDecision,
        doctorName: doctorName.trim() || undefined,
      });
      setDetail(updated);
      setSuccessMsg(
        `Clinical review signed off (${aiVerdict === "CORRECT" ? "Agreed with AI" : `Overridden to ${verifiedCategory.replace("_", " + ")}`}).`,
      );
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to record clinical review");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OPERATIONS // SCREENING EVALUATION"
        title="SCREENING / EVALUATION"
        subtitle={
          detail
            ? `${detail.questionnaireCode ?? "Standard Screening"} • Session: ${detail.sessionId.slice(0, 8)}…`
            : "Evaluate developmental screening responses and document clinical opinion"
        }
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/doctor/assessments"
              className="admin-btn-secondary h-[44px] px-4 font-semibold rounded text-xs inline-flex items-center justify-center gap-2"
            >
              <span>← ASSESSMENTS</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadScreeningReview} />

        {successMsg && (
          <div className="p-3.5 rounded border border-emerald-500/30 bg-emerald-500/10 text-emerald-400 text-xs flex items-center justify-between">
            <span className="font-semibold">✓ {successMsg}</span>
            <button
              type="button"
              onClick={() => setSuccessMsg(null)}
              className="text-emerald-400 hover:text-emerald-300 ml-3"
            >
              ✕
            </button>
          </div>
        )}

        {loading ? (
          <div className="p-16 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading standardized screening session…
          </div>
        ) : !detail ? (
          <div className="p-16 text-center text-sm text-[var(--admin-text-muted)]">
            Screening session record not found.
          </div>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 flex-1">
            {/* Left Column: Standardized Intake Responses */}
            <div className="admin-card space-y-4 flex flex-col">
              <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                <div>
                  <h2 className="admin-card-title text-base font-bold">
                    RECORDED INTAKE RESPONSES
                  </h2>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    {detail.questionnaireCode ?? "Standard Screening"} (v{detail.questionnaireVersion ?? 1}) • {detail.responses?.length ?? 0} Recorded
                  </p>
                </div>
                <span className="admin-badge admin-badge-neutral text-[10px]">
                  {detail.status}
                </span>
              </div>

              <div className="flex-1 overflow-y-auto max-h-[600px] divide-y divide-[var(--admin-border)] pr-1">
                {detail.responses?.map((r, idx) => (
                  <div key={idx} className="py-2.5 text-xs space-y-1">
                    <div className="flex items-start justify-between gap-3">
                      <div className="space-y-0.5 min-w-0">
                        <div className="text-[10px] font-mono text-[var(--admin-text-muted)] uppercase">
                          Question {idx + 1}
                        </div>
                        <div className="font-medium text-[var(--admin-text-primary)] leading-snug">
                          {r.questionText || `Question Item (${r.questionId})`}
                        </div>
                      </div>
                      <span className="font-mono text-xs font-bold px-2.5 py-0.5 rounded bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-[var(--admin-text-primary)] shrink-0">
                        {r.answerValue ?? "—"}
                      </span>
                    </div>
                    {r.originalResponseText && (
                      <div className="text-[11px] text-[var(--admin-text-secondary)] italic">
                        Caregiver note: {r.originalResponseText}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>

            {/* Right Column: AI Model Prediction + Doctor Agree/Override & Clinical Opinion */}
            <div className="admin-card space-y-4 flex flex-col">
              <div className="pb-3 border-b border-[var(--admin-border)]">
                <h2 className="admin-card-title text-base font-bold">
                  AI MODEL OUTPUT &amp; INDEPENDENT CLINICAL OPINION
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Review the AI model&apos;s preliminary screening signal, confirm or override the category, and sign off
                </p>
              </div>

              {/* AI Model Prediction & 0-10 Ratings Panel */}
              {adaptiveState && (
                <div className="p-3.5 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <span className="text-[10px] font-mono uppercase text-[var(--admin-text-muted)] block">
                        AI MODEL PREDICTION ({adaptiveState.aiModelVersion || "NeuroAI Adaptive Engine"})
                      </span>
                      <span className="text-sm font-extrabold font-mono text-[var(--admin-text-primary)] uppercase">
                        {aiPredicted.replace("_", " + ")} · {Math.round((adaptiveState.confidence ?? 0) * 100)}% CONFIDENCE
                      </span>
                    </div>
                  </div>

                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                    {[
                      { label: "ASD", val: adaptiveState.asdRating ?? Math.round((adaptiveState.asdProbability ?? 0) * 100) / 10 },
                      { label: "ADHD", val: adaptiveState.adhdRating ?? Math.round((adaptiveState.adhdProbability ?? 0) * 100) / 10 },
                      { label: "ASD+ADHD", val: adaptiveState.asdAdhdRating ?? Math.round((adaptiveState.asdAdhdProbability ?? 0) * 100) / 10 },
                      { label: "NORMAL", val: adaptiveState.normalRating ?? Math.round((adaptiveState.healthyProbability ?? 0) * 100) / 10 },
                    ].map((item) => (
                      <div key={item.label} className="p-2 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] space-y-1">
                        <div className="flex items-center justify-between text-[10px] font-mono">
                          <span className="text-[var(--admin-text-muted)]">{item.label}</span>
                          <span className="font-bold text-[var(--admin-text-primary)]">{item.val.toFixed(1)}/10</span>
                        </div>
                        <div className="h-1 w-full rounded-full bg-[var(--admin-border)] overflow-hidden">
                          <div
                            className="h-full bg-[var(--admin-action-bg)]"
                            style={{ width: `${Math.min(100, Math.max(0, item.val * 10))}%` }}
                          />
                        </div>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              <form onSubmit={handleSubmitReview} className="space-y-4 flex-1 flex flex-col">
                {/* Doctor Agree / Override on AI Prediction */}
                <div className="space-y-2">
                  <span className="admin-label block text-xs font-semibold">
                    DO YOU AGREE WITH THE AI MODEL PREDICTION? *
                  </span>
                  <div className="grid grid-cols-2 gap-2">
                    <button
                      type="button"
                      onClick={() => {
                        setAiVerdict("CORRECT");
                        setVerifiedCategory(aiPredicted);
                      }}
                      aria-pressed={aiVerdict === "CORRECT"}
                      className={`h-10 px-3 rounded-[4px] border text-xs font-bold uppercase tracking-wider transition-all ${
                        aiVerdict === "CORRECT"
                          ? "border-[var(--admin-action-bg)] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)]"
                          : "border-[var(--admin-border)] bg-[var(--admin-surface)] text-[var(--admin-text-secondary)] hover:border-[var(--admin-text-muted)]"
                      }`}
                    >
                      ✓ YES — AGREE WITH AI
                    </button>
                    <button
                      type="button"
                      onClick={() => setAiVerdict("OVERRIDE")}
                      aria-pressed={aiVerdict === "OVERRIDE"}
                      className={`h-10 px-3 rounded-[4px] border text-xs font-bold uppercase tracking-wider transition-all ${
                        aiVerdict === "OVERRIDE"
                          ? "border-[var(--admin-action-bg)] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)]"
                          : "border-[var(--admin-border)] bg-[var(--admin-surface)] text-[var(--admin-text-secondary)] hover:border-[var(--admin-text-muted)]"
                      }`}
                    >
                      ✕ NO — OVERRIDE AI
                    </button>
                  </div>
                </div>

                {/* Verified / Overridden Category Selection */}
                <div className="space-y-2">
                  <span className="admin-label block text-xs font-semibold">
                    {aiVerdict === "OVERRIDE"
                      ? "SELECT OVERRIDDEN CLINICAL CATEGORY *"
                      : "DOCTOR-VERIFIED CLINICAL CATEGORY"}
                  </span>
                  <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                    {CATEGORY_OPTIONS.map((cat) => {
                      const selected = verifiedCategory === cat.value;
                      return (
                        <button
                          key={cat.value}
                          type="button"
                          onClick={() => {
                            setVerifiedCategory(cat.value);
                            setAiVerdict(cat.value === aiPredicted ? "CORRECT" : "OVERRIDE");
                          }}
                          aria-pressed={selected}
                          className={`h-9 px-2.5 rounded-[4px] border text-xs font-mono font-bold uppercase transition-all ${
                            selected
                              ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)] text-[var(--admin-text-primary)]"
                              : "border-[var(--admin-border)] bg-[var(--admin-surface)] text-[var(--admin-text-secondary)] hover:border-[var(--admin-text-muted)]"
                          }`}
                        >
                          {cat.label}
                        </button>
                      );
                    })}
                  </div>
                </div>
                <div className="space-y-1">
                  <label className="admin-label block text-xs font-semibold">
                    CLINICAL DECISION / STRATIFICATION *
                  </label>
                  <AdminSelect
                    value={reviewDecision}
                    onChange={(val) =>
                      setReviewDecision(val as DoctorReviewInput["reviewDecision"])
                    }
                    options={DECISION_OPTIONS}
                    className="w-full"
                    aria-label="Clinical Decision"
                  />
                </div>

                <div className="space-y-1">
                  <label htmlFor="clinicianName" className="admin-label block text-xs font-semibold">
                    REVIEWING CLINICIAN NAME
                  </label>
                  <input
                    id="clinicianName"
                    type="text"
                    value={doctorName}
                    onChange={(e) => setDoctorName(e.target.value)}
                    placeholder="e.g. Dr. A. Sharma, MD (Pediatric Neurology)"
                    className="admin-input w-full h-10 px-3 text-xs"
                  />
                </div>

                <div className="space-y-1 flex-1 flex flex-col">
                  <label htmlFor="clinicalNotesArea" className="admin-label block text-xs font-semibold">
                    CLINICAL OBSERVATION & INTERPRETATION NOTES *
                  </label>
                  <textarea
                    id="clinicalNotesArea"
                    value={clinicalNotes}
                    onChange={(e) => setClinicalNotes(e.target.value)}
                    placeholder="Document clinical interpretation of questionnaire responses, observed behavioral milestones, risk factors, and recommended diagnostic next steps..."
                    rows={8}
                    className="admin-input w-full flex-1 p-3 text-xs sm:text-sm font-sans leading-relaxed resize-none rounded-sm"
                    required
                  />
                </div>

                <div className="pt-3 border-t border-[var(--admin-border)] flex items-center justify-between">
                  <span className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                    Permanent audit record generated upon submission
                  </span>
                  <button
                    type="submit"
                    disabled={submitting || !clinicalNotes.trim()}
                    className="admin-btn-primary h-10 px-6 font-bold text-xs shadow-sm inline-flex items-center gap-2"
                  >
                    <CheckIcon className="w-4 h-4 text-inherit" />
                    <span>{submitting ? "RECORDING OPINION…" : "SIGN & RECORD REVIEW →"}</span>
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
