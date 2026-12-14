"use client";

import { useState } from "react";
import Link from "next/link";
import { CandidateConfirmation } from "@/components/chat/candidate-confirmation";
import { inferIntakeField, IntakeForm } from "@/components/chat/intake-form";
import { QuestionForm } from "@/components/chat/question-form";
import { QuestionAudio } from "@/components/chat/question-audio";
import { CheckIcon, PauseIcon, PlayIcon, RefreshIcon, ShieldIcon, WarningIcon } from "@/components/ui/icons";
import type {
  ConversationResponse,
  IntakeResponsePayload,
  InteractionMode,
} from "@/types/conversation";

interface AnswerPanelProps {
  current: ConversationResponse;
  questionText: string | null;
  questionLanguage: string;
  interactionMode?: InteractionMode;
  busy: boolean;
  pendingLabel: string | null;
  onIntake: (payload: IntakeResponsePayload) => void;
  onStructuredAnswer: (optionCode: string) => void;
  onFreeText: (text: string) => void;
  onConfirmCandidate: () => void;
  onRejectCandidate: () => void;
  onResume: () => void;
  onSubmitAssessment: () => void;
  onRefresh: () => void;
}

function formatQuestionnaireBadge(code: string, version: number): string {
  const normalized = code.toUpperCase();
  if (normalized.includes("DEV_COMMON") || normalized.includes("COMMON")) {
    return `CASST SCREENING • V${version}`;
  }
  if (normalized.includes("DEV_ASD") || normalized.includes("ASD")) {
    return `CASST AUTISM (ASD) • V${version}`;
  }
  if (normalized.includes("DEV_ADHD") || normalized.includes("ADHD")) {
    return `CASST ADHD • V${version}`;
  }
  if (normalized.includes("COMBINED")) {
    return `CASST COMBINED • V${version}`;
  }
  return `${code.replace(/_/g, " ")} • V${version}`;
}

function cleanClinicalQuestionText(text: string): string {
  return text
    .replace(/^SYNTHETIC\s+DEVELOPMENT\s+FIXTURE\s+ONLY:\s*/i, "")
    .replace(/^TEST\s+ITEM\s*\([^)]*\):\s*/i, "")
    .replace(/^परीक्षण\s+आइटम\s*\([^)]*\):\s*/i, "")
    .trim();
}

