"use client";

import { useEffect, useState, use } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  reviewApi,
  type ClinicalReviewDetail,
  type ReviewStatus,
  ReviewApiError,
} from "@/lib/api/review-client";
import { reportApi, type ReportSummary } from "@/lib/api/report-client";
import { screeningApi, type AdaptiveBeliefState } from "@/lib/api/screening-client";
import { formatDate } from "@/lib/utils/date";
import {
  ReviewIcon,
  ReportIcon,
  AssessmentIcon,
  CloseIcon,
  CheckIcon,
} from "@/components/admin/admin-icons";

const CLINICAL_CATEGORIES = [
  { value: "ASD", label: "ASD (Autism Spectrum)" },
  { value: "ADHD", label: "ADHD (Attention / Hyperactivity)" },
  { value: "ASD_ADHD", label: "ASD + ADHD (Combined Profile)" },
  { value: "HEALTHY", label: "HEALTHY / Within Expected Range" },
  { value: "INCONCLUSIVE", label: "INCONCLUSIVE / Needs Follow-up" },
] as const;

function normalizeClinicalCategory(raw?: string | null): string {
  const upper = (raw || "").trim().toUpperCase().replace("+", "_").replace(/\s+/g, "_");
  if (upper === "ASD" || upper === "ADHD" || upper === "ASD_ADHD" || upper === "INCONCLUSIVE") {
    return upper;
  }
  if (upper === "NORMAL" || upper === "HEALTHY") return "HEALTHY";
  return "HEALTHY";
}

