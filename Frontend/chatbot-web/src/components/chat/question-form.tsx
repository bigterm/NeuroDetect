"use client";

import { useState, type FormEvent } from "react";
import { CheckIcon, SparkIcon } from "@/components/ui/icons";
import { VoiceRecorder } from "@/components/chat/voice-recorder";
import type { InteractionMode, Question } from "@/types/conversation";

interface QuestionFormProps {
  conversationId: string;
  question: Question;
  interactionMode?: InteractionMode;
  audioSpeaking?: boolean;
  autoSubmitOnSelect?: boolean;
  busy: boolean;
  onStructuredAnswer: (optionCode: string) => void;
  onFreeText: (text: string) => void;
}

export function QuestionForm({
  conversationId,
  question,
  interactionMode = "TEXT_AND_AUDIO",
  audioSpeaking = false,
  autoSubmitOnSelect = false,
  busy,
  onStructuredAnswer,
  onFreeText,
}: QuestionFormProps) {
  const [mode, setMode] = useState<"structured" | "natural">("structured");
  const [selected, setSelected] = useState("");
  const [text, setText] = useState("");
  const [validationError, setValidationError] = useState("");
  const [voiceDrawerOpen, setVoiceDrawerOpen] = useState(false);

  if (question.responseFormat !== "SINGLE_CHOICE" || question.options.length === 0) {
    return (
      <div className="mt-4 rounded-[4px] border border-amber-500/40 bg-[var(--admin-surface-subtle)] p-4 text-xs" role="status">
        <p className="font-bold text-[var(--admin-text-primary)] uppercase">This response format is not available</p>
        <p className="mt-1 text-[var(--admin-text-muted)] leading-relaxed">
          Your place is saved. The interface will not guess how to answer a question whose schema is unsupported or incomplete.
        </p>
      </div>
    );
  }

  function submitStructured(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected) {
      setValidationError("Choose one of the available answers before continuing.");
      return;
    }
    onStructuredAnswer(selected);
  }

  function submitNatural(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const value = text.trim();
    if (!value) {
      setValidationError("Describe the behaviour, or return to the approved answer choices.");
      return;
    }
    onFreeText(value);
  }

  function handleVoiceTranscript(transcript: string) {
    const clean = transcript.trim().toLowerCase();
    // Try to auto-match one of the options
    const matched = question.options.find(
      (opt) =>
        opt.code.toLowerCase() === clean ||
        opt.label.toLowerCase() === clean ||
        clean.includes(opt.label.toLowerCase()) ||
        clean.includes(opt.code.toLowerCase())
    );
    if (matched) {
      setSelected(matched.code);
      setValidationError("");
    } else {
      // Natural language clinical observation -> send for interpretation
      onFreeText(transcript);
    }
  }

  return (
    <div className="mt-4">
      {/* Mode Switcher Tabs */}
      <div className="inline-flex rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] p-1" role="tablist" aria-label="Answer method">
        <button
          type="button"
          role="tab"
          aria-selected={mode === "structured"}
          className={`h-[30px] px-3 text-xs font-bold uppercase rounded-[4px] transition-colors cursor-pointer ${
            mode === "structured"
              ? "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] shadow-sm"
              : "text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
          }`}
          onClick={() => {
            setMode("structured");
            setValidationError("");
          }}
        >
          Choose an option
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={mode === "natural"}
          className={`h-[30px] px-3 text-xs font-bold uppercase rounded-[4px] transition-colors cursor-pointer ${
            mode === "natural"
              ? "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] shadow-sm"
              : "text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)]"
          }`}
          onClick={() => {
            setMode("natural");
            setValidationError("");
          }}
        >
          Describe in your words
        </button>
      </div>

      {mode === "structured" ? (
        <div className="mt-2.5 space-y-3">
          <form onSubmit={submitStructured} noValidate>
            <fieldset>
              <legend className="sr-only">Available answers</legend>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                {question.options.map((option) => {
                  const isSelected = selected === option.code;
                  return (
                    <label
                      key={option.code}
                      className={`relative flex min-h-[40px] items-center gap-2.5 border rounded-[4px] px-3 py-2 text-xs font-medium cursor-pointer transition-colors ${
                        isSelected
                          ? "border-[var(--admin-border-strong)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-border-strong)] text-[var(--admin-text-primary)]"
                          : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-border-strong)] text-[var(--admin-text-secondary)]"
                      }`}
                    >
                      <input
                        className="sr-only"
                        type="radio"
                        name="question-answer"
                        value={option.code}
                        checked={isSelected}
                        onChange={() => {
                          setSelected(option.code);
                          setValidationError("");
                          if (autoSubmitOnSelect && !busy) {
                            onStructuredAnswer(option.code);
                          }
                        }}
                      />
                      <span
                        className={`w-4 h-4 rounded-full border flex items-center justify-center shrink-0 transition-colors ${
                          isSelected
                            ? "border-[var(--admin-action-bg)] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)]"
                            : "border-[var(--admin-border-strong)] bg-[var(--admin-surface)]"
                        }`}
                      >
                        {isSelected && <span className="w-1.5 h-1.5 rounded-full bg-white" />}
                      </span>
                      <span className="leading-snug" lang="en">
                        {option.label.replace(/\s*\((?:synthetic\s+fixture|परीक्षण|test)\)/gi, "").trim()}
                      </span>
                    </label>
                  );
                })}
              </div>
            </fieldset>
            {validationError && (
              <p className="mt-2 text-xs font-bold text-red-500 font-mono" role="alert">
                {validationError}
              </p>
            )}
            <div className="mt-3 flex flex-wrap items-center gap-2.5">
              <button
                type="submit"
                className="admin-btn-primary h-[36px] px-5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2 shadow-sm w-full sm:w-auto"
                disabled={busy}
              >
                {busy ? <span className="loading-dot" aria-hidden="true" /> : <CheckIcon className="size-4" />}
                {busy ? "Recording answer…" : "Submit answer"}
              </button>
              {interactionMode === "TEXT_AND_AUDIO" && (
                <button
                  type="button"
                  onClick={() => setVoiceDrawerOpen((v) => !v)}
                  disabled={busy || audioSpeaking}
                  className="admin-btn-secondary h-[36px] px-3.5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
                >
                  <span className={`w-1.5 h-1.5 rounded-full ${audioSpeaking ? "bg-amber-500 animate-pulse" : "bg-emerald-500"}`} />
                  <span>
                    {audioSpeaking
                      ? "Audio playing…"
                      : voiceDrawerOpen
                      ? "Hide voice input"
                      : "Answer by voice"}
                  </span>
                </button>
              )}
            </div>
          </form>

          {/* Compact expandable Voice Input in Text + Audio mode so options stay above the fold */}
          {interactionMode === "TEXT_AND_AUDIO" && voiceDrawerOpen && (
            <div className="border-t border-[var(--admin-border-subtle)] pt-3">
              <VoiceRecorder
                conversationId={conversationId}
                busy={busy || audioSpeaking}
                onConfirmTranscript={handleVoiceTranscript}
              />
            </div>
          )}
        </div>
      ) : (
        <form className="mt-4" onSubmit={submitNatural} noValidate>
          <label className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block" htmlFor="natural-answer">
            Describe what you notice
          </label>
          <textarea
            id="natural-answer"
            className="admin-input !h-auto p-3 text-xs leading-relaxed rounded-[4px] w-full bg-[var(--admin-surface)] text-[var(--admin-text-primary)] border border-[var(--admin-border)] mt-2 focus:outline-none focus:border-[var(--admin-focus)]"
            rows={4}
            maxLength={2000}
            value={text}
            onChange={(event) => {
              setText(event.target.value);
              setValidationError("");
            }}
            aria-describedby="natural-answer-help"
            aria-invalid={Boolean(validationError)}
            placeholder="For example: My child sometimes responds after I call twice."
          />
          <div className="mt-2 flex items-start justify-between gap-4 text-xs font-mono">
            <p id="natural-answer-help" className="text-[var(--admin-text-muted)] text-[11px] leading-relaxed">
              Assisting clinical interpretation. Nothing is recorded in the clinical assessment until you confirm it.
            </p>
            <span className="shrink-0 text-[var(--admin-text-muted)] text-[11px]">{text.length}/2000</span>
          </div>
          {validationError && (
            <p className="mt-2 text-xs font-bold text-red-500 font-mono" role="alert">
              {validationError}
            </p>
          )}
          <div className="mt-4 flex flex-wrap items-center gap-3">
            <button
              type="submit"
              className="admin-btn-primary h-[38px] px-5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2 shadow-sm"
              disabled={busy}
            >
              {busy ? <span className="loading-dot" aria-hidden="true" /> : <SparkIcon className="size-4" />}
              {busy ? "Waiting for local interpretation…" : "Interpret my answer"}
            </button>
          </div>
          {interactionMode !== "TEXT_ONLY" && (
            <VoiceRecorder
              conversationId={conversationId}
              busy={busy || audioSpeaking}
              onConfirmTranscript={onFreeText}
            />
          )}
        </form>
      )}
    </div>
  );
}
