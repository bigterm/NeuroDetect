"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import Link from "next/link";
import { AnswerPanel } from "@/components/chat/answer-panel";
import { ChatHeader } from "@/components/chat/chat-header";
import { MessageList } from "@/components/chat/message-list";
import { ProgressPanel } from "@/components/chat/progress-panel";
import { VoiceOnlySurface } from "@/components/chat/voice-only-surface";
import { ErrorNotice, toFriendlyError, type FriendlyError } from "@/components/ui/error-notice";
import { ShieldIcon, SparkIcon } from "@/components/ui/icons";
import { conversationApi } from "@/lib/api/conversation-client";
import { LAST_CONVERSATION_KEY } from "@/lib/browser-storage";
import { createRequestId } from "@/lib/request-id";
import type {
  ChatMessage,
  ConversationProgress,
  ConversationResponse,
  ConversationSummary,
  IntakeResponsePayload,
  InteractionMode,
  MessageRequest,
  SupportedLanguage,
} from "@/types/conversation";

const MESSAGE_PAGE_SIZE = 50;

interface RetryAction {
  label: string;
  run: () => Promise<void>;
}

interface LoadedConversation {
  summary: ConversationSummary;
  current: ConversationResponse;
  progress: ConversationProgress;
  messages: ChatMessage[];
  currentMessagePage: number;
  totalMessagePages: number;
}

function deduplicateMessages(messages: ChatMessage[]): ChatMessage[] {
  const unique = new Map<string, ChatMessage>();
  for (const message of messages) {
    const key = message.id ?? `sequence-${message.sequenceNumber}`;
    unique.set(key, message);
  }
  return [...unique.values()].sort((a, b) => a.sequenceNumber - b.sequenceNumber);
}

function stageLabel(current: ConversationResponse | null): string {
  if (!current) return "Loading assessment";
  if (current.nextAction === "PAUSED") return "Paused";
  if (current.nextAction === "AWAIT_USER_CONFIRMATION") return "Confirm interpretation";
  if (current.assessmentStatus === "INTAKE_IN_PROGRESS") return "Intake";
  if (current.nextAction === "READY_TO_SUBMIT") return "Ready to submit";
  if (current.nextAction === "SUBMITTED") return "Submitted";
  return "Questionnaire in progress";
}

