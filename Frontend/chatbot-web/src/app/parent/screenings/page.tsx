"use client";

import { useEffect, useState, Suspense } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { identityApi, type Child } from "@/lib/api/identity-client";
import { conversationApi } from "@/lib/api/conversation-client";
import {
  questionnaireApi,
  type QuestionnaireSummary,
} from "@/lib/api/questionnaire-client";
import { getScreeningCopy } from "@/lib/i18n/screening-copy";
import { LAST_CONVERSATION_KEY } from "@/lib/browser-storage";
import { createRequestId } from "@/lib/request-id";
import {
  AssessmentIcon,
  CheckIcon,
  AlertCircleIcon,
} from "@/components/admin/admin-icons";
import { MicrophoneIcon, SpeakerIcon } from "@/components/ui/icons";
import type { InteractionMode, PresentingConcern, SupportedLanguage } from "@/types/conversation";

function calculateAgeMonths(birthDate?: string | null): number {
  if (!birthDate) return 48;
  const dob = new Date(birthDate);
  if (Number.isNaN(dob.getTime())) return 48;
  const now = new Date();
  const months = (now.getFullYear() - dob.getFullYear()) * 12 + (now.getMonth() - dob.getMonth());
  return Math.max(12, Math.min(216, months));
}

function calculateAgeText(birthDate?: string | null): string {
  if (!birthDate) return "—";
  const dob = new Date(birthDate);
  if (Number.isNaN(dob.getTime())) return "—";
  const now = new Date();
  const totalMonths = Math.max(
    0,
    (now.getFullYear() - dob.getFullYear()) * 12 + (now.getMonth() - dob.getMonth()),
  );
  const yrs = Math.floor(totalMonths / 12);
  const mos = totalMonths % 12;
  if (yrs === 0) return `${mos} mo`;
  return `${yrs} yrs ${mos} mo`;
}

type WizardStep = 1 | 2 | 3;

type SupportedQuestionnaireCode =
  | "CASST_ASD_PARENT"
  | "CASST_ADHD_PARENT"
  | "CASST_COMBINED_PARENT";

type ConcernChoice = "SOCIAL" | "ATTENTION" | "BOTH" | "NOT_SURE";

function isSupportedQuestionnaireCode(code: string): code is SupportedQuestionnaireCode {
  return (
    code === "CASST_ASD_PARENT" ||
    code === "CASST_ADHD_PARENT" ||
    code === "CASST_COMBINED_PARENT"
  );
}

function concernChoiceToCodes(choice: ConcernChoice): PresentingConcern[] {
  switch (choice) {
    case "SOCIAL":
      return ["SOCIAL_COMMUNICATION", "PEER_INTERACTION"];
    case "ATTENTION":
      return ["ATTENTION_CONCENTRATION", "HYPERACTIVITY_IMPULSIVITY"];
    case "BOTH":
      return ["MULTIPLE_CONCERNS"];
    case "NOT_SURE":
    default:
      return ["NOT_SURE"];
  }
}

function getConcernOptions(lang: SupportedLanguage): { id: ConcernChoice; label: string }[] {
  if (lang === "hi") {
    return [
      { id: "SOCIAL", label: "बात करने या दूसरों के साथ खेलने में" },
      { id: "ATTENTION", label: "ध्यान देने या एक जगह बैठने में" },
      { id: "BOTH", label: "दोनों (बातचीत और ध्यान)" },
      { id: "NOT_SURE", label: "पक्का नहीं पता" },
    ];
  }
  if (lang === "hi-Latn") {
    return [
      { id: "SOCIAL", label: "Baat karne ya doosron ke saath khelne mein" },
      { id: "ATTENTION", label: "Dhyaan dene ya ek jagah baithne mein" },
      { id: "BOTH", label: "Dono (baatcheet aur dhyaan)" },
      { id: "NOT_SURE", label: "Pakka nahi pata" },
    ];
  }
  return [
    { id: "SOCIAL", label: "Talking or playing with others" },
    { id: "ATTENTION", label: "Paying attention or sitting still" },
    { id: "BOTH", label: "Both communication & attention" },
    { id: "NOT_SURE", label: "Not sure yet" },
  ];
}

