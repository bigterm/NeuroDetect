"use client";

import { useEffect, useState, use } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSelect } from "@/components/admin/AdminSelect";
import {
  screeningApi,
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

export default function DoctorScreeningReviewPage({
  params,
}: {
  params: Promise<{ sessionId: string }>;
}) {
  const { sessionId } = use(params);

  const [detail, setDetail] = useState<DoctorScreeningReviewDetail | null>(null);
  const [multimodal, setMultimodal] = useState<MultimodalAssessmentOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Doctor review form state
  const [clinicalNotes, setClinicalNotes] = useState("");
  const [reviewDecision, setReviewDecision] = useState<DoctorReviewInput["reviewDecision"]>("CONFIRMED_SCREENING");
  const [doctorName, setDoctorName] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [successMsg, setSuccessMsg] = useState<string | null>(null);

  useEffect(() => {
    Promise.all([
      screeningApi.getDoctorScreeningReview(sessionId),
      screeningApi.getDoctorMultimodalOverview(sessionId).catch(() => null),
    ])
      .then(([data, mm]) => {
        setDetail(data);
        if (mm) setMultimodal(mm);
        if (data.reviews && data.reviews.length > 0) {
          const latest = data.reviews[0];
          setClinicalNotes(latest.clinicalNotes || "");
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

  async function handleSubmitReview(e: React.FormEvent) {
    e.preventDefault();
    if (!clinicalNotes.trim()) {
      alert("Please enter independent clinical notes before signing off.");
      return;
    }

    setSubmitting(true);
    setSuccessMsg(null);
    try {
      const updated = await screeningApi.submitDoctorScreeningReview(sessionId, {
        clinicalNotes: clinicalNotes.trim(),
        reviewDecision,
        doctorName: doctorName.trim() || undefined,
      });
      setDetail(updated);
      setSuccessMsg("Clinical review recorded and signed off successfully.");
    } catch (err: unknown) {
      alert(err instanceof Error ? err.message : "Failed to record clinical review");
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
        <AdminAlert error={error} onRetry={() => window.location.reload()} />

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
                      <div className="font-medium text-[var(--admin-text-primary)]">
                        <span className="font-mono text-[var(--admin-text-muted)] mr-1.5">
                          #{idx + 1}.
                        </span>
                        Question Item ({r.questionId})
                      </div>
                      <span className="font-mono text-xs font-bold px-2.5 py-0.5 rounded bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-[var(--admin-text-primary)] shrink-0">
                        {r.answerValue ?? "—"}
                      </span>
                    </div>
                    {r.originalResponseText && (
                      <div className="text-[11px] text-[var(--admin-text-secondary)] italic pl-5">
                        Response: {r.originalResponseText}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>

            {/* Right Column: Independent Clinical Review Form */}
            <div className="admin-card space-y-4 flex flex-col">
              <div className="pb-3 border-b border-[var(--admin-border)]">
                <h2 className="admin-card-title text-base font-bold">
                  INDEPENDENT CLINICAL OPINION
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Authorize formal clinician interpretation and diagnostic recommendation
                </p>
              </div>

              <form onSubmit={handleSubmitReview} className="space-y-4 flex-1 flex flex-col">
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