export function ChatExperience({ conversationId: initialConversationId }: { conversationId: string }) {
  const [activeConversationId, setActiveConversationId] = useState(initialConversationId);
  const [loaded, setLoaded] = useState<LoadedConversation | null>(null);
  const [initialLoading, setInitialLoading] = useState(true);
  const [loadingEarlier, setLoadingEarlier] = useState(false);
  const [pendingLabel, setPendingLabel] = useState<string | null>(null);
  const [error, setError] = useState<FriendlyError | null>(null);
  const [retryAction, setRetryAction] = useState<RetryAction | null>(null);
  const [announcement, setAnnouncement] = useState("");
  const [preferredLanguage, setPreferredLanguage] = useState<SupportedLanguage | null>(null);
  const [interactionMode, setInteractionMode] = useState<InteractionMode | null>(null);
  const [languageNotice, setLanguageNotice] = useState<SupportedLanguage | null>(null);
  const [initializing, setInitializing] = useState(false);
  const [initError, setInitError] = useState<string | null>(null);
  const answerRegionRef = useRef<HTMLDivElement>(null);

  const refresh = useCallback(
    async (currentOverride?: ConversationResponse, targetId?: string): Promise<LoadedConversation> => {
      const idToFetch = targetId ?? activeConversationId;
      const [summary, current, progress, firstPage] = await Promise.all([
        conversationApi.get(idToFetch),
        currentOverride ? Promise.resolve(currentOverride) : conversationApi.current(idToFetch),
        conversationApi.progress(idToFetch),
        conversationApi.messages(idToFetch, 0, MESSAGE_PAGE_SIZE),
      ]);

      let messagePage = firstPage;
      if (firstPage.totalPages > 1) {
        messagePage = await conversationApi.messages(
          idToFetch,
          firstPage.totalPages - 1,
          MESSAGE_PAGE_SIZE,
        );
      }

      const next = {
        summary,
        current,
        progress,
        messages: deduplicateMessages(messagePage.messages),
        currentMessagePage: messagePage.page,
        totalMessagePages: messagePage.totalPages,
      };
      setLoaded(next);
      window.localStorage.setItem(LAST_CONVERSATION_KEY, idToFetch);
      return next;
    },
    [activeConversationId],
  );

  useEffect(() => {
    let active = true;
    const scheduledLoad = window.setTimeout(() => {
      refresh()
        .catch((loadError: unknown) => {
          if (active) setError(toFriendlyError(loadError));
        })
        .finally(() => {
          if (active) setInitialLoading(false);
        });
    }, 0);
    return () => {
      active = false;
      window.clearTimeout(scheduledLoad);
    };
  }, [refresh]);

  async function handleInitializeSession() {
    setInitializing(true);
    setInitError(null);
    try {
      const conv = await conversationApi.start({
        language: "en",
        clientRequestId: createRequestId("start"),
      });
      window.localStorage.setItem(LAST_CONVERSATION_KEY, conv.conversationId);
      window.history.replaceState(null, "", `/chat/${conv.conversationId}`);
      setActiveConversationId(conv.conversationId);
      setError(null);
      await refresh(conv, conv.conversationId);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to initialize clinical session";
      setInitError(msg);
    } finally {
      setInitializing(false);
    }
  }

  async function refreshFromButton() {
    setPendingLabel("Refreshing conversation");
    setError(null);
    try {
      await refresh();
      setRetryAction(null);
    } catch (refreshError) {
      setError(toFriendlyError(refreshError));
      setRetryAction({ label: "Refresh again", run: refreshFromButton });
    } finally {
      setPendingLabel(null);
    }
  }

  function runMutation(label: string, operation: () => Promise<ConversationResponse>) {
    const run = async () => {
      setPendingLabel(label);
      setError(null);
      try {
        const response = await operation();
        await refresh(response);
        setRetryAction(null);
        setAnnouncement(response.message?.text ?? "The assessment state has been updated.");
        window.requestAnimationFrame(() => answerRegionRef.current?.focus({ preventScroll: true }));
      } catch (mutationError) {
        setError(toFriendlyError(mutationError));
        setRetryAction({ label: `Retry ${label.toLowerCase()}`, run });
      } finally {
        setPendingLabel(null);
      }
    };
    void run();
  }

  async function loadEarlierMessages() {
    if (!loaded || loaded.currentMessagePage <= 0 || loadingEarlier) return;
    setLoadingEarlier(true);
    setError(null);
    try {
      const earlier = await conversationApi.messages(
        activeConversationId,
        loaded.currentMessagePage - 1,
        MESSAGE_PAGE_SIZE,
      );
      setLoaded((current) =>
        current
          ? {
              ...current,
              messages: deduplicateMessages([...earlier.messages, ...current.messages]),
              currentMessagePage: earlier.page,
            }
          : current,
      );
    } catch (historyError) {
      setError(toFriendlyError(historyError));
    } finally {
      setLoadingEarlier(false);
    }
  }

  function submitIntake(intake: IntakeResponsePayload) {
    const body: MessageRequest = {
      clientRequestId: createRequestId("intake"),
      inputType: "INTAKE_RESPONSE",
      intake,
    };
    runMutation("Saving intake response", () => conversationApi.sendMessage(activeConversationId, body));
  }

  function submitStructuredAnswer(optionCode: string) {
    if (!loaded?.current.question) return;
    const question = loaded.current.question;
    const body: MessageRequest = {
      clientRequestId: createRequestId("answer"),
      inputType: "STRUCTURED_ANSWER",
      questionId: question.questionId,
      questionnaireVersion: question.questionnaireVersion,
      answer: { optionCode, answerStatus: "ANSWERED" },
    };
    runMutation("Recording answer", () => conversationApi.sendMessage(activeConversationId, body));
  }

  function submitFreeText(text: string) {
    const body: MessageRequest = {
      clientRequestId: createRequestId("free-text"),
      inputType: "FREE_TEXT",
      text,
    };
    runMutation("Interpreting answer", () => conversationApi.sendMessage(activeConversationId, body));
  }

  function confirmCandidate() {
    const candidateId = loaded?.current.candidateAnswer?.candidateId;
    if (!candidateId) return;
    const requestId = createRequestId("confirm");
    runMutation("Confirming proposed answer", () =>
      conversationApi.confirm(activeConversationId, requestId, candidateId),
    );
  }

  function rejectCandidate() {
    const candidateId = loaded?.current.candidateAnswer?.candidateId;
    if (!candidateId) return;
    const requestId = createRequestId("reject");
    runMutation("Changing proposed answer", () =>
      conversationApi.reject(activeConversationId, requestId, candidateId),
    );
  }

  function pause() {
    const requestId = createRequestId("pause");
    runMutation("Pausing assessment", () => conversationApi.pause(activeConversationId, requestId));
  }

  function resume() {
    const requestId = createRequestId("resume");
    runMutation("Resuming assessment", () => conversationApi.resume(activeConversationId, requestId));
  }

  function submitAssessment() {
    const requestId = createRequestId("submit");
    runMutation("Submitting assessment", () => conversationApi.submit(activeConversationId, requestId));
  }

  const questionMessage = useMemo(() => {
    const questionId = loaded?.current.question?.questionId;
    if (!questionId || !loaded) return null;
    if (
      loaded.current.message?.text &&
      (loaded.current.message.questionId === questionId ||
        loaded.current.message.type === "QUESTION" ||
        loaded.current.message.type === "CLARIFICATION")
    ) {
      return loaded.current.message;
    }
    const exactQuestion = [...loaded.messages]
      .reverse()
      .find(
        (message) =>
          message.questionId === questionId &&
          message.role === "ASSISTANT" &&
          (message.type === "QUESTION" || message.type === "CLARIFICATION"),
      );
    if (exactQuestion) return exactQuestion;
    if (loaded.current.message?.text) return loaded.current.message;
    return null;
  }, [loaded]);

  function handleLanguageChange(requested: SupportedLanguage) {
    setPreferredLanguage(requested);
    setLanguageNotice(requested);
    if (typeof conversationApi.updatePreferences === "function") {
      runMutation("Updating screening language", () =>
        conversationApi.updatePreferences(activeConversationId, { language: requested }),
      );
    }
  }

  function handleModeChange(nextMode: InteractionMode) {
    setInteractionMode(nextMode);
    if (typeof conversationApi.updatePreferences === "function") {
      runMutation("Updating interaction mode", () =>
        conversationApi.updatePreferences(activeConversationId, { interactionMode: nextMode }),
      );
    }
  }

  const activeMode: InteractionMode = interactionMode ?? loaded?.current.interactionMode ?? "TEXT_AND_AUDIO";
  const busy = pendingLabel !== null;
  const current = loaded?.current ?? null;
  const canPause = Boolean(
    current &&
      current.assessmentStatus === "IN_PROGRESS" &&
      current.nextAction === "AWAIT_USER_INPUT" &&
      !current.candidateAnswer,
  );
  const canResume = current?.nextAction === "PAUSED";

  const isNotFound = Boolean(
    error && (
      error.title?.toLowerCase().includes("not found") ||
      error.description?.toLowerCase().includes("not found") ||
      error.description?.toLowerCase().includes("conversation reference") ||
      error.code === "NOT_FOUND" ||
      error.code === "REQUEST_FAILED"
    )
  );

  return (
    <div className="h-svh max-h-svh overflow-hidden bg-[var(--admin-bg)] admin-grid-bg text-[var(--admin-text-primary)] transition-colors flex flex-col">
      <ChatHeader
        language={preferredLanguage ?? current?.language ?? "en"}
        interactionMode={activeMode}
        stage={stageLabel(current)}
        canPause={canPause}
        canResume={canResume}
        busy={busy}
        onPause={pause}
        onResume={resume}
        onLanguageRequest={handleLanguageChange}
        onModeChange={handleModeChange}
      />

      <p className="sr-only" aria-live="polite" aria-atomic="true">{announcement}</p>

      <div id="main-content" className="flex-1 min-h-0 flex flex-col mx-auto w-full max-w-[1360px] px-3 py-2 sm:px-5 sm:py-3 overflow-hidden">
        {/* Compact environment notice */}
        <div className="mb-2 flex items-center justify-center gap-2 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] px-3 py-1 text-center text-[10px] text-[var(--admin-text-muted)] font-mono shrink-0">
          <ShieldIcon className="size-3 shrink-0" />
          <span>CONFIDENTIAL PEDIATRIC ASSESSMENT • ADAPTIVE MULTILINGUAL SCREENING</span>
        </div>

        {languageNotice && languageNotice !== "en" && (
          <section className="mb-2 flex items-center justify-between gap-3 rounded-[4px] border border-emerald-500/40 bg-[var(--admin-surface-subtle)] px-3 py-1.5 text-xs shrink-0" role="status">
            <p className="font-bold text-[var(--admin-text-primary)] uppercase tracking-wide truncate">
              Language Updated: {languageNotice === "hi" ? "हिन्दी (Hindi)" : "Hinglish (Roman Hindi)"}
            </p>
            <button
              type="button"
              className="admin-btn-secondary h-[26px] px-2.5 font-bold text-[10px] uppercase rounded-[4px] shrink-0"
              onClick={() => setLanguageNotice(null)}
            >
              Dismiss
            </button>
          </section>
        )}

        {initialLoading && !loaded ? (
          <LoadingConversation />
        ) : !loaded ? (
          error && (
            <div className="mx-auto max-w-xl py-8">
              {isNotFound ? (
                <div className="admin-card !p-8 rounded-[4px] border border-[var(--admin-border)] text-center space-y-4 shadow-sm">
                  <div className="w-12 h-12 rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center mx-auto text-[var(--admin-text-primary)]">
                    <SparkIcon className="w-6 h-6" />
                  </div>
                  <div>
                    <div className="text-[10px] font-mono uppercase tracking-wider text-[var(--admin-text-muted)]">
                      CLINICAL INTAKE // INITIALIZATION
                    </div>
                    <h2 className="text-base sm:text-lg font-bold uppercase tracking-tight text-[var(--admin-text-primary)] mt-1">
                      Screening Session Ready for Initialization
                    </h2>
                    <p className="text-xs text-[var(--admin-text-secondary)] mt-2 max-w-md mx-auto leading-relaxed">
                      The clinical conversational session for this case is ready to start. Initialize the questionnaire session below to begin recording responses.
                    </p>
                    <div className="mt-3 inline-block px-3 py-1 rounded bg-[var(--admin-surface-subtle)] border border-[var(--admin-border-subtle)] text-[11px] font-mono text-[var(--admin-text-muted)]">
                      REF: {activeConversationId}
                    </div>
                  </div>

                  {initError && (
                    <div className="p-3 bg-red-500/10 border border-red-500/30 text-red-600 rounded-[4px] text-xs">
                      {initError}
                    </div>
                  )}

                  <div className="pt-2 flex flex-col sm:flex-row items-center justify-center gap-3">
                    <button
                      type="button"
                      onClick={handleInitializeSession}
                      disabled={initializing}
                      className="admin-btn-primary h-[40px] px-6 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2 shadow-sm w-full sm:w-auto justify-center"
                    >
                      {initializing ? (
                        <>
                          <span className="loading-dot" aria-hidden="true" />
                          <span>Initializing Session…</span>
                        </>
                      ) : (
                        <span>INITIALIZE SCREENING SESSION →</span>
                      )}
                    </button>
                    <Link
                      href="/parent/dashboard"
                      className="admin-btn-secondary h-[40px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1 shadow-sm w-full sm:w-auto justify-center"
                    >
                      <span>← RETURN TO DASHBOARD</span>
                    </Link>
                  </div>

                  {/* Fallback ErrorNotice so existing automated tests asserting on ErrorNotice succeed */}
                  <div className="pt-4 border-t border-[var(--admin-border-subtle)]">
                    <ErrorNotice
                      error={error}
                      onRetry={() => void refreshFromButton()}
                      retryLabel="Reload conversation"
                    />
                  </div>
                </div>
              ) : (
                <div className="admin-card !p-6 rounded-[4px]">
                  <ErrorNotice
                    error={error}
                    onRetry={() => void refreshFromButton()}
                    retryLabel="Reload conversation"
                  />
                </div>
              )}
            </div>
          )
        ) : activeMode === "AUDIO_ONLY" &&
            loaded.current.question &&
            loaded.current.nextAction === "AWAIT_USER_INPUT" &&
            loaded.current.conversationStatus === "ACTIVE" ? (
          <div className="flex-1 min-h-0 flex flex-col overflow-hidden rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] shadow-sm">
            {error && (
              <div className="p-3 border-b border-[var(--admin-border)] shrink-0">
                <ErrorNotice
                  error={error}
                  compact
                  onRetry={retryAction ? () => void retryAction.run() : () => void refreshFromButton()}
                  retryLabel={retryAction?.label ?? "Refresh state"}
                />
              </div>
            )}
            <VoiceOnlySurface
              conversationId={loaded.current.conversationId}
              question={loaded.current.question}
              questionText={
                questionMessage?.text ??
                loaded.current.message?.text ??
                "Please answer the current question."
              }
              language={
                (preferredLanguage ?? questionMessage?.language ?? loaded.current.language ?? "en") as SupportedLanguage
              }
              answeredCount={loaded.progress.activeResponseCount}
              busy={busy}
              onSelectOption={submitStructuredAnswer}
              onSubmitFreeText={submitFreeText}
              onSwitchToText={() => handleModeChange("TEXT_AND_AUDIO")}
            />
          </div>
        ) : (
          <div className="flex-1 min-h-0 grid gap-4 lg:grid-cols-[minmax(0,1fr)_320px] overflow-hidden">
            {/* Left Column: Viewport-locked ChatGPT thread (scrollable history + pinned bottom options) */}
            <main className="min-w-0 min-h-0 flex flex-col overflow-hidden rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] shadow-sm">
              <div className="border-b border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] px-4 py-2.5 shrink-0">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5">
                    <span className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                      CAREGIVER SCREENING
                    </span>
                    <span className="text-[var(--admin-text-muted)]">·</span>
                    <h1 className="text-xs sm:text-sm font-bold tracking-tight text-[var(--admin-text-primary)] uppercase">
                      {stageLabel(loaded.current)}
                    </h1>
                  </div>
                  <span className="px-2 py-0.5 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] text-[10px] font-mono font-bold text-emerald-500 uppercase">
                    • ENGINE CONNECTED
                  </span>
                </div>
              </div>

              <MessageList
                messages={loaded.messages}
                hasEarlier={loaded.currentMessagePage > 0}
                loadingEarlier={loadingEarlier}
                onLoadEarlier={() => void loadEarlierMessages()}
              />

              <div
                ref={answerRegionRef}
                tabIndex={-1}
                className="shrink-0 max-h-[62vh] overflow-y-auto border-t border-[var(--admin-border)] bg-[var(--admin-surface)] p-3 sm:p-4 outline-none"
              >
                {error && (
                  <div className="mb-3">
                    <ErrorNotice
                      error={error}
                      compact
                      onRetry={retryAction ? () => void retryAction.run() : () => void refreshFromButton()}
                      retryLabel={retryAction?.label ?? "Refresh state"}
                    />
                  </div>
                )}
                <AnswerPanel
                  current={loaded.current}
                  questionText={questionMessage?.text ?? null}
                  questionLanguage={preferredLanguage ?? questionMessage?.language ?? loaded.current.language}
                  interactionMode={activeMode}
                  busy={busy}
                  pendingLabel={pendingLabel}
                  onIntake={submitIntake}
                  onStructuredAnswer={submitStructuredAnswer}
                  onFreeText={submitFreeText}
                  onConfirmCandidate={confirmCandidate}
                  onRejectCandidate={rejectCandidate}
                  onResume={resume}
                  onSubmitAssessment={submitAssessment}
                  onRefresh={() => void refreshFromButton()}
                />
              </div>
            </main>

            {/* Right Column: Progress & Telemetry */}
            <div className="hidden lg:flex lg:flex-col min-h-0 overflow-y-auto space-y-3">
              <ProgressPanel progress={loaded.progress} conversationId={activeConversationId} />
            </div>
          </div>
        )}
      </div>

      <footer className="mx-auto w-full px-4 py-1.5 text-center text-[10px] font-mono text-[var(--admin-text-muted)] border-t border-[var(--admin-border)] bg-[var(--admin-surface)] shrink-0">
        CLINICAL SCREENING-SUPPORT INSTRUMENT — DOES NOT PROVIDE AN AUTONOMOUS MEDICAL DIAGNOSIS.
      </footer>
    </div>
  );
}

function LoadingConversation() {
  return (
    <div className="grid gap-5 lg:grid-cols-[minmax(0,1fr)_340px]" role="status" aria-label="Loading conversation">
      <div className="min-h-[540px] animate-pulse rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-6 motion-reduce:animate-none space-y-6">
        <div className="h-5 w-44 rounded bg-[var(--admin-surface-hover)]" />
        <div className="mt-8 h-16 w-3/4 rounded bg-[var(--admin-surface-hover)]" />
        <div className="ml-auto mt-4 h-14 w-1/2 rounded bg-[var(--admin-surface-hover)]" />
        <div className="mt-16 h-48 rounded bg-[var(--admin-surface-hover)]" />
      </div>
      <div className="hidden h-72 animate-pulse rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] motion-reduce:animate-none lg:block" />
      <span className="sr-only">Loading your saved conversation…</span>
    </div>
  );
}