export function AnswerPanel({
  current,
  questionText,
  questionLanguage,
  interactionMode = "TEXT_AND_AUDIO",
  busy,
  pendingLabel,
  onIntake,
  onStructuredAnswer,
  onFreeText,
  onConfirmCandidate,
  onRejectCandidate,
  onResume,
  onSubmitAssessment,
  onRefresh,
}: AnswerPanelProps) {
  const [audioSpeaking, setAudioSpeaking] = useState(false);
  const [exampleOpenForQuestionId, setExampleOpenForQuestionId] = useState<string | null>(null);
  const prompt = current.message?.text ?? "";

  if (current.nextAction === "PAUSED" || current.conversationStatus === "PAUSED") {
    return (
      <StatusCard
        icon={<PauseIcon className="size-5" />}
        eyebrow="Assessment paused"
        title="Your confirmed answers are preserved"
        description="Resume this same conversation when you are ready. A new assessment will not be created."
      >
        <button
          type="button"
          className="admin-btn-primary mt-4 h-[38px] px-5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2"
          onClick={onResume}
          disabled={busy}
        >
          {busy ? <span className="loading-dot" aria-hidden="true" /> : <PlayIcon className="size-4" />}
          {busy ? "Resuming…" : "Resume assessment"}
        </button>
      </StatusCard>
    );
  }

  if (current.nextAction === "SUBMITTED" || current.assessmentStatus === "SUBMITTED") {
    return (
      <StatusCard
        icon={<CheckIcon className="size-5" />}
        eyebrow="Responses submitted"
        title="The questionnaire workflow is complete"
        description="Your response history remains available above. This submitted state is not a medical diagnosis."
      >
        {current.submissionReference && (
          <p className="mt-3 break-all rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] px-3 py-2 font-mono text-xs text-[var(--admin-text-secondary)]">
            Submission reference: {current.submissionReference}
          </p>
        )}
        <div className="mt-5 flex flex-wrap items-center gap-3">
          {current.assessmentId && (
            <Link
              className="admin-btn-primary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2"
              href={`/parent/assessments/${current.assessmentId}/summary`}
            >
              View Screening Summary &amp; Results →
            </Link>
          )}
          <Link
            className="admin-btn-secondary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center"
            href="/parent/dashboard"
          >
            Return to dashboard
          </Link>
        </div>
      </StatusCard>
    );
  }

  if (current.nextAction === "READY_TO_SUBMIT") {
    return (
      <StatusCard
        icon={<CheckIcon className="size-5" />}
        eyebrow="Questionnaire complete"
        title="Your responses are ready to submit"
        description="Submit the authoritative assessment state when you are ready. This action does not generate a diagnosis or report."
      >
        <button
          type="button"
          className="admin-btn-primary mt-4 h-[38px] px-5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2"
          onClick={onSubmitAssessment}
          disabled={busy}
        >
          {busy ? <span className="loading-dot" aria-hidden="true" /> : <CheckIcon className="size-4" />}
          {busy ? "Submitting assessment…" : "Submit assessment"}
        </button>
      </StatusCard>
    );
  }

  if (current.nextAction === "INSUFFICIENT_INFORMATION") {
    return (
      <StatusCard
        icon={<WarningIcon className="size-5" />}
        eyebrow="Assessment update"
        title="More confirmed information is needed"
        description={prompt || "The assessment does not currently contain enough confirmed information to continue."}
      >
        <button
          type="button"
          className="admin-btn-secondary mt-4 h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
          onClick={onRefresh}
          disabled={busy}
        >
          <RefreshIcon className="size-4" /> Refresh status
        </button>
      </StatusCard>
    );
  }

  if (current.nextAction === "CLINICAL_REVIEW_REQUIRED") {
    return (
      <StatusCard
        icon={<ShieldIcon className="size-5" />}
        eyebrow="Safety response"
        title="Please arrange a clinician review"
        description={prompt || "Your confirmed answers are saved. Please submit them for clinical follow-up."}
      >
        <div
          className="mt-4 rounded-[4px] border border-amber-500/40 bg-amber-500/10 px-4 py-3 text-xs leading-relaxed text-[var(--admin-text-primary)]"
          role="alert"
          aria-live="assertive"
        >
          <strong className="block font-bold">Need help right now?</strong>
          <span>
            This chat is not monitored in real time. If anyone is in immediate danger, contact your local emergency services now.
          </span>
        </div>
        <div className="mt-5 flex flex-wrap items-center gap-3">
          <button
            type="button"
            className="admin-btn-primary h-[38px] px-5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2"
            onClick={onSubmitAssessment}
            disabled={busy}
          >
            {busy ? <span className="loading-dot" aria-hidden="true" /> : <ShieldIcon className="size-4" />}
            {busy ? "Submitting…" : "Submit for clinical review"}
          </button>
          <Link
            className="admin-btn-secondary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center"
            href="/parent/dashboard"
          >
            Return to dashboard
          </Link>
        </div>
      </StatusCard>
    );
  }

  if (current.nextAction === "CONTENT_UNAVAILABLE") {
    return (
      <StatusCard
        icon={<WarningIcon className="size-5" />}
        eyebrow="Content unavailable"
        title="This question cannot be displayed safely"
        description="Your place is preserved. The interface will not invent missing or unreviewed questionnaire content."
      >
        <button
          type="button"
          className="admin-btn-secondary mt-4 h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
          onClick={onRefresh}
          disabled={busy}
        >
          <RefreshIcon className="size-4" /> Try loading again
        </button>
      </StatusCard>
    );
  }

  if (current.assessmentStatus === "INTAKE_IN_PROGRESS") {
    const field = inferIntakeField(prompt);
    if (!field) {
      return (
        <StatusCard
          icon={<WarningIcon className="size-5" />}
          eyebrow="Intake unavailable"
          title="This intake prompt is not recognised"
          description="The backend did not provide a structured intake field, so the interface will not guess which value to submit."
        >
          <button
            type="button"
            className="admin-btn-secondary mt-4 h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
            onClick={onRefresh}
            disabled={busy}
          >
            <RefreshIcon className="size-4" /> Reload prompt
          </button>
        </StatusCard>
      );
    }
    let displayPrompt = prompt;
    if (field === "PRESENTING_CONCERNS") {
      const lower = prompt.toLowerCase();
      if (
        prompt.includes("ATTENTION_CONCENTRATION") ||
        lower.includes("select one or more") ||
        lower.includes("presenting concerns:") ||
        lower.includes("presenting concern:")
      ) {
        displayPrompt = "Please select one or more areas of developmental concern (e.g. social communication, attention, speech):";
      }
    }

    return (
      <section className="admin-card rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 sm:p-6 shadow-sm" aria-labelledby="current-prompt">
        <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">Getting started</p>
        <h2 id="current-prompt" className="mt-1 text-base sm:text-lg font-bold text-[var(--admin-text-primary)] leading-snug" lang={current.message?.language ?? current.language}>
          {displayPrompt}
        </h2>
        <IntakeForm key={field} field={field} busy={busy} onSubmit={onIntake} />
      </section>
    );
  }

  if (current.candidateAnswer && current.nextAction === "AWAIT_USER_CONFIRMATION") {
    return (
      <section className="admin-card rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 sm:p-6 shadow-sm" aria-labelledby="current-question">
        <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">Current question</p>
        <h2 id="current-question" className="mt-1 text-base sm:text-lg font-bold text-[var(--admin-text-primary)] leading-snug" lang={questionLanguage}>
          {questionText ? cleanClinicalQuestionText(questionText) : "Please confirm the proposed answer for the current question."}
        </h2>
        <CandidateConfirmation
          candidate={current.candidateAnswer}
          busy={busy}
          onConfirm={onConfirmCandidate}
          onChange={onRejectCandidate}
        />
      </section>
    );
  }

  if (current.question) {
    const displayQuestionText = questionText || current.message?.text || "Please select an answer to continue:";
    const showExample = exampleOpenForQuestionId === current.question.questionId;
    const exampleToggleLabel = questionLanguage === "hi"
      ? (showExample ? "उदाहरण छिपाएँ" : "उदाहरण देखें (समझ नहीं आया?)")
      : questionLanguage === "hi-Latn"
      ? (showExample ? "Example chhupayein" : "Example dekhein (Samajh nahi aaya?)")
      : (showExample ? "Hide example" : "Explain with an example");
    const exampleCopy = current.question.exampleText?.trim() || (
      questionLanguage === "hi"
        ? "रोज़मर्रा के घर या बाहर के सामान्य व्यवहार के बारे में सोचें। यदि पक्का न हो तो 'पता नहीं' चुनें।"
        : questionLanguage === "hi-Latn"
        ? "Roz ki ghar ya bahar ki situations ke baare mein sochein. Agar pakka na ho toh 'Pata nahi' chunein."
        : "Think about everyday situations at home or outside with family and peers. If unsure, choose 'Not sure'."
    );

    return (
      <section className="admin-card rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-3.5 sm:p-4 shadow-sm space-y-2.5" aria-labelledby="current-question">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--admin-border-subtle)] pb-2">
          <div className="flex items-center gap-2">
            <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">Current question</p>
            <span className="px-2 py-0.5 rounded-[4px] border border-[var(--admin-border-subtle)] bg-[var(--admin-surface-subtle)] text-[10px] font-mono text-[var(--admin-text-muted)] uppercase">
              {interactionMode === "TEXT_ONLY" ? "TEXT ONLY" : interactionMode === "AUDIO_ONLY" ? "AUDIO ONLY" : "TEXT + AUDIO"}
            </span>
          </div>
          <span className="px-2 py-0.5 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[10px] font-mono font-bold text-[var(--admin-text-muted)] uppercase">
            {formatQuestionnaireBadge(current.question.questionnaireCode, current.question.questionnaireVersion)}
          </span>
        </div>
        <h2 id="current-question" className="text-sm sm:text-base font-bold text-[var(--admin-text-primary)] leading-snug" lang={questionLanguage}>
          {cleanClinicalQuestionText(displayQuestionText)}
        </h2>
        <div className="flex flex-wrap items-center gap-2">
          {interactionMode !== "TEXT_ONLY" && (
            <QuestionAudio
              key={`${current.question.questionId}-${current.question.questionnaireVersion}-${questionLanguage}-${interactionMode}`}
              conversationId={current.conversationId}
              questionId={current.question.questionId}
              questionnaireVersion={current.question.questionnaireVersion}
              language={questionLanguage}
              autoPlay={interactionMode === "AUDIO_ONLY"}
              onSpeakingChange={setAudioSpeaking}
            />
          )}
          <button
            type="button"
            className="admin-btn-secondary h-[32px] px-3 text-[11px] font-bold uppercase rounded-[4px]"
            aria-expanded={showExample}
            onClick={() =>
              setExampleOpenForQuestionId((prev) =>
                prev === current.question?.questionId ? null : (current.question?.questionId ?? null),
              )
            }
          >
            {exampleToggleLabel}
          </button>
        </div>
        {showExample && (
          <div
            className="rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] px-3 py-2 text-xs text-[var(--admin-text-secondary)] leading-relaxed"
            role="note"
            lang={questionLanguage}
          >
            {exampleCopy}
          </div>
        )}
        <QuestionForm
          key={`${current.question.questionId}-${current.question.questionnaireVersion}`}
          conversationId={current.conversationId}
          question={current.question}
          interactionMode={interactionMode}
          audioSpeaking={audioSpeaking}
          autoSubmitOnSelect
          busy={busy}
          onStructuredAnswer={onStructuredAnswer}
          onFreeText={onFreeText}
        />
        {pendingLabel && <p className="sr-only" role="status">{pendingLabel}</p>}
      </section>
    );
  }

  return (
    <StatusCard
      icon={<WarningIcon className="size-5" />}
      eyebrow="Question unavailable"
      title="The current response schema is incomplete"
      description="No answer control has been guessed. Reload the authoritative question after checking the backend services."
    >
      <button
        type="button"
        className="admin-btn-secondary mt-4 h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
        onClick={onRefresh}
        disabled={busy}
      >
        <RefreshIcon className="size-4" /> Reload question
      </button>
    </StatusCard>
  );
}

interface StatusCardProps {
  icon: React.ReactNode;
  eyebrow: string;
  title: string;
  description: string;
  children?: React.ReactNode;
}

function StatusCard({ icon, eyebrow, title, description, children }: StatusCardProps) {
  return (
    <section className="admin-card rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 sm:p-6 shadow-sm" aria-labelledby="status-card-title">
      <div className="flex items-start gap-4">
        <span className="w-10 h-10 rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center shrink-0 text-[var(--admin-text-primary)]">
          {icon}
        </span>
        <div className="flex-1">
          <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">{eyebrow}</p>
          <h2 id="status-card-title" className="mt-1 text-base sm:text-lg font-bold text-[var(--admin-text-primary)] uppercase tracking-tight">{title}</h2>
          <p className="mt-1.5 text-xs text-[var(--admin-text-secondary)] leading-relaxed">{description}</p>
          {children}
        </div>
      </div>
    </section>
  );
}
