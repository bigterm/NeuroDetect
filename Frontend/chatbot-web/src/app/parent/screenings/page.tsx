"use client";

import { Suspense, useEffect, useState } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { identityApi, type Child } from "@/lib/api/identity-client";
import { questionnaireApi, type QuestionnaireSummary } from "@/lib/api/questionnaire-client";
import { conversationApi } from "@/lib/api/conversation-client";
import { createRequestId } from "@/lib/request-id";
import { LAST_CONVERSATION_KEY } from "@/lib/browser-storage";
import type { InteractionMode, StartConversationRequest, SupportedLanguage } from "@/types/conversation";
import {
  AssessmentIcon,
  CheckIcon,
  AlertCircleIcon,
} from "@/components/admin/admin-icons";

type SupportedQuestionnaireCode = NonNullable<StartConversationRequest["questionnaireCode"]>;

function isSupportedQuestionnaireCode(code: string): code is SupportedQuestionnaireCode {
  return (
    code === "CASST_ASD_PARENT" ||
    code === "CASST_ADHD_PARENT" ||
    code === "CASST_COMBINED_PARENT"
  );
}

function calculateAge(birthDateStr: string | null): string {
  if (!birthDateStr) return "Age not specified";
  const birth = new Date(birthDateStr);
  if (isNaN(birth.getTime())) return "Age not specified";
  const now = new Date();
  const months = (now.getFullYear() - birth.getFullYear()) * 12 + (now.getMonth() - birth.getMonth());
  if (months < 12) return `${months} months`;
  const years = Math.floor(months / 12);
  const remainingMonths = months % 12;
  return `${years} yrs ${remainingMonths > 0 ? `${remainingMonths} mo` : ""}`;
}

function ScreeningCenterContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const preselectedChildId = searchParams.get("childId");

  const [children, setChildren] = useState<Child[]>([]);
  const [questionnaires, setQuestionnaires] = useState<QuestionnaireSummary[]>([]);
  const [selectedChildId, setSelectedChildId] = useState<string>(preselectedChildId || "");
  const [selectedQuestionnaireCode, setSelectedQuestionnaireCode] = useState<string>("");
  const [selectedLanguage, setSelectedLanguage] = useState<SupportedLanguage>("en");
  const [selectedMode, setSelectedMode] = useState<InteractionMode>("TEXT_AND_AUDIO");
  const [consentState, setConsentState] = useState<{ childId: string; active: boolean } | null>(null);
  const [loading, setLoading] = useState(true);
  const [starting, setStarting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!selectedChildId) return;
    let active = true;
    identityApi.getChild(selectedChildId)
      .then((detail) => {
        if (active) setConsentState({ childId: selectedChildId, active: detail.hasActiveConsent });
      })
      .catch(() => {
        if (active) setConsentState({ childId: selectedChildId, active: false });
      });
    return () => {
      active = false;
    };
  }, [selectedChildId]);

  useEffect(() => {
    let active = true;
    async function loadScreeningData() {
      const [childrenResult, questionnairesResult] = await Promise.allSettled([
        identityApi.getChildren(),
        questionnaireApi.listQuestionnaires(),
      ]);
      if (!active) return;

      if (childrenResult.status === "fulfilled") {
        setChildren(childrenResult.value);
        if (!preselectedChildId && childrenResult.value.length > 0) {
          setSelectedChildId(childrenResult.value[0].id);
        }
      } else {
        setError(
          childrenResult.reason instanceof Error
            ? childrenResult.reason.message
            : "Failed to load child profiles",
        );
      }

      if (questionnairesResult.status === "fulfilled") {
        setQuestionnaires(questionnairesResult.value);
        const preferred =
          questionnairesResult.value.find((q) => q.code === "CASST_COMBINED_PARENT") ??
          questionnairesResult.value[0];
        setSelectedQuestionnaireCode(preferred?.code ?? "");
      } else {
        setError(
          questionnairesResult.reason instanceof Error
            ? questionnairesResult.reason.message
            : "Failed to load published screening instruments",
        );
      }
      setLoading(false);
    }

    void loadScreeningData();
    return () => {
      active = false;
    };
  }, [preselectedChildId]);

  const selectedChild = children.find((c) => c.id === selectedChildId);
  const selectedQuestionnaire = questionnaires.find((q) => q.code === selectedQuestionnaireCode);
  const consentActive = consentState?.childId === selectedChildId ? consentState.active : null;

  async function handleStart() {
    if (!selectedChildId) {
      setError("Please select a child to proceed.");
      return;
    }
    if (!selectedQuestionnaireCode) {
      setError("Please select a screening instrument to proceed.");
      return;
    }
    if (!isSupportedQuestionnaireCode(selectedQuestionnaireCode)) {
      setError("The selected screening instrument is not supported.");
      return;
    }
    if (!selectedQuestionnaire || !Number.isInteger(selectedQuestionnaire.publishedVersion)) {
      setError("The selected screening instrument has no published version. Refresh the instrument list and try again.");
      return;
    }
    if (consentActive === false) {
      router.push(`/parent/children/${selectedChildId}/consent?required=true`);
      return;
    }

    setStarting(true);
    setError(null);
    try {
      const conv = await conversationApi.start({
        language: selectedLanguage,
        interactionMode: selectedMode,
        clientRequestId: createRequestId("start"),
        participantReference: selectedChildId,
        questionnaireCode: selectedQuestionnaireCode,
        questionnaireVersion: selectedQuestionnaire.publishedVersion,
      });
      window.localStorage.setItem(LAST_CONVERSATION_KEY, conv.conversationId);
      try {
        await identityApi.startChildAssessment(
          selectedChildId,
          selectedLanguage,
          conv.conversationId,
          conv.assessmentId,
        );
      } catch {
        // Non-blocking identity tracking
      }
      router.push(`/chat/${conv.conversationId}`);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to start screening session";
      setError(msg);
      setStarting(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL INTAKE // SCREENING CENTER"
        title="SCREENING / CENTER"
        subtitle="Complete authorized developmental screening assessments for your child"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/parent/children"
              className="admin-btn-secondary h-[44px] min-w-[150px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs"
            >
              <span>← MY CHILDREN</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full max-w-5xl mx-auto min-w-0">
        <AdminAlert error={error} onRetry={() => window.location.reload()} />

        {loading ? (
          <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading screening instruments and child profiles…
          </div>
        ) : children.length === 0 ? (
          <div className="admin-card p-12 text-center space-y-2">
            <div className="font-bold text-[var(--admin-text-primary)] uppercase text-base">
              NO CHILD PROFILES LINKED
            </div>
            <p className="text-xs text-[var(--admin-text-muted)] max-w-md mx-auto">
              You must have an authorized child profile linked to your caregiver account to begin a developmental screening assessment.
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-5">
            {/* Left 2 Cols: Selection Flow */}
            <div className="lg:col-span-2 space-y-5">
              {/* Step 1: Select Child */}
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-2 border-b border-[var(--admin-border)]">
                  <h2 className="admin-card-title text-sm font-bold uppercase">
                    1. SELECT CHILD FOR SCREENING
                  </h2>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  {children.map((child) => {
                    const isSelected = child.id === selectedChildId;
                    return (
                      <button
                        key={child.id}
                        type="button"
                        onClick={() => setSelectedChildId(child.id)}
                        className={`p-4 border rounded-[4px] text-left transition-all flex flex-col justify-between ${
                          isSelected
                            ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)]"
                            : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-text-muted)]"
                        }`}
                      >
                        <div className="flex items-center justify-between w-full">
                          <span className="font-bold text-sm text-[var(--admin-text-primary)]">
                            {child.displayName}
                          </span>
                          {isSelected && (
                            <span className="w-5 h-5 rounded-[2px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] inline-flex items-center justify-center text-xs font-bold">
                              ✓
                            </span>
                          )}
                        </div>
                        <div className="pt-2 mt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-xs text-[var(--admin-text-muted)]">
                          <span>Age: {calculateAge(child.birthDate)}</span>
                          <span className="font-mono text-[10px] uppercase text-[var(--admin-text-muted)]">
                            ID: {child.id.slice(0, 6)}…
                          </span>
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Step 2: Select Screening Questionnaire */}
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-2 border-b border-[var(--admin-border)]">
                  <h2 className="admin-card-title text-sm font-bold uppercase">
                    2. SELECT DEVELOPMENTAL INSTRUMENT
                  </h2>
                </div>

                <div className="space-y-3">
                  {questionnaires.length === 0 && (
                    <p
                      className="rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] p-3 text-xs text-[var(--admin-text-secondary)]"
                      role="status"
                    >
                      No published screening instruments are available from the Admin Question Bank yet.
                      Please try again after an administrator publishes an instrument.
                    </p>
                  )}
                  {questionnaires.map((q) => {
                    const isSelected = q.code === selectedQuestionnaireCode;
                    return (
                      <button
                        key={q.code}
                        type="button"
                        onClick={() => setSelectedQuestionnaireCode(q.code)}
                        className={`w-full p-4 border rounded-[4px] text-left transition-all ${
                          isSelected
                            ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)]"
                            : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-text-muted)]"
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <div className="flex items-center gap-2">
                            <span className="admin-badge admin-badge-neutral text-[10px] font-mono">
                              {q.category}
                            </span>
                            <span className="font-bold text-sm text-[var(--admin-text-primary)]">
                              {q.name}
                            </span>
                          </div>
                          {isSelected && (
                            <span className="w-5 h-5 rounded-[2px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] inline-flex items-center justify-center text-xs font-bold">
                              ✓
                            </span>
                          )}
                        </div>
                        <p className="mt-1 text-xs text-[var(--admin-text-secondary)] leading-relaxed">
                          {q.description}
                        </p>
                        <div className="mt-2 text-[10px] text-[var(--admin-text-muted)] font-mono">
                          Target Age: {q.minimumAgeMonths ?? "—"}–{q.maximumAgeMonths ?? "—"} Months • Published Version {q.publishedVersion}
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Step 3: Choose Screening Language */}
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-2 border-b border-[var(--admin-border)]">
                  <h2 className="admin-card-title text-sm font-bold uppercase">
                    3. CHOOSE SCREENING LANGUAGE
                  </h2>
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  {(
                    [
                      { code: "en", label: "English", hint: "Simple everyday English" },
                      { code: "hi", label: "हिन्दी (Hindi)", hint: "सरल हिन्दी में सवाल और आवाज़" },
                      { code: "hi-Latn", label: "Hinglish", hint: "Roman Hindi — bolne aur padhne mein aasaan" },
                    ] as const
                  ).map((lang) => {
                    const active = selectedLanguage === lang.code;
                    return (
                      <button
                        key={lang.code}
                        type="button"
                        onClick={() => setSelectedLanguage(lang.code)}
                        className={`p-3.5 border rounded-[4px] text-left transition-all ${
                          active
                            ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)]"
                            : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-text-muted)]"
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <span className="font-bold text-sm text-[var(--admin-text-primary)]">{lang.label}</span>
                          {active && (
                            <span className="w-5 h-5 rounded-[2px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] inline-flex items-center justify-center text-xs font-bold">
                              ✓
                            </span>
                          )}
                        </div>
                        <p className="mt-1 text-[11px] text-[var(--admin-text-muted)] leading-snug">{lang.hint}</p>
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Step 4: Choose Interaction Mode */}
              <div className="admin-card space-y-3">
                <div className="flex items-center justify-between pb-2 border-b border-[var(--admin-border)]">
                  <h2 className="admin-card-title text-sm font-bold uppercase">
                    4. CHOOSE INTERACTION MODE
                  </h2>
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                  {(
                    [
                      {
                        mode: "TEXT_ONLY",
                        title: "Text Only",
                        desc: "Quiet reading & tapping/typing answers without audio prompts.",
                      },
                      {
                        mode: "TEXT_AND_AUDIO",
                        title: "Text + Audio",
                        desc: "Read questions, listen aloud on demand, and reply by tap, text, or voice.",
                      },
                      {
                        mode: "AUDIO_ONLY",
                        title: "Audio Only",
                        desc: "Hands-free voice-first mode — questions auto-read aloud with echo-safe voice reply.",
                      },
                    ] as const
                  ).map((item) => {
                    const active = selectedMode === item.mode;
                    return (
                      <button
                        key={item.mode}
                        type="button"
                        onClick={() => setSelectedMode(item.mode)}
                        className={`p-3.5 border rounded-[4px] text-left transition-all ${
                          active
                            ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)]"
                            : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-text-muted)]"
                        }`}
                      >
                        <div className="flex items-center justify-between">
                          <span className="font-bold text-sm text-[var(--admin-text-primary)]">{item.title}</span>
                          {active && (
                            <span className="w-5 h-5 rounded-[2px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] inline-flex items-center justify-center text-xs font-bold">
                              ✓
                            </span>
                          )}
                        </div>
                        <p className="mt-1 text-[11px] text-[var(--admin-text-muted)] leading-snug">{item.desc}</p>
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>

            {/* Right Column: Pre-Flight Verification & Start Action */}
            <div className="space-y-5">
              <div className="admin-card space-y-4 sticky top-6">
                <h3 className="admin-card-title text-sm font-bold uppercase border-b border-[var(--admin-border)] pb-2">
                  SCREENING PRE-FLIGHT CHECK
                </h3>

                {selectedChild && (
                  <div className="space-y-3 text-xs">
                    <div>
                      <span className="text-[var(--admin-text-muted)] block text-[10px] font-mono uppercase">
                        CHILD PARTICIPANT
                      </span>
                      <span className="font-bold text-sm text-[var(--admin-text-primary)]">
                        {selectedChild.displayName}
                      </span>
                    </div>

                    <div>
                      <span className="text-[var(--admin-text-muted)] block text-[10px] font-mono uppercase">
                        INSTRUMENT
                      </span>
                      <span className="font-semibold text-[var(--admin-text-primary)]">
                        {selectedQuestionnaire?.name || "Standard Screener"}
                      </span>
                    </div>

                    <div className="grid grid-cols-2 gap-2 pt-2 border-t border-[var(--admin-border-subtle)]">
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px] font-mono uppercase">
                          LANGUAGE
                        </span>
                        <span className="font-semibold text-[var(--admin-text-primary)]">
                          {selectedLanguage === "hi"
                            ? "हिन्दी (Hindi)"
                            : selectedLanguage === "hi-Latn"
                            ? "Hinglish"
                            : "English"}
                        </span>
                      </div>
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px] font-mono uppercase">
                          MODE
                        </span>
                        <span className="font-semibold text-[var(--admin-text-primary)]">
                          {selectedMode === "TEXT_ONLY"
                            ? "Text Only"
                            : selectedMode === "AUDIO_ONLY"
                            ? "Audio Only"
                            : "Text + Audio"}
                        </span>
                      </div>
                    </div>

                    <div className="pt-2 border-t border-[var(--admin-border-subtle)]">
                      <span className="text-[var(--admin-text-muted)] block text-[10px] font-mono uppercase">
                        CONSENT STATUS
                      </span>
                      {consentActive === true ? (
                        <div className="flex items-center gap-1.5 text-emerald-500 font-semibold mt-1">
                          <CheckIcon className="w-4 h-4" />
                          <span>Active Consent Verified</span>
                        </div>
                      ) : consentActive === false ? (
                        <div className="space-y-2 mt-1">
                          <div className="flex items-center gap-1.5 text-amber-500 font-semibold">
                            <AlertCircleIcon className="w-4 h-4" />
                            <span>Consent Signature Required</span>
                          </div>
                          <Link
                            href={`/parent/children/${selectedChildId}/consent?required=true`}
                            className="admin-btn-secondary w-full h-8 px-3 text-[11px] font-bold uppercase inline-flex items-center justify-center gap-1"
                          >
                            <span>COMPLETE CONSENT →</span>
                          </Link>
                        </div>
                      ) : (
                        <div className="mt-1 text-[var(--admin-text-muted)]">Checking consent status…</div>
                      )}
                    </div>
                  </div>
                )}

                <div className="pt-4 border-t border-[var(--admin-border)]">
                  <button
                    type="button"
                    disabled={
                      starting ||
                      !selectedChildId ||
                      !selectedQuestionnaireCode ||
                      questionnaires.length === 0 ||
                      consentActive !== true
                    }
                    onClick={handleStart}
                    className="admin-btn-primary w-full h-[44px] px-4 font-bold uppercase tracking-wider text-xs inline-flex items-center justify-center gap-2 disabled:opacity-50"
                  >
                    <AssessmentIcon className="w-4 h-4 text-inherit" />
                    <span>
                      {starting
                        ? "INITIALIZING…"
                        : consentActive === false
                        ? "CONSENT REQUIRED"
                        : consentActive === null
                        ? "CHECKING CONSENT…"
                        : "START SCREENING →"}
                    </span>
                  </button>
                  <p className="mt-2 text-[11px] text-[var(--admin-text-muted)] text-center leading-normal">
                    Answers are automatically saved to your authorized medical record.
                  </p>
                </div>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

export default function ScreeningCenterPage() {
  return (
    <Suspense
      fallback={
        <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
          Loading screening center…
        </div>
      }
    >
      <ScreeningCenterContent />
    </Suspense>
  );
}
