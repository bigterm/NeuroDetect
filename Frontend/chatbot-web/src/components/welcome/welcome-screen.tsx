"use client";

import { useState, useSyncExternalStore } from "react";
import { useRouter } from "next/navigation";
import { BrandMark } from "@/components/ui/brand-mark";
import { ErrorNotice, toFriendlyError, type FriendlyError } from "@/components/ui/error-notice";
import { CheckIcon, ClockIcon, MessageIcon, ShieldIcon, SparkIcon } from "@/components/ui/icons";
import { LAST_CONVERSATION_KEY, START_REQUEST_KEY } from "@/lib/browser-storage";
import { conversationApi } from "@/lib/api/conversation-client";
import { createRequestId } from "@/lib/request-id";
import type { SupportedLanguage } from "@/types/conversation";

const uuidPattern = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;

const languageLabels: Record<SupportedLanguage, string> = {
  en: "English",
  hi: "Hindi",
  "hi-Latn": "Hinglish / Roman Hindi",
};

export function WelcomeScreen() {
  const router = useRouter();
  const [language, setLanguage] = useState<SupportedLanguage>("en");
  const lastConversationId = useSyncExternalStore(
    subscribeToConversationReference,
    readConversationReference,
    () => null,
  );
  const [showReferenceInput, setShowReferenceInput] = useState(false);
  const [reference, setReference] = useState("");
  const [referenceError, setReferenceError] = useState("");
  const [starting, setStarting] = useState(false);
  const [error, setError] = useState<FriendlyError | null>(null);

  async function startAssessment() {
    if (starting) return;
    setStarting(true);
    setError(null);

    const existingRequestId = window.sessionStorage.getItem(START_REQUEST_KEY);
    const clientRequestId = existingRequestId ?? createRequestId("start");
    window.sessionStorage.setItem(START_REQUEST_KEY, clientRequestId);

    try {
      const response = await conversationApi.start({ language, clientRequestId });
      window.sessionStorage.removeItem(START_REQUEST_KEY);
      window.localStorage.setItem(LAST_CONVERSATION_KEY, response.conversationId);
      router.push(`/chat/${response.conversationId}`);
    } catch (requestError) {
      setError(toFriendlyError(requestError));
      setStarting(false);
    }
  }

  function resume(conversationId: string | null) {
    if (!conversationId || !uuidPattern.test(conversationId)) return;
    window.localStorage.setItem(LAST_CONVERSATION_KEY, conversationId);
    router.push(`/chat/${conversationId}`);
  }

  function submitReference(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const trimmed = reference.trim();
    if (!uuidPattern.test(trimmed)) {
      setReferenceError("Enter the complete conversation reference in UUID format.");
      return;
    }
    setReferenceError("");
    resume(trimmed);
  }

  const translationUnavailable = !["en", "hi", "hi-Latn"].includes(language);

  return (
    <main id="main-content" className="welcome-shell min-h-svh overflow-hidden">
      <header className="mx-auto flex w-full max-w-[1180px] items-center justify-between px-5 py-5 sm:px-8 sm:py-7">
        <BrandMark />
        <div className="flex items-center gap-3">
          <span className="development-badge">Synthetic development demo</span>
          <a
            href="/auth/login"
            className="hidden rounded-lg border border-[#c8d9d6] px-4 py-1.5 text-sm font-medium text-[#254e50] hover:bg-[#f1f7f6] sm:inline-block"
          >
            Sign in
          </a>
          <a
            href="/auth/register"
            className="hidden rounded-lg bg-[#123f43] px-4 py-1.5 text-sm font-medium text-white hover:bg-[#1b5558] sm:inline-block"
          >
            Register
          </a>
        </div>
      </header>

      <div className="mx-auto grid w-full max-w-[1180px] items-center gap-10 px-5 pb-14 pt-6 sm:px-8 sm:pb-20 lg:grid-cols-[1.08fr_0.92fr] lg:gap-16 lg:pt-12">
        <section aria-labelledby="welcome-title" className="relative z-10">
          <p className="eyebrow"><span aria-hidden="true" /> Caregiver questionnaire</p>
          <h1 id="welcome-title" className="mt-5 max-w-2xl text-[clamp(2.65rem,7vw,5.4rem)] font-semibold leading-[0.98] tracking-[-0.055em] text-[#123f43]">
            A calmer way to share what you notice.
          </h1>
          <p className="mt-7 max-w-xl text-lg leading-8 text-[#526a6b] sm:text-xl">
            An adaptive questionnaire experience for caregiver-reported developmental and behavioural concerns.
          </p>

          <div className="mt-8 flex max-w-xl items-start gap-3 rounded-2xl border border-[#d9e5e2] bg-white/75 p-4 text-sm leading-6 text-[#526566] shadow-[0_12px_40px_rgba(20,61,64,0.06)] backdrop-blur">
            <ShieldIcon className="mt-0.5 size-5 shrink-0 text-[#2f7274]" />
            <p>
              This screening-support prototype does not provide a medical diagnosis. Use synthetic information only; identity, consent and production security are not implemented yet.
            </p>
          </div>

          <div className="mt-9 max-w-xl rounded-3xl border border-[#d5e2df] bg-white p-5 shadow-[0_24px_70px_rgba(24,66,67,0.09)] sm:p-6">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-end">
              <label className="block flex-1 text-sm font-semibold text-[#254e50]" htmlFor="welcome-language">
                Questionnaire language
                <span className="select-wrap mt-2 block">
                  <select
                    id="welcome-language"
                    className="field-select"
                    value={language}
                    onChange={(event) => {
                      setLanguage(event.target.value as SupportedLanguage);
                      setError(null);
                    }}
                  >
                    <option value="en">English</option>
                    <option value="hi">Hindi</option>
                    <option value="hi-Latn">Hinglish / Roman Hindi</option>
                  </select>
                </span>
              </label>
              <button
                type="button"
                className="button-primary min-h-12 sm:min-w-48"
                onClick={startAssessment}
                disabled={starting || translationUnavailable}
              >
                {starting ? <span className="loading-dot" aria-hidden="true" /> : <SparkIcon className="size-4.5" />}
                {starting ? "Starting securely…" : "Start assessment"}
              </button>
            </div>

            {translationUnavailable && (
              <div className="mt-4 rounded-2xl border border-[#ecd8a6] bg-[#fffaf0] p-4" role="status">
                <p className="font-semibold text-[#72531e]">{languageLabels[language]} content is not available yet</p>
                <p className="mt-1 text-sm leading-6 text-[#77623d]">
                  The backend currently provides reviewed questionnaire content only in English. We will not auto-translate clinical wording or create another assessment.
                </p>
                <button type="button" className="text-button mt-3" onClick={() => setLanguage("en")}>
                  Continue in English
                </button>
              </div>
            )}

            {error && <div className="mt-4"><ErrorNotice error={error} compact onRetry={startAssessment} retryLabel="Retry start" /></div>}

            <div className="mt-5 border-t border-[#e7eeec] pt-5">
              <button
                type="button"
                className="button-secondary w-full sm:w-auto"
                disabled={!lastConversationId}
                onClick={() => resume(lastConversationId)}
              >
                <ClockIcon className="size-4.5" />
                Resume previous assessment
              </button>
              {lastConversationId && (
                <p className="mt-2 text-xs text-[#718283]">
                  Saved browser reference ending in {lastConversationId.slice(-8)}
                </p>
              )}
              <button type="button" className="text-button mt-3" onClick={() => setShowReferenceInput((value) => !value)}>
                {showReferenceInput ? "Hide reference entry" : "Use another conversation reference"}
              </button>
              {showReferenceInput && (
                <form className="mt-4 flex flex-col gap-3 sm:flex-row" onSubmit={submitReference} noValidate>
                  <div className="flex-1">
                    <label className="sr-only" htmlFor="conversation-reference">Conversation reference</label>
                    <input
                      id="conversation-reference"
                      className="field-input"
                      placeholder="xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx"
                      value={reference}
                      onChange={(event) => {
                        setReference(event.target.value);
                        setReferenceError("");
                      }}
                      aria-invalid={Boolean(referenceError)}
                      aria-describedby={referenceError ? "reference-error" : undefined}
                    />
                    {referenceError && <p id="reference-error" className="field-error">{referenceError}</p>}
                  </div>
                  <button className="button-secondary self-start" type="submit">Resume</button>
                </form>
              )}
            </div>
          </div>
        </section>

        <aside className="relative" aria-label="How the development assessment works">
          <div className="welcome-orbit welcome-orbit-one" aria-hidden="true" />
          <div className="welcome-orbit welcome-orbit-two" aria-hidden="true" />
          <div className="relative overflow-hidden rounded-[2rem] border border-white/80 bg-[#123f43] p-6 text-white shadow-[0_35px_100px_rgba(18,63,67,0.24)] sm:p-8">
            <div className="absolute -right-20 -top-24 size-64 rounded-full bg-[#2c696a] opacity-70 blur-2xl" aria-hidden="true" />
            <div className="relative">
              <div className="flex items-center justify-between gap-4">
                <div>
                  <p className="text-sm font-medium text-[#bcd8d6]">Designed around your pace</p>
                  <h2 className="mt-1 text-2xl font-semibold tracking-[-0.03em]">What to expect</h2>
                </div>
                <span className="grid size-12 place-items-center rounded-2xl bg-white/10 text-[#f4bc87]"><MessageIcon className="size-6" /></span>
              </div>
              <ol className="mt-8 space-y-3">
                {[
                  ["Share the basics", "Age in months, a coarse area and when concerns were first noticed."],
                  ["Answer adaptively", "Choose approved options or describe behaviour for local interpretation."],
                  ["Stay in control", "Confirm every AI-proposed answer before anything is recorded."],
                ].map(([title, description], index) => (
                  <li key={title} className="flex gap-4 rounded-2xl border border-white/10 bg-white/[0.055] p-4">
                    <span className="grid size-8 shrink-0 place-items-center rounded-full bg-[#f2b178] text-sm font-bold text-[#173f41]">{index + 1}</span>
                    <div><h3 className="font-semibold">{title}</h3><p className="mt-1 text-sm leading-6 text-[#c5d9d8]">{description}</p></div>
                  </li>
                ))}
              </ol>
              <div className="mt-7 flex items-center gap-3 border-t border-white/10 pt-6 text-sm text-[#c6dcda]">
                <span className="grid size-8 place-items-center rounded-full bg-[#2c6567]"><CheckIcon className="size-4" /></span>
                Pause and resume without duplicating confirmed answers.
              </div>
            </div>
          </div>
        </aside>
      </div>
    </main>
  );
}

function subscribeToConversationReference(onStoreChange: () => void) {
  window.addEventListener("storage", onStoreChange);
  return () => window.removeEventListener("storage", onStoreChange);
}

function readConversationReference(): string | null {
  const saved = window.localStorage.getItem(LAST_CONVERSATION_KEY);
  return saved && uuidPattern.test(saved) ? saved : null;
}