export default function DoctorReviewConsolePage({
  params,
}: {
  params: Promise<{ reviewId: string }>;
}) {
  const { reviewId } = use(params);
  const router = useRouter();

  const [review, setReview] = useState<ClinicalReviewDetail | null>(null);
  const [reports, setReports] = useState<ReportSummary[]>([]);
  const [adaptiveState, setAdaptiveState] = useState<AdaptiveBeliefState | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Notes state
  const [noteText, setNoteText] = useState("");
  const [savingNotes, setSavingNotes] = useState(false);
  const [notesSavedMessage, setNotesSavedMessage] = useState<string | null>(null);

  // Action dialogs state
  const [infoModalOpen, setInfoModalOpen] = useState(false);
  const [infoReason, setInfoReason] = useState("");
  const [infoQuestion, setInfoQuestion] = useState("");
  const [submittingAction, setSubmittingAction] = useState(false);

  const [returnModalOpen, setReturnModalOpen] = useState(false);
  const [returnReason, setReturnReason] = useState("");
  const [confirmAction, setConfirmAction] = useState<"SUBMIT" | "APPROVE" | "RELEASE" | null>(null);

  const [approveComments, setApproveComments] = useState("");
  const [aiPredictedCategory, setAiPredictedCategory] = useState<string>("HEALTHY");
  const [doctorVerdict, setDoctorVerdict] = useState<"CORRECT" | "OVERRIDE">("CORRECT");
  const [doctorVerifiedCategory, setDoctorVerifiedCategory] = useState<string>("HEALTHY");
  const [trainingConsentGranted, setTrainingConsentGranted] = useState<boolean>(false);
  const [generatingReport, setGeneratingReport] = useState(false);

  useEffect(() => {
    loadReview();
  }, [reviewId]);

  async function loadReview() {
    setLoading(true);
    setError(null);
    try {
      const data = await reviewApi.getReview(reviewId);
      setReview(data);
      setNoteText(data.currentNoteText ?? "");

      if (data.assessmentId && typeof screeningApi.getAdaptiveState === "function") {
        screeningApi
          .getAdaptiveState(data.assessmentId)
          .then((state) => {
            setAdaptiveState(state);
            const rawPredicted = state?.aiPredictedCategory || state?.leadingCategory;
            if (rawPredicted) {
              const normalized = normalizeClinicalCategory(rawPredicted);
              setAiPredictedCategory(normalized);
              setDoctorVerifiedCategory(normalized);
            }
          })
          .catch(() => {});
      }

      if (data.caseId) {
        reportApi
          .getCaseReports(data.caseId)
          .then((rpts) =>
            setReports(rpts.filter((r) => r.reportType === "CLINICIAN_REVIEWED_REPORT"))
          )
          .catch(() => {});
      }
    } catch (err: unknown) {
      if (err instanceof ReviewApiError) {
        setError(err.message);
      } else {
        setError("Failed to load clinical review console.");
      }
    } finally {
      setLoading(false);
    }
  }

  async function handleSaveNotes() {
    if (!review) return;
    if (!noteText.trim()) {
      setError("Clinical notes cannot be empty.");
      return;
    }
    setSavingNotes(true);
    setNotesSavedMessage(null);
    try {
      const updated = await reviewApi.saveNotes(review.id, {
        noteText: noteText.trim(),
        expectedVersion: review.version,
      });
      setReview(updated);
      setNotesSavedMessage("Notes saved successfully.");
      setTimeout(() => setNotesSavedMessage(null), 3000);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to save draft notes.");
    } finally {
      setSavingNotes(false);
    }
  }

  async function handleRequestInformation() {
    if (!review || !infoReason.trim()) return;
    setSubmittingAction(true);
    try {
      const questions = infoQuestion.trim() ? [infoQuestion.trim()] : [];
      const updated = await reviewApi.requestInformation(review.id, {
        reason: infoReason.trim(),
        questions,
        expectedVersion: review.version,
      });
      setReview(updated);
      setInfoModalOpen(false);
      setInfoReason("");
      setInfoQuestion("");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to request additional information.");
    } finally {
      setSubmittingAction(false);
    }
  }

  function handleSubmitReview() {
    if (!review) return;
    if (!noteText.trim()) {
      setError("Please enter and save clinical observation notes before submitting for approval.");
      return;
    }
    setConfirmAction("SUBMIT");
  }

  async function executeSubmitReview() {
    if (!review) return;
    setConfirmAction(null);
    setSubmittingAction(true);
    try {
      let expectedVersion = review.version;
      if (noteText.trim() !== (review.currentNoteText ?? "").trim()) {
        const saved = await reviewApi.saveNotes(review.id, {
          noteText: noteText.trim(),
          expectedVersion,
        });
        expectedVersion = saved.version;
      }
      const updated = await reviewApi.submitReview(review.id, {
        expectedVersion,
      });
      setReview(updated);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to submit review.");
    } finally {
      setSubmittingAction(false);
    }
  }

  function handleApproveReview() {
    if (!review) return;
    setConfirmAction("APPROVE");
  }

  async function executeApproveReview() {
    if (!review) return;
    setConfirmAction(null);
    setSubmittingAction(true);
    try {
      const updated = await reviewApi.approveReview(review.id, {
        comments: approveComments.trim() || undefined,
        expectedVersion: review.version,
        aiPredictedCategory:
          adaptiveState?.aiPredictedCategory ?? adaptiveState?.leadingCategory ?? aiPredictedCategory,
        aiConfidence: adaptiveState?.confidence,
        doctorVerdict,
        doctorVerifiedCategory,
        trainingConsentGranted,
        topTriggerQuestionIds: adaptiveState?.topTriggerQuestionIds ?? [],
        redFlagQuestionIds: adaptiveState?.redFlagQuestionIds ?? [],
      });
      setReview(updated);
      setTimeout(() => {
        reportApi
          .getCaseReports(review.caseId)
          .then((rpts) =>
            setReports(rpts.filter((r) => r.reportType === "CLINICIAN_REVIEWED_REPORT"))
          )
          .catch(() => {});
      }, 1500);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to approve review.");
    } finally {
      setSubmittingAction(false);
    }
  }

  async function handleReturnReview() {
    if (!review || !returnReason.trim()) return;
    setSubmittingAction(true);
    try {
      const updated = await reviewApi.returnReview(review.id, {
        reason: returnReason.trim(),
        expectedVersion: review.version,
      });
      setReview(updated);
      setReturnModalOpen(false);
      setReturnReason("");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to return review.");
    } finally {
      setSubmittingAction(false);
    }
  }

  function handleReleaseReview() {
    if (!review) return;
    setConfirmAction("RELEASE");
  }

  async function executeReleaseReview() {
    if (!review) return;
    setConfirmAction(null);
    setSubmittingAction(true);
    try {
      const updated = await reviewApi.releaseReview(review.id, {
        expectedVersion: review.version,
      });
      setReview(updated);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to release review.");
    } finally {
      setSubmittingAction(false);
    }
  }

  async function handleGenerateReviewedReport() {
    if (!review) return;
    setGeneratingReport(true);
    try {
      const rpt = await reportApi.generateReport({
        caseId: review.caseId,
        assessmentId: review.assessmentId,
        reportType: "CLINICIAN_REVIEWED_REPORT",
      });
      setReports((prev) => [rpt, ...prev.filter((r) => r.id !== rpt.id)]);
      if (rpt.status === "AVAILABLE") {
        window.open(reportApi.getDownloadUrl(rpt.id), "_blank");
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to generate clinician-reviewed report.");
    } finally {
      setGeneratingReport(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL OPERATIONS // REVIEW CONSOLE"
        title="CLINICAL / REVIEW"
        subtitle={
          review
            ? `Review ID: ${review.id.slice(0, 8)}… • Status: ${review.reviewStatus}`
            : "Document professional observations and evaluate standardized evidence"
        }
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/doctor/reviews"
              className="admin-btn-secondary h-[44px] px-4 font-semibold rounded text-xs inline-flex items-center justify-center gap-2"
            >
              <span>← REVIEW QUEUE</span>
            </Link>
            {review?.reviewStatus === "IN_PROGRESS" && (
              <button
                type="button"
                onClick={handleSubmitReview}
                disabled={submittingAction || savingNotes}
                className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
              >
                <CheckIcon className="w-4 h-4 text-inherit" />
                <span>SUBMIT FOR APPROVAL →</span>
              </button>
            )}
            {review?.reviewStatus === "READY_FOR_APPROVAL" && (
              <button
                type="button"
                onClick={handleApproveReview}
                disabled={submittingAction}
                className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
              >
                <CheckIcon className="w-4 h-4 text-inherit" />
                <span>APPROVE & FINALIZE →</span>
              </button>
            )}
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadReview} />

        {loading ? (
          <div className="p-16 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading clinical review console…
          </div>
        ) : !review ? (
          <div className="p-16 text-center text-sm text-[var(--admin-text-muted)]">
            Review record not found.
          </div>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 flex-1">
            {/* Left 1 Column: Dossier & Reports */}
            <div className="space-y-4">
              {/* Review Overview Card */}
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                  <h2 className="admin-card-title text-base font-bold">REVIEW METADATA</h2>
                  <span className="admin-badge admin-badge-neutral text-[10px]">
                    v{review.version}
                  </span>
                </div>

                <div className="space-y-2 text-xs font-mono">
                  <div>
                    <span className="text-[10px] text-[var(--admin-text-muted)] uppercase block">
                      REVIEW STATUS
                    </span>
                    <span className="admin-badge admin-badge-warning mt-1">
                      <span className="w-1.5 h-1.5 rounded-full bg-current" />
                      {review.reviewStatus}
                    </span>
                  </div>

                  <div>
                    <span className="text-[10px] text-[var(--admin-text-muted)] uppercase block">
                      CASE REFERENCE ID
                    </span>
                    <span className="font-semibold text-[var(--admin-text-primary)]">
                      {review.caseId}
                    </span>
                  </div>

                  <div>
                    <span className="text-[10px] text-[var(--admin-text-muted)] uppercase block">
                      ASSESSMENT SESSION ID
                    </span>
                    <span className="font-semibold text-[var(--admin-text-primary)]">
                      {review.assessmentId}
                    </span>
                  </div>

                  <div>
                    <span className="text-[10px] text-[var(--admin-text-muted)] uppercase block">
                      REVIEWER KEYCLOAK ID
                    </span>
                    <span className="font-semibold text-[var(--admin-text-secondary)]">
                      {review.doctorReference}
                    </span>
                  </div>
                </div>

                {/* Workflow Transitions */}
                <div className="pt-3 border-t border-[var(--admin-border)] space-y-2">
                  <span className="text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block">
                    CLINICAL ACTIONS
                  </span>
                  <div className="flex flex-col gap-1.5">
                    {(review.reviewStatus === "IN_PROGRESS" ||
                      review.reviewStatus === "READY_FOR_APPROVAL") && (
                      <button
                        type="button"
                        onClick={() => setInfoModalOpen(true)}
                        className="admin-btn-secondary h-8 px-3 text-xs font-semibold justify-start"
                      >
                        <span>? REQUEST ADDITIONAL INFO</span>
                      </button>
                    )}
                    {review.reviewStatus === "READY_FOR_APPROVAL" && (
                      <button
                        type="button"
                        onClick={() => setReturnModalOpen(true)}
                        className="admin-btn-secondary h-8 px-3 text-xs font-semibold justify-start text-amber-500"
                      >
                        <span>↩ RETURN FOR REVISION</span>
                      </button>
                    )}
                    {review.reviewStatus === "APPROVED" && (
                      <button
                        type="button"
                        onClick={handleReleaseReview}
                        disabled={submittingAction}
                        className="admin-btn-primary h-8 px-3 text-xs font-bold justify-center"
                      >
                        <span>RELEASE REPORT TO CAREGIVER →</span>
                      </button>
                    )}
                  </div>
                </div>
              </div>

              {/* Adaptive AI Preliminary Hypothesis */}
              {adaptiveState && (
                <div className="admin-card space-y-3">
                  <div className="flex items-center justify-between pb-2.5 border-b border-[var(--admin-border)]">
                    <h3 className="admin-card-title text-sm font-bold uppercase">
                      AI PRELIMINARY HYPOTHESIS
                    </h3>
                    <span className="admin-badge admin-badge-neutral text-[10px] font-mono">
                      {Math.round((adaptiveState.confidence ?? 0) * 100)}% CONF
                    </span>
                  </div>

                  <div className="space-y-2 text-xs font-mono">
                    <div className="flex items-center justify-between">
                      <span className="text-[var(--admin-text-muted)]">LEADING SIGNAL</span>
                      <span className="font-bold text-[var(--admin-text-primary)]">
                        {(adaptiveState.aiPredictedCategory || adaptiveState.leadingCategory).replace("_", " + ")}
                      </span>
                    </div>
                    <div className="flex items-center justify-between">
                      <span className="text-[var(--admin-text-muted)]">ANSWERED ITEMS</span>
                      <span>{adaptiveState.answeredCount}</span>
                    </div>
                    <div className="flex items-center justify-between">
                      <span className="text-[var(--admin-text-muted)]">RED-FLAG PROBES</span>
                      <span className={adaptiveState.redFlagCount > 0 ? "text-red-500 font-bold" : ""}>
                        {adaptiveState.redFlagCount}
                      </span>
                    </div>
                    {adaptiveState.topTriggerQuestionIds.length > 0 && (
                      <div className="pt-1.5 border-t border-[var(--admin-border-subtle)]">
                        <span className="text-[10px] text-[var(--admin-text-muted)] block uppercase">
                          TOP TRIGGER QUESTIONS
                        </span>
                        <span className="text-[11px] text-[var(--admin-text-primary)] break-words">
                          {adaptiveState.topTriggerQuestionIds.join(", ")}
                        </span>
                      </div>
                    )}
                    <div className="pt-1">
                      <Link
                        href={`/doctor/screenings/${review.assessmentId}/review`}
                        className="text-[11px] font-bold underline text-[var(--admin-text-primary)]"
                      >
                        INSPECT FULL RESPONSES →
                      </Link>
                    </div>
                  </div>
                </div>
              )}

              {/* Reports for this Case */}
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                  <h3 className="admin-card-title text-base font-bold">REVIEWED REPORTS</h3>
                  {(review.reviewStatus === "APPROVED" || review.reviewStatus === "RELEASED") && (
                    <button
                      type="button"
                      onClick={handleGenerateReviewedReport}
                      disabled={generatingReport}
                      className="admin-btn-secondary h-7 px-2.5 text-[11px] font-semibold"
                    >
                      {generatingReport ? "Generating…" : "+ Generate"}
                    </button>
                  )}
                </div>

                {reports.length === 0 ? (
                  <div className="p-4 text-center text-xs text-[var(--admin-text-muted)] font-mono">
                    No clinician-reviewed reports generated yet.
                  </div>
                ) : (
                  <div className="divide-y divide-[var(--admin-border)]">
                    {reports.map((rpt) => (
                      <div key={rpt.id} className="py-2 flex items-center justify-between text-xs">
                        <div className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                          {rpt.reportReference}
                        </div>
                        {rpt.status === "AVAILABLE" ? (
                          <a
                            href={reportApi.getDownloadUrl(rpt.id)}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="admin-btn-secondary h-6 px-2 text-[10px] font-bold"
                          >
                            PDF ↓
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

            {/* Right 2 Columns: Clinical Notes & Independent Opinion */}
            <div className="lg:col-span-2 admin-card flex flex-col space-y-4">
              <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                <div>
                  <h2 className="admin-card-title text-base font-bold">
                    CLINICAL OBSERVATIONS & NOTES
                  </h2>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Professional evaluation, risk interpretation, and diagnostic recommendations
                  </p>
                </div>
                {notesSavedMessage && (
                  <span className="text-xs font-mono font-semibold text-emerald-500 animate-in fade-in">
                    ✓ {notesSavedMessage}
                  </span>
                )}
              </div>

              <div className="flex-1 flex flex-col space-y-3">
                <textarea
                  value={noteText}
                  onChange={(e) => setNoteText(e.target.value)}
                  readOnly={review.reviewStatus === "APPROVED" || review.reviewStatus === "RELEASED"}
                  placeholder="Record objective clinical observations, review of behavioral screening questionnaire, relevant developmental history, and recommendations..."
                  rows={14}
                  className="admin-input flex-1 w-full p-4 text-xs sm:text-sm font-sans leading-relaxed resize-none rounded-sm read-only:opacity-80 read-only:cursor-not-allowed"
                />

                <div className="flex items-center justify-between pt-2">
                  <span className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                    {noteText.length} characters recorded
                    {(review.reviewStatus === "APPROVED" || review.reviewStatus === "RELEASED") &&
                      " • LOCKED (FINALIZED)"}
                  </span>
                  {review.reviewStatus !== "APPROVED" && review.reviewStatus !== "RELEASED" && (
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={handleSaveNotes}
                        disabled={savingNotes || !noteText.trim()}
                        className="admin-btn-secondary h-9 px-4 text-xs font-bold"
                      >
                        {savingNotes ? "SAVING DRAFT…" : "SAVE DRAFT NOTES"}
                      </button>
                    </div>
                  )}
                </div>
              </div>

              {review.reviewStatus === "READY_FOR_APPROVAL" && (
                <div className="p-4 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-4">
                  <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--admin-border)] pb-2.5">
                    <div>
                      <div className="font-bold uppercase tracking-wider text-xs text-[var(--admin-text-primary)]">
                        AI VERDICT &amp; FINAL CLINICAL SIGN-OFF
                      </div>
                      <p className="text-[11px] text-[var(--admin-text-muted)] mt-0.5">
                        Confirm or override the preliminary AI screening classification before finalizing.
                      </p>
                    </div>
                    <span className="admin-badge admin-badge-neutral text-[10px] font-mono">
                      AI SIGNAL:{" "}
                      {normalizeClinicalCategory(
                        adaptiveState?.aiPredictedCategory ??
                          adaptiveState?.leadingCategory ??
                          aiPredictedCategory
                      )}
                      {adaptiveState ? ` (${Math.round(adaptiveState.confidence * 100)}%)` : ""}
                    </span>
                  </div>

                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                    <button
                      type="button"
                      onClick={() => {
                        setDoctorVerdict("CORRECT");
                        setDoctorVerifiedCategory(
                          normalizeClinicalCategory(
                            adaptiveState?.aiPredictedCategory ??
                              adaptiveState?.leadingCategory ??
                              aiPredictedCategory
                          )
                        );
                      }}
                      className={`p-3 border rounded-[4px] text-left transition-all ${
                        doctorVerdict === "CORRECT"
                          ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface)] ring-1 ring-[var(--admin-action-bg)]"
                          : "border-[var(--admin-border)] bg-[var(--admin-surface)] opacity-75 hover:opacity-100"
                      }`}
                    >
                      <div className="text-xs font-bold uppercase text-[var(--admin-text-primary)]">
                        ✓ AI CORRECT (CONFIRM)
                      </div>
                      <p className="text-[11px] text-[var(--admin-text-muted)] mt-0.5">
                        Preliminary AI hypothesis aligns with clinical review.
                      </p>
                    </button>

                    <button
                      type="button"
                      onClick={() => setDoctorVerdict("OVERRIDE")}
                      className={`p-3 border rounded-[4px] text-left transition-all ${
                        doctorVerdict === "OVERRIDE"
                          ? "border-amber-500 bg-[var(--admin-surface)] ring-1 ring-amber-500"
                          : "border-[var(--admin-border)] bg-[var(--admin-surface)] opacity-75 hover:opacity-100"
                      }`}
                    >
                      <div className="text-xs font-bold uppercase text-amber-600 dark:text-amber-400">
                        ⚠ OVERRIDE AI VERDICT
                      </div>
                      <p className="text-[11px] text-[var(--admin-text-muted)] mt-0.5">
                        Correct the AI label &amp; queue preference pair for Qwen DPO training.
                      </p>
                    </button>
                  </div>

                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                    <div>
                      <label htmlFor="aiHypSelect" className="admin-label block font-semibold mb-1">
                        PRELIMINARY AI CATEGORY
                      </label>
                      <select
                        id="aiHypSelect"
                        value={aiPredictedCategory}
                        disabled={Boolean(adaptiveState?.aiPredictedCategory || adaptiveState?.leadingCategory)}
                        onChange={(e) => setAiPredictedCategory(e.target.value)}
                        className="admin-input w-full h-9 px-2.5 text-xs disabled:opacity-70"
                      >
                        {CLINICAL_CATEGORIES.map((c) => (
                          <option key={c.value} value={c.value}>
                            {c.label}
                          </option>
                        ))}
                      </select>
                    </div>

                    <div>
                      <label htmlFor="docVerSelect" className="admin-label block font-semibold mb-1">
                        DOCTOR VERIFIED CATEGORY *
                      </label>
                      <select
                        id="docVerSelect"
                        value={doctorVerifiedCategory}
                        onChange={(e) => {
                          const next = e.target.value;
                          setDoctorVerifiedCategory(next);
                          const baseline = normalizeClinicalCategory(
                            adaptiveState?.aiPredictedCategory ??
                              adaptiveState?.leadingCategory ??
                              aiPredictedCategory
                          );
                          setDoctorVerdict(next === baseline ? "CORRECT" : "OVERRIDE");
                        }}
                        className="admin-input w-full h-9 px-2.5 text-xs font-semibold"
                      >
                        {CLINICAL_CATEGORIES.map((c) => (
                          <option key={c.value} value={c.value}>
                            {c.label}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>

                  <div>
                    <label htmlFor="approveCommentsInput" className="admin-label block text-xs font-semibold mb-1">
                      APPROVAL SIGN-OFF COMMENTS
                    </label>
                    <input
                      id="approveCommentsInput"
                      type="text"
                      value={approveComments}
                      onChange={(e) => setApproveComments(e.target.value)}
                      placeholder="Optional sign-off comments or institutional remarks..."
                      className="admin-input w-full h-9 px-3 text-xs"
                    />
                  </div>

                  <label className="flex items-start gap-2.5 p-2.5 rounded border border-[var(--admin-border)] bg-[var(--admin-surface)] cursor-pointer text-xs">
                    <input
                      type="checkbox"
                      checked={trainingConsentGranted}
                      onChange={(e) => setTrainingConsentGranted(e.target.checked)}
                      className="mt-0.5"
                    />
                    <span className="text-[var(--admin-text-secondary)] leading-snug">
                      <strong className="text-[var(--admin-text-primary)]">
                        Include de-identified verdict in Admin Qwen fine-tuning queue (DPDP Consent Opt-In)
                      </strong>{" "}
                      — sends Before/After PDF references and scrubbed clinical notes to `ai-model-service`.
                    </span>
                  </label>

                  <div className="flex justify-end">
                    <button
                      type="button"
                      onClick={handleApproveReview}
                      disabled={submittingAction}
                      className="admin-btn-primary h-9 px-5 text-xs font-bold"
                    >
                      {submittingAction
                        ? "APPROVING…"
                        : doctorVerdict === "OVERRIDE"
                        ? "CONFIRM OVERRIDE & SIGN"
                        : "CONFIRM APPROVAL & SIGN"}
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Request Information Modal */}
      {infoModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-in fade-in duration-150">
          <div className="admin-card max-w-lg w-full space-y-4 shadow-2xl p-6 bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] rounded">
            <div className="flex items-start justify-between pb-3 border-b border-[var(--admin-border)]">
              <div>
                <h3 className="text-base font-bold text-[var(--admin-text-primary)] uppercase tracking-wide">
                  Request Additional Information
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Request specific clarification or follow-up from the caregiver
                </p>
              </div>
              <button
                type="button"
                onClick={() => setInfoModalOpen(false)}
                className="p-1 text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                aria-label="Close modal"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            <div className="space-y-3 text-xs">
              <div className="space-y-1">
                <label className="admin-label block font-semibold">REASON FOR REQUEST *</label>
                <input
                  type="text"
                  value={infoReason}
                  onChange={(e) => setInfoReason(e.target.value)}
                  placeholder="e.g. Inconclusive behavioral observation on Item #14"
                  className="admin-input w-full h-9 px-3"
                />
              </div>

              <div className="space-y-1">
                <label className="admin-label block font-semibold">SPECIFIC QUESTION</label>
                <textarea
                  value={infoQuestion}
                  onChange={(e) => setInfoQuestion(e.target.value)}
                  placeholder="Specific query for the parent/caregiver..."
                  rows={3}
                  className="admin-input w-full p-2.5 resize-none"
                />
              </div>
            </div>

            <div className="flex justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setInfoModalOpen(false)}
                className="admin-btn-secondary h-[40px] px-5 text-xs font-semibold"
              >
                CANCEL
              </button>
              <button
                type="button"
                onClick={handleRequestInformation}
                disabled={submittingAction || !infoReason.trim()}
                className="admin-btn-primary h-[40px] px-6 text-xs font-bold shadow-sm"
              >
                {submittingAction ? "SUBMITTING…" : "SEND REQUEST"}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Return for Revision Modal */}
      {returnModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-in fade-in duration-150">
          <div className="admin-card max-w-lg w-full space-y-4 shadow-2xl p-6 bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] rounded">
            <div className="flex items-start justify-between pb-3 border-b border-[var(--admin-border)]">
              <div>
                <h3 className="text-base font-bold text-[var(--admin-text-primary)] uppercase tracking-wide">
                  Return Review for Revision
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Return draft to authoring clinician for note revisions
                </p>
              </div>
              <button
                type="button"
                onClick={() => setReturnModalOpen(false)}
                className="p-1 text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                aria-label="Close modal"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            <div className="space-y-1 text-xs">
              <label className="admin-label block font-semibold">REVISION REASON *</label>
              <textarea
                value={returnReason}
                onChange={(e) => setReturnReason(e.target.value)}
                placeholder="Explain the required revisions or additional context needed..."
                rows={3}
                className="admin-input w-full p-2.5 resize-none"
              />
            </div>

            <div className="flex justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setReturnModalOpen(false)}
                className="admin-btn-secondary h-[40px] px-5 text-xs font-semibold"
              >
                CANCEL
              </button>
              <button
                type="button"
                onClick={handleReturnReview}
                disabled={submittingAction || !returnReason.trim()}
                className="admin-btn-primary h-[40px] px-6 text-xs font-bold shadow-sm text-amber-400"
              >
                {submittingAction ? "RETURNING…" : "RETURN TO DRAFT"}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Monochrome Confirmation Modal for Submit / Approve / Release */}
      {confirmAction && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="confirm-review-action-title"
          className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/60 backdrop-blur-sm animate-in fade-in duration-150"
        >
          <div className="admin-card max-w-md w-full space-y-4 shadow-2xl p-6 bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] rounded">
            <div className="flex items-start justify-between pb-3 border-b border-[var(--admin-border)]">
              <div>
                <h3
                  id="confirm-review-action-title"
                  className="text-base font-bold text-[var(--admin-text-primary)] uppercase tracking-wide"
                >
                  {confirmAction === "SUBMIT"
                    ? "Submit Review for Approval"
                    : confirmAction === "APPROVE"
                    ? "Confirm Clinical Sign-Off"
                    : "Release Report to Caregiver"}
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-1">
                  {confirmAction === "SUBMIT"
                    ? "Save your latest clinical notes and move this review to READY FOR APPROVAL."
                    : confirmAction === "APPROVE"
                    ? "Sign off this clinical review and record your AI agreement/override verdict in the audit trail."
                    : "Make the clinician-reviewed PDF report visible and downloadable in the caregiver's portal."}
                </p>
              </div>
              <button
                type="button"
                onClick={() => setConfirmAction(null)}
                className="p-1 text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
                aria-label="Close confirmation dialog"
              >
                <CloseIcon className="w-5 h-5" />
              </button>
            </div>

            <div className="flex justify-end gap-2.5 pt-2">
              <button
                type="button"
                onClick={() => setConfirmAction(null)}
                className="admin-btn-secondary h-[40px] px-5 text-xs font-semibold"
              >
                CANCEL
              </button>
              <button
                type="button"
                disabled={submittingAction}
                onClick={() => {
                  if (confirmAction === "SUBMIT") executeSubmitReview();
                  else if (confirmAction === "APPROVE") executeApproveReview();
                  else executeReleaseReview();
                }}
                className="admin-btn-primary h-[40px] px-6 text-xs font-bold shadow-sm"
              >
                {confirmAction === "SUBMIT"
                  ? "CONFIRM SUBMIT"
                  : confirmAction === "APPROVE"
                  ? "CONFIRM APPROVAL"
                  : "CONFIRM RELEASE"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