function ScreeningCenterContent() {
  const router = useRouter();
  const searchParams = useSearchParams();
  const preselectedChildId = searchParams.get("childId") || "";

  const [step, setStep] = useState<WizardStep>(1);
  const [children, setChildren] = useState<Child[]>([]);
  const [questionnaires, setQuestionnaires] = useState<QuestionnaireSummary[]>([]);
  const [selectedChildId, setSelectedChildId] = useState<string>(preselectedChildId);
  const [selectedQuestionnaireCode, setSelectedQuestionnaireCode] = useState<string>("");
  const [selectedMode, setSelectedMode] = useState<InteractionMode>("TEXT_AND_AUDIO");
  const [selectedLanguage, setSelectedLanguage] = useState<SupportedLanguage>("en");
  const [concernChoice, setConcernChoice] = useState<ConcernChoice>("BOTH");
  const [audioConsentChecked, setAudioConsentChecked] = useState<boolean>(false);
  const [consentState, setConsentState] = useState<{ childId: string; active: boolean } | null>(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [starting, setStarting] = useState(false);

  const copy = getScreeningCopy(selectedLanguage);
  const concernOptions = getConcernOptions(selectedLanguage);

  useEffect(() => {
    if (!selectedChildId) return;
    let active = true;
    identityApi
      .getChild(selectedChildId)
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

  const [reloadTick, setReloadTick] = useState(0);

  useEffect(() => {
    let active = true;
    async function loadScreeningData() {
      setLoading(true);
      setError(null);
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
  }, [preselectedChildId, reloadTick]);

  const selectedChild = children.find((c) => c.id === selectedChildId);
  const selectedQuestionnaire = questionnaires.find((q) => q.code === selectedQuestionnaireCode);
  const consentActive = consentState?.childId === selectedChildId ? consentState.active : null;
  const needsAudioConsent = selectedMode !== "TEXT_ONLY";
  const childState = selectedChild?.state?.trim() || "";
  const childDistrict = selectedChild?.district?.trim() || "";
  const childLocationSummary =
    childDistrict && childState
      ? `${childDistrict}, ${childState}`
      : childDistrict || childState || "Not recorded";

  async function handleStart() {
    if (!selectedChildId) {
      setError("Please select a child to proceed.");
      return;
    }
    if (!selectedQuestionnaireCode || !isSupportedQuestionnaireCode(selectedQuestionnaireCode)) {
      setError("No published adaptive screening instrument is available.");
      return;
    }
    if (!selectedQuestionnaire || !Number.isInteger(selectedQuestionnaire.publishedVersion)) {
      setError("The screening instrument has no published version. Please refresh and try again.");
      return;
    }
    if (consentActive === false) {
      router.push(`/parent/children/${selectedChildId}/consent?required=true`);
      return;
    }
    if (needsAudioConsent && !audioConsentChecked) {
      setError("Please confirm local microphone & audio processing consent to continue.");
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

      // Auto-complete the 4 intake fields behind the scenes so the caregiver lands directly on Question 1
      if (conv.assessmentStatus === "INTAKE_IN_PROGRESS") {
        const ageMonths = calculateAgeMonths(selectedChild?.birthDate);
        const firstConcernAgeMonths = Math.max(12, Math.min(ageMonths, Math.round(ageMonths * 0.6)));
        const locationLabel =
          childDistrict && childState
            ? `${childDistrict}, ${childState}`
            : childDistrict || childState || "Not specified";

        const intakeSteps = [
          { field: "AGE_MONTHS" as const, integerValue: ageMonths },
          { field: "DISTRICT" as const, textValue: locationLabel },
          { field: "FIRST_CONCERN_AGE_MONTHS" as const, integerValue: firstConcernAgeMonths },
          {
            field: "PRESENTING_CONCERNS" as const,
            values: concernChoiceToCodes(concernChoice),
          },
        ];

        for (const intake of intakeSteps) {
          try {
            await conversationApi.sendMessage(conv.conversationId, {
              clientRequestId: createRequestId(`intake-${intake.field.toLowerCase()}`),
              inputType: "INTAKE_RESPONSE",
              intake,
            });
          } catch {
            // If an intake step was already satisfied, continue smoothly
            break;
          }
        }
      }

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
    <div className="flex-1 flex flex-col min-h-0 h-full overflow-hidden">
      <AdminHeader
        eyebrow="CAREGIVER PORTAL // ADAPTIVE SCREENING"
        title="START / SCREENING"
        subtitle={
          selectedChild
            ? `Participant: ${selectedChild.displayName} (${calculateAgeText(selectedChild.birthDate)})`
            : "Guided ASD / ADHD developmental screening setup"
        }
        actions={
          <Link
            href="/parent/dashboard"
            className="admin-btn-secondary h-[38px] px-3.5 font-bold rounded-[4px] inline-flex items-center justify-center gap-1.5 uppercase text-xs"
          >
            <span>← DASHBOARD</span>
          </Link>
        }
      />

      <div className="flex-1 min-h-0 flex flex-col items-center justify-center p-4 overflow-y-auto">
        <div className="w-full max-w-3xl space-y-3">
          <AdminAlert error={error} onRetry={() => setReloadTick((t) => t + 1)} />

          {loading ? (
            <div className="admin-card p-10 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
              Loading screening setup…
            </div>
          ) : children.length === 0 ? (
            <div className="admin-card p-10 text-center space-y-3">
              <div className="font-bold text-[var(--admin-text-primary)] uppercase text-base">
                NO CHILD PROFILES LINKED
              </div>
              <p className="text-xs text-[var(--admin-text-muted)] max-w-md mx-auto">
                Add a child profile under My Children before starting a developmental screening.
              </p>
              <Link
                href="/parent/children"
                className="admin-btn-primary h-10 px-5 text-xs font-bold uppercase inline-flex items-center justify-center"
              >
                GO TO MY CHILDREN →
              </Link>
            </div>
          ) : (
            <div className="admin-card !p-5 space-y-4">
              {/* Step Progress Bar */}
              <div className="flex items-center justify-between gap-4 border-b border-[var(--admin-border)] pb-2.5">
                <div className="flex items-center gap-2">
                  <span className="font-mono text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                    {copy.stepLabel(step, 3)}
                  </span>
                  <span className="text-[var(--admin-text-muted)] font-mono text-[11px]">·</span>
                  <span className="font-mono text-[10px] uppercase tracking-wider text-[var(--admin-text-muted)]">
                    {step === 1
                      ? copy.modeEyebrow
                      : step === 2
                      ? copy.langEyebrow
                      : copy.detailsEyebrow}
                  </span>
                </div>
                <div className="flex items-center gap-1.5" aria-hidden="true">
                  {([1, 2, 3] as const).map((s) => (
                    <span
                      key={s}
                      className={`h-1.5 rounded-full transition-all ${
                        s === step
                          ? "w-7 bg-[var(--admin-action-bg)]"
                          : s < step
                          ? "w-4 bg-[var(--admin-text-secondary)]"
                          : "w-4 bg-[var(--admin-border)]"
                      }`}
                    />
                  ))}
                </div>
              </div>

              {/* STEP 1: INTERACTION MODE */}
              {step === 1 && (
                <div className="space-y-3.5">
                  <div>
                    <h2 className="text-xl font-extrabold text-[var(--admin-text-primary)] tracking-tight">
                      {copy.modeTitle}
                    </h2>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">{copy.modeSubtitle}</p>
                  </div>

                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
                    {(["TEXT_ONLY", "TEXT_AND_AUDIO", "AUDIO_ONLY"] as const).map((mode) => {
                      const active = selectedMode === mode;
                      const info = copy.modes[mode];
                      return (
                        <button
                          key={mode}
                          type="button"
                          onClick={() => setSelectedMode(mode)}
                          aria-pressed={active}
                          className={`p-4 border rounded-[4px] text-left transition-all flex flex-col justify-between gap-3 ${
                            active
                              ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)]"
                              : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-text-muted)]"
                          }`}
                        >
                          <div className="space-y-2">
                            <div className="flex items-center justify-between">
                              <span className="w-8 h-8 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] inline-flex items-center justify-center text-[var(--admin-text-primary)]">
                                {mode === "TEXT_ONLY" ? (
                                  <AssessmentIcon className="w-4 h-4" />
                                ) : mode === "TEXT_AND_AUDIO" ? (
                                  <SpeakerIcon className="w-4 h-4" />
                                ) : (
                                  <MicrophoneIcon className="w-4 h-4" />
                                )}
                              </span>
                              {active && (
                                <span className="w-5 h-5 rounded-[2px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] inline-flex items-center justify-center text-xs font-bold">
                                  ✓
                                </span>
                              )}
                            </div>
                            <div className="font-bold text-sm text-[var(--admin-text-primary)]">
                              {info.title}
                            </div>
                            <p className="text-xs text-[var(--admin-text-secondary)] leading-snug">
                              {info.subtitle}
                            </p>
                          </div>

                          <ul className="pt-2 border-t border-[var(--admin-border-subtle)] space-y-1 text-[11px] font-mono text-[var(--admin-text-muted)]">
                            {info.bullets.map((b) => (
                              <li key={b}>• {b}</li>
                            ))}
                          </ul>
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {/* STEP 2: LANGUAGE */}
              {step === 2 && (
                <div className="space-y-3.5">
                  <div>
                    <h2 className="text-xl font-extrabold text-[var(--admin-text-primary)] tracking-tight">
                      {copy.langTitle}
                    </h2>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">{copy.langSubtitle}</p>
                  </div>

                  <div className="space-y-2">
                    {(
                      [
                        {
                          code: "en",
                          badge: "EN",
                          title: "English",
                          desc: "Simple everyday English questions & Indian English voice (Rishi)",
                        },
                        {
                          code: "hi",
                          badge: "हिन्दी",
                          title: "हिन्दी (Hindi)",
                          desc: "सरल हिन्दी में सवाल और स्पष्ट हिन्दी आवाज़ (Lekha)",
                        },
                        {
                          code: "hi-Latn",
                          badge: "HI-EN",
                          title: "Hinglish (Roman Hindi)",
                          desc: "Bolne aur padhne mein aasaan — simple Hinglish + voice",
                        },
                      ] as const
                    ).map((lang) => {
                      const active = selectedLanguage === lang.code;
                      return (
                        <button
                          key={lang.code}
                          type="button"
                          onClick={() => setSelectedLanguage(lang.code)}
                          aria-pressed={active}
                          className={`w-full p-3.5 border rounded-[4px] text-left transition-all flex items-center justify-between gap-4 ${
                            active
                              ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)]"
                              : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-text-muted)]"
                          }`}
                        >
                          <div className="flex items-center gap-3.5">
                            <span className="min-w-[48px] h-9 px-2 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] font-mono text-xs font-bold inline-flex items-center justify-center text-[var(--admin-text-primary)]">
                              {lang.badge}
                            </span>
                            <div>
                              <div className="font-bold text-sm text-[var(--admin-text-primary)]">
                                {lang.title}
                              </div>
                              <div className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                                {lang.desc}
                              </div>
                            </div>
                          </div>
                          {active && (
                            <span className="w-6 h-6 rounded-[2px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] inline-flex items-center justify-center text-xs font-bold shrink-0">
                              ✓
                            </span>
                          )}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

              {/* STEP 3: CHILD & MAIN CONCERN (LOCATION AUTO-LOADED FROM CHILD PROFILE) */}
              {step === 3 && (
                <div className="space-y-3.5">
                  <div>
                    <h2 className="text-lg font-extrabold text-[var(--admin-text-primary)] tracking-tight">
                      {copy.detailsTitle}
                    </h2>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">{copy.detailsSubtitle}</p>
                  </div>

                  {/* Child selector + strictly read-only State & District from Child Profile */}
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-2.5 text-xs">
                    <div>
                      <label htmlFor="childSelect" className="admin-label block text-[10px] font-mono font-bold uppercase mb-1">
                        {copy.childLabel}
                      </label>
                      <select
                        id="childSelect"
                        value={selectedChildId}
                        onChange={(e) => setSelectedChildId(e.target.value)}
                        className="admin-input w-full h-9 px-2.5 text-xs font-semibold"
                      >
                        {children.map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.displayName} ({calculateAgeText(c.birthDate)})
                          </option>
                        ))}
                      </select>
                    </div>

                    <div>
                      <span className="admin-label block text-[10px] font-mono font-bold uppercase mb-1">
                        STATE / UT
                      </span>
                      <div
                        aria-label="Child state (read-only)"
                        className="h-9 px-2.5 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs font-mono text-[var(--admin-text-secondary)] flex items-center justify-between cursor-not-allowed select-none"
                      >
                        <span className="truncate">{childState || "Not set"}</span>
                      </div>
                    </div>

                    <div>
                      <div className="flex items-center justify-between mb-1">
                        <span className="admin-label block text-[10px] font-mono font-bold uppercase">
                          DISTRICT / CITY
                        </span>
                        {(!childState || !childDistrict) && selectedChildId && (
                          <Link
                            href={`/parent/children/${selectedChildId}`}
                            className="text-[10px] font-mono underline text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
                          >
                            Edit in Profile →
                          </Link>
                        )}
                      </div>
                      <div
                        aria-label="Child district (read-only)"
                        className="h-9 px-2.5 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-xs font-mono text-[var(--admin-text-secondary)] flex items-center justify-between cursor-not-allowed select-none"
                      >
                        <span className="truncate">{childDistrict || "Not set"}</span>
                      </div>
                    </div>
                  </div>

                  {/* Main Concern (replaces the 8-checkbox English intake prompt!) */}
                  <div>
                    <div className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] mb-1.5">
                      {selectedLanguage === "hi"
                        ? "आपको बच्चे के बारे में सबसे ज़्यादा किस बात की चिंता है?"
                        : selectedLanguage === "hi-Latn"
                        ? "Aapko bachche ke baare mein sabse zyada kis baat ki chinta hai?"
                        : "WHAT CONCERNS YOU MOST ABOUT YOUR CHILD?"}
                    </div>
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                      {concernOptions.map((opt) => {
                        const active = concernChoice === opt.id;
                        return (
                          <button
                            key={opt.id}
                            type="button"
                            onClick={() => setConcernChoice(opt.id)}
                            aria-pressed={active}
                            className={`p-3 border rounded-[4px] text-left text-xs font-semibold transition-all flex items-center justify-between gap-2 ${
                              active
                                ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)] text-[var(--admin-text-primary)]"
                                : "border-[var(--admin-border)] bg-[var(--admin-surface)] text-[var(--admin-text-secondary)] hover:border-[var(--admin-text-muted)]"
                            }`}
                          >
                            <span>{opt.label}</span>
                            {active && <span className="font-bold shrink-0">✓</span>}
                          </button>
                        );
                      })}
                    </div>
                  </div>

                  {/* Compact consent status & optional local audio mic permission right inside Step 3 */}
                  <div className="pt-2 border-t border-[var(--admin-border-subtle)] space-y-2">
                    {consentActive === false ? (
                      <div className="p-2.5 rounded-[4px] border border-amber-500/40 bg-amber-500/10 flex flex-wrap items-center justify-between gap-2 text-xs">
                        <div className="flex items-center gap-2 text-amber-500 font-semibold">
                          <AlertCircleIcon className="w-4 h-4 shrink-0" />
                          <span>{copy.childConsentMissing}</span>
                        </div>
                        <Link
                          href={`/parent/children/${selectedChildId}/consent?required=true`}
                          className="admin-btn-secondary h-7 px-3 text-[11px] font-bold uppercase inline-flex items-center"
                        >
                          {copy.completeConsentBtn}
                        </Link>
                      </div>
                    ) : consentActive === true ? (
                      <div className="flex items-center justify-between gap-2 text-[11px] font-mono text-emerald-500">
                        <span className="inline-flex items-center gap-1.5 font-semibold">
                          <CheckIcon className="w-3.5 h-3.5 shrink-0" />
                          {copy.childConsentVerified}
                        </span>
                        <span className="text-[var(--admin-text-muted)]">
                          {copy.modes[selectedMode].title} · {selectedLanguage === "hi" ? "हिन्दी" : selectedLanguage === "hi-Latn" ? "Hinglish" : "English"}
                        </span>
                      </div>
                    ) : null}

                    {needsAudioConsent && (
                      <label className="flex items-start gap-2.5 p-2.5 rounded-[4px] border border-[var(--admin-border-strong)] bg-[var(--admin-surface-subtle)] cursor-pointer text-xs">
                        <input
                          type="checkbox"
                          checked={audioConsentChecked}
                          onChange={(e) => setAudioConsentChecked(e.target.checked)}
                          className="mt-0.5 h-4 w-4 accent-[var(--admin-action-bg)]"
                        />
                        <span className="space-y-0.5">
                          <span className="block font-bold text-[var(--admin-text-primary)]">
                            {copy.audioConsentLabel}
                          </span>
                          <span className="block text-[11px] text-[var(--admin-text-muted)] leading-snug">
                            {copy.audioConsentDetail}
                          </span>
                        </span>
                      </label>
                    )}
                  </div>
                </div>
              )}

              {/* Footer Actions */}
              <div className="pt-3 border-t border-[var(--admin-border)] flex items-center justify-between gap-3">
                {step > 1 ? (
                  <button
                    type="button"
                    onClick={() => setStep((prev) => (prev > 1 ? ((prev - 1) as WizardStep) : prev))}
                    className="admin-btn-secondary h-[40px] px-4 text-xs font-bold uppercase"
                  >
                    {copy.back}
                  </button>
                ) : (
                  <div />
                )}

                {step < 3 ? (
                  <button
                    type="button"
                    onClick={() => setStep((prev) => (prev < 3 ? ((prev + 1) as WizardStep) : prev))}
                    className="admin-btn-primary h-[40px] px-6 text-xs font-bold uppercase tracking-wider disabled:opacity-50"
                  >
                    {copy.continueBtn}
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={handleStart}
                    disabled={
                      starting ||
                      !selectedChildId ||
                      !selectedQuestionnaireCode ||
                      consentActive !== true ||
                      (needsAudioConsent && !audioConsentChecked)
                    }
                    className="admin-btn-primary h-[40px] px-6 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-2 disabled:opacity-50"
                  >
                    <AssessmentIcon className="w-4 h-4 text-inherit" />
                    <span>{starting ? copy.startingBtn : copy.startBtn}</span>
                  </button>
                )}
              </div>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export default function ScreeningCenterPage() {
  return (
    <Suspense
      fallback={
        <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
          Loading screening setup…
        </div>
      }
    >
      <ScreeningCenterContent />
    </Suspense>
  );
}
