"use client";

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { conversationApi, ConversationApiError } from "@/lib/api/conversation-client";
import { getScreeningCopy } from "@/lib/i18n/screening-copy";
import { createRequestId } from "@/lib/request-id";
import {
  CheckIcon,
  MicrophoneIcon,
  RefreshIcon,
  SpeakerIcon,
  StopIcon,
  WarningIcon,
} from "@/components/ui/icons";
import type {
  Question,
  QuestionOption,
  SupportedLanguage,
} from "@/types/conversation";

type VoiceTurnPhase =
  | "READY_TO_BEGIN"
  | "SPEAKING_QUESTION"
  | "LISTENING"
  | "TRANSCRIBING"
  | "CONFIRMING_ANSWER"
  | "SUBMITTING"
  | "ERROR";

interface VoiceOnlySurfaceProps {
  conversationId: string;
  question: Question;
  questionText: string;
  language: SupportedLanguage;
  answeredCount: number;
  busy: boolean;
  onSelectOption: (optionCode: string) => void;
  onSubmitFreeText: (text: string) => void;
  onSwitchToText: () => void;
}

const MIME_CANDIDATES = [
  "audio/webm;codecs=opus",
  "audio/webm",
  "audio/mp4",
  "audio/ogg;codecs=opus",
];

function matchSpokenOption(transcript: string, options: QuestionOption[]): QuestionOption | null {
  const norm = transcript.trim().toLowerCase().replace(/[.,!?।]+/g, " ").replace(/\s+/g, " ");
  if (!norm) return null;

  // 1. Direct label or code match
  for (const opt of options) {
    const label = opt.label.toLowerCase();
    const code = opt.code.toLowerCase().replace(/_/g, " ");
    if (norm === label || norm === code || norm.includes(label)) {
      return opt;
    }
  }

  // 2. Multilingual EN / HI / Hinglish canonical keyword & sentiment mapping
  const rules: { codes: string[]; patterns: RegExp }[] = [
    {
      codes: ["NOT_APPLICABLE"],
      patterns: /\b(not applicable|laagu nahi|lagu nahi|does not apply)\b|लागू नहीं/i,
    },
    {
      codes: ["NOT_SURE", "UNSURE"],
      patterns: /\b(not sure|unsure|pata nahi|pakka nahi|maloom nahi|don't know|dont know|maybe|shayad)\b|पता नहीं|पक्का नहीं|शायद/i,
    },
    {
      codes: ["OFTEN", "ALWAYS", "YES"],
      patterns: /\b(often|always|frequently|aksar|hamesha|bahut baar|zyada|jyada|roz|daily|most of the time)\b|अक्सर|हमेशा|ज़्यादा|ज्यादा|रोज़/i,
    },
    {
      codes: ["SOMETIMES", "YES"],
      patterns: /\b(sometimes|occasionally|kabhi kabhi|kabhi-kabhi|thoda bahut|kuch baar|thoda)\b|कभी-कभी|कभी कभी|थोड़ा/i,
    },
    {
      codes: ["RARELY", "NEVER", "NO"],
      patterns: /\b(rarely|never|hardly|seldom|bahut kam|kam hi|kabhi nahi|bilkul nahi)\b|बहुत कम|कभी नहीं|बिल्कुल नहीं/i,
    },
    {
      codes: ["NO"],
      patterns: /\b(no|nope|nahi|nahin|na|not really|doesn't|doesnt|don't|dont)\b|नहीं|नही/i,
    },
    {
      codes: ["YES"],
      patterns: /\b(yes|yeah|yep|haan|han|ha|bilkul|ji haan|definitely|true|correct|hota hai|karta hai|karti hai)\b|हाँ|हां|जी हाँ|होता है|करता है|करती है/i,
    },
  ];

  for (const rule of rules) {
    if (rule.patterns.test(norm)) {
      for (const code of rule.codes) {
        const found = options.find((o) => o.code.toUpperCase() === code);
        if (found) return found;
      }
    }
  }

  // Fallback for open-ended spoken observations: pick NOT_SURE or SOMETIMES so hands-free flow never stalls
  return (
    options.find((o) => o.code.toUpperCase() === "SOMETIMES") ??
    options.find((o) => o.code.toUpperCase() === "NOT_SURE" || o.code.toUpperCase() === "UNSURE") ??
    options[0] ??
    null
  );
}

export function VoiceOnlySurface({
  conversationId,
  question,
  questionText,
  language,
  answeredCount,
  busy,
  onSelectOption,
  onSubmitFreeText,
  onSwitchToText,
}: VoiceOnlySurfaceProps) {
  const copy = useMemo(() => getScreeningCopy(language), [language]);
  const [unlocked, setUnlocked] = useState(false);
  const [phase, setPhase] = useState<VoiceTurnPhase>("READY_TO_BEGIN");
  const [showCaption, setShowCaption] = useState(true);
  const [transcript, setTranscript] = useState("");
  const [matchedOption, setMatchedOption] = useState<QuestionOption | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [listeningSeconds, setListeningSeconds] = useState(0);

  const audioRef = useRef<HTMLAudioElement | null>(null);
  const audioUrlRef = useRef<string | null>(null);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const mediaStreamRef = useRef<MediaStream | null>(null);
  const audioCtxRef = useRef<AudioContext | null>(null);
  const rafRef = useRef<number | null>(null);
  const timerRef = useRef<number | null>(null);
  const autoAdvanceRef = useRef<number | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const turnTokenRef = useRef(0);
  const mountedRef = useRef(true);

  const stopRecordingHardware = useCallback(() => {
    if (rafRef.current !== null) {
      window.cancelAnimationFrame(rafRef.current);
      rafRef.current = null;
    }
    if (timerRef.current !== null) {
      window.clearInterval(timerRef.current);
      timerRef.current = null;
    }
    if (audioCtxRef.current) {
      void audioCtxRef.current.close().catch(() => {});
      audioCtxRef.current = null;
    }
    if (mediaRecorderRef.current && mediaRecorderRef.current.state !== "inactive") {
      try {
        mediaRecorderRef.current.stop();
      } catch {
        // ignore stop race
      }
    }
    mediaRecorderRef.current = null;
    mediaStreamRef.current?.getTracks().forEach((t) => t.stop());
    mediaStreamRef.current = null;
  }, []);

  const stopAudioPlayback = useCallback(() => {
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current.onended = null;
      audioRef.current.onerror = null;
      audioRef.current = null;
    }
    if (audioUrlRef.current) {
      URL.revokeObjectURL(audioUrlRef.current);
      audioUrlRef.current = null;
    }
  }, []);

  const stopAll = useCallback(() => {
    turnTokenRef.current += 1;
    if (autoAdvanceRef.current !== null) {
      window.clearTimeout(autoAdvanceRef.current);
      autoAdvanceRef.current = null;
    }
    stopAudioPlayback();
    stopRecordingHardware();
  }, [stopAudioPlayback, stopRecordingHardware]);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
      stopAll();
    };
  }, [stopAll]);

  const transcribeBlob = useCallback(
    async (blob: Blob, mimeType: string, token: number) => {
      if (!mountedRef.current || token !== turnTokenRef.current) return;
      setPhase("TRANSCRIBING");
      setErrorMessage(null);
      try {
        const ext = mimeType.includes("mp4") ? "m4a" : mimeType.includes("ogg") ? "ogg" : "webm";
        const res = await conversationApi.transcribe(
          conversationId,
          blob,
          `voice-answer.${ext}`,
          language,
          createRequestId("voice-only-stt"),
        );
        if (!mountedRef.current || token !== turnTokenRef.current) return;
        const text = (res.transcript?.text ?? "").trim();
        if (!text) {
          setErrorMessage(copy.voice.noSpeechDetected);
          setPhase("ERROR");
          return;
        }
        setTranscript(text);
        const resolved = matchSpokenOption(text, question.options);
        setMatchedOption(resolved);
        setPhase("CONFIRMING_ANSWER");

        // Truly hands-free: show heard answer + matched option for 1.5s (with Undo), then auto-advance!
        if (resolved) {
          autoAdvanceRef.current = window.setTimeout(() => {
            if (!mountedRef.current || token !== turnTokenRef.current) return;
            setPhase("SUBMITTING");
            onSelectOption(resolved.code);
          }, 1500);
        }
      } catch (err: unknown) {
        if (!mountedRef.current || token !== turnTokenRef.current) return;
        const msg =
          err instanceof ConversationApiError
            ? err.message
            : err instanceof Error
            ? err.message
            : copy.voice.noSpeechDetected;
        setErrorMessage(msg);
        setPhase("ERROR");
      }
    },
    [conversationId, language, question.options, copy.voice.noSpeechDetected, onSelectOption],
  );

  const startListening = useCallback(
    async (token: number) => {
      if (!mountedRef.current || token !== turnTokenRef.current) return;
      stopAudioPlayback();
      setErrorMessage(null);
      setTranscript("");
      setMatchedOption(null);
      setListeningSeconds(0);

      if (typeof navigator === "undefined" || !navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
        setErrorMessage(copy.voice.micErrorTitle);
        setPhase("ERROR");
        return;
      }

      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          audio: { echoCancellation: true, noiseSuppression: true, autoGainControl: true },
        });
        if (!mountedRef.current || token !== turnTokenRef.current) {
          stream.getTracks().forEach((t) => t.stop());
          return;
        }
        mediaStreamRef.current = stream;

        const mimeType =
          MIME_CANDIDATES.find((c) => typeof MediaRecorder.isTypeSupported === "function" && MediaRecorder.isTypeSupported(c)) ??
          "audio/webm";
        const recorder = new MediaRecorder(stream, mimeType ? { mimeType } : undefined);
        mediaRecorderRef.current = recorder;
        chunksRef.current = [];

        recorder.ondataavailable = (ev) => {
          if (ev.data && ev.data.size > 0) chunksRef.current.push(ev.data);
        };
        recorder.onstop = () => {
          stream.getTracks().forEach((t) => t.stop());
          mediaStreamRef.current = null;
          if (!mountedRef.current || token !== turnTokenRef.current) return;
          const recorded = new Blob(chunksRef.current, { type: mimeType });
          if (recorded.size < 400) {
            setErrorMessage(copy.voice.noSpeechDetected);
            setPhase("ERROR");
            return;
          }
          void transcribeBlob(recorded, mimeType, token);
        };

        recorder.start(250);
        setPhase("LISTENING");

        const startedAt = Date.now();
        timerRef.current = window.setInterval(() => {
          const secs = Math.floor((Date.now() - startedAt) / 1000);
          setListeningSeconds(secs);
          if (secs >= 20 && recorder.state === "recording") {
            stopRecordingHardware();
          }
        }, 250);

        // Lightweight Web Audio RMS silence detector (stops 1.8s after user finishes speaking)
        if (typeof window !== "undefined" && "AudioContext" in window) {
          try {
            const ctx = new window.AudioContext();
            audioCtxRef.current = ctx;
            const src = ctx.createMediaStreamSource(stream);
            const analyser = ctx.createAnalyser();
            analyser.fftSize = 1024;
            src.connect(analyser);
            const data = new Uint8Array(analyser.fftSize);
            let sawSpeech = false;
            let silenceStart: number | null = null;

            const tick = () => {
              if (!mountedRef.current || token !== turnTokenRef.current || recorder.state !== "recording") {
                return;
              }
              analyser.getByteTimeDomainData(data);
              let sumSq = 0;
              for (let i = 0; i < data.length; i += 1) {
                const v = (data[i] - 128) / 128;
                sumSq += v * v;
              }
              const rms = Math.sqrt(sumSq / data.length);
              if (rms > 0.03) {
                sawSpeech = true;
                silenceStart = null;
              } else if (sawSpeech) {
                if (silenceStart === null) silenceStart = Date.now();
                else if (Date.now() - silenceStart > 1800) {
                  if (recorder.state === "recording") recorder.stop();
                  return;
                }
              }
              rafRef.current = window.requestAnimationFrame(tick);
            };
            rafRef.current = window.requestAnimationFrame(tick);
          } catch {
            // Manual "Done Speaking" button still works if AudioContext is unavailable
          }
        }
      } catch {
        if (!mountedRef.current || token !== turnTokenRef.current) return;
        setErrorMessage(copy.voice.micErrorTitle);
        setPhase("ERROR");
      }
    },
    [copy.voice.micErrorTitle, copy.voice.noSpeechDetected, stopAudioPlayback, stopRecordingHardware, transcribeBlob],
  );

  const speakCurrentQuestion = useCallback(async () => {
    stopAll();
    const token = turnTokenRef.current;
    setErrorMessage(null);
    setTranscript("");
    setMatchedOption(null);
    setPhase("SPEAKING_QUESTION");

    try {
      const response = await conversationApi.questionAudio(
        conversationId,
        question.questionId,
        question.questionnaireVersion,
        language,
      );
      if (!mountedRef.current || token !== turnTokenRef.current) return;
      const url = URL.createObjectURL(response.blob);
      audioUrlRef.current = url;
      const audio = new Audio(url);
      audioRef.current = audio;

      audio.onended = () => {
        if (!mountedRef.current || token !== turnTokenRef.current) return;
        void startListening(token);
      };
      audio.onerror = () => {
        if (!mountedRef.current || token !== turnTokenRef.current) return;
        setErrorMessage("Audio playback failed. You can tap an option below or retry.");
        setPhase("ERROR");
      };

      await audio.play();
    } catch (err: unknown) {
      if (!mountedRef.current || token !== turnTokenRef.current) return;
      const msg =
        err instanceof ConversationApiError
          ? err.message
          : "Tap Replay to hear the question, or choose an option below.";
      setErrorMessage(msg);
      setPhase("ERROR");
    }
  }, [conversationId, language, question.questionId, question.questionnaireVersion, startListening, stopAll]);

  // Automatically speak each new question once the user has unlocked audio with 1 tap
  useEffect(() => {
    if (!unlocked) return;
    void speakCurrentQuestion();
  }, [unlocked, question.questionId, question.questionnaireVersion, language, speakCurrentQuestion]);

  function handleDoneSpeaking() {
    if (mediaRecorderRef.current && mediaRecorderRef.current.state === "recording") {
      mediaRecorderRef.current.stop();
    }
  }

  function handleConfirmSpoken() {
    stopAll();
    setPhase("SUBMITTING");
    if (matchedOption) {
      onSelectOption(matchedOption.code);
    } else if (transcript.trim()) {
      onSubmitFreeText(transcript.trim());
    }
  }

  function handleDirectOption(code: string) {
    stopAll();
    setPhase("SUBMITTING");
    onSelectOption(code);
  }

  const orbActive = phase === "SPEAKING_QUESTION" || phase === "LISTENING" || phase === "TRANSCRIBING";

  return (
    <div className="flex-1 min-h-0 flex flex-col justify-between p-4 sm:p-6 bg-[var(--admin-surface)]">
      {/* Top Bar: Progress & Utility Controls */}
      <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-[var(--admin-border)] shrink-0">
        <div className="flex items-center gap-2">
          <span className="inline-block w-2 h-2 rounded-full bg-[var(--admin-action-bg)]" />
          <span className="font-mono text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
            {copy.voice.eyebrow}
          </span>
          <span className="px-2 py-0.5 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] font-mono text-[10px] text-[var(--admin-text-muted)]">
            Q{answeredCount + 1} · {language.toUpperCase()}
          </span>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => setShowCaption((v) => !v)}
            className="admin-btn-secondary h-8 px-2.5 text-[11px] font-mono font-semibold uppercase"
          >
            {showCaption ? copy.voice.hideCaption : copy.voice.showCaption}
          </button>
          <button
            type="button"
            onClick={() => {
              setUnlocked(true);
              void speakCurrentQuestion();
            }}
            disabled={busy}
            className="admin-btn-secondary h-8 px-2.5 text-[11px] font-mono font-semibold uppercase inline-flex items-center gap-1"
          >
            <RefreshIcon className="w-3.5 h-3.5" />
            <span>{copy.voice.replayQuestion}</span>
          </button>
          <button
            type="button"
            onClick={() => {
              stopAll();
              onSwitchToText();
            }}
            className="admin-btn-secondary h-8 px-2.5 text-[11px] font-mono font-bold uppercase"
          >
            {copy.voice.switchToText}
          </button>
        </div>
      </div>

      {/* Center Stage: Monochrome Voice Orb + Question Caption + Confirm Controls */}
      <div className="flex-1 min-h-0 flex flex-col items-center justify-center text-center max-w-2xl mx-auto w-full gap-4 py-3">
        {/* Monochrome Animated Orb */}
        <button
          type="button"
          onClick={() => {
            if (!unlocked || phase === "READY_TO_BEGIN" || phase === "ERROR") {
              setUnlocked(true);
              void speakCurrentQuestion();
            } else if (phase === "LISTENING") {
              handleDoneSpeaking();
            }
          }}
          disabled={busy || phase === "TRANSCRIBING" || phase === "SUBMITTING"}
          aria-label={phase === "LISTENING" ? copy.voice.doneSpeaking : copy.voice.tapToStart}
          className={`relative w-28 h-28 sm:w-32 sm:h-32 rounded-full border-2 flex items-center justify-center transition-all ${
            phase === "LISTENING"
              ? "border-[var(--admin-action-bg)] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] shadow-lg"
              : phase === "SPEAKING_QUESTION"
              ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)]"
              : "border-[var(--admin-border-strong)] bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)] hover:border-[var(--admin-action-bg)]"
          }`}
        >
          {orbActive && (
            <span
              className="absolute -inset-2.5 rounded-full border border-[var(--admin-border-strong)] animate-ping opacity-30 pointer-events-none"
              aria-hidden="true"
            />
          )}
          {phase === "SPEAKING_QUESTION" ? (
            <SpeakerIcon className="w-10 h-10" />
          ) : (
            <MicrophoneIcon className="w-10 h-10" />
          )}
        </button>

        {/* Status Pill */}
        <div className="font-mono text-xs font-bold uppercase tracking-widest text-[var(--admin-text-muted)]">
          {phase === "READY_TO_BEGIN" && copy.voice.tapToStart}
          {phase === "SPEAKING_QUESTION" && copy.voice.speaking}
          {phase === "LISTENING" && `${copy.voice.listening} (${listeningSeconds}s)`}
          {phase === "TRANSCRIBING" && copy.voice.transcribing}
          {phase === "CONFIRMING_ANSWER" && copy.voice.confirmTitle}
          {phase === "SUBMITTING" && copy.voice.submitting}
          {phase === "ERROR" &&
            (errorMessage && /mic|microphone|permission/i.test(errorMessage)
              ? copy.voice.micErrorTitle
              : "AUDIO / CONNECTION ISSUE")}
        </div>

        {/* Question Caption (Always accessible, never forces scroll) */}
        {showCaption && (
          <h2
            className="text-lg sm:text-xl font-bold text-[var(--admin-text-primary)] leading-snug max-w-xl"
            lang={language}
          >
            {questionText}
          </h2>
        )}

        {/* Phase-specific primary action */}
        {phase === "READY_TO_BEGIN" && (
          <div className="space-y-2">
            <p className="text-xs text-[var(--admin-text-muted)] max-w-md">{copy.voice.tapToStartHint}</p>
            <button
              type="button"
              onClick={() => {
                setUnlocked(true);
                void speakCurrentQuestion();
              }}
              className="admin-btn-primary h-11 px-6 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-2"
            >
              <SpeakerIcon className="w-4 h-4" />
              <span>{copy.voice.tapToStart}</span>
            </button>
          </div>
        )}

        {phase === "LISTENING" && (
          <div className="space-y-2">
            <p className="text-xs text-[var(--admin-text-muted)] max-w-md">{copy.voice.listeningHint}</p>
            <button
              type="button"
              onClick={handleDoneSpeaking}
              className="admin-btn-primary h-10 px-6 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-2"
            >
              <StopIcon className="w-4 h-4" />
              <span>{copy.voice.doneSpeaking}</span>
            </button>
          </div>
        )}

        {phase === "CONFIRMING_ANSWER" && (
          <div className="w-full max-w-lg p-4 rounded-[4px] border border-[var(--admin-border-strong)] bg-[var(--admin-surface-subtle)] space-y-3">
            <p className="text-sm font-semibold text-[var(--admin-text-primary)]" lang={language}>
              “{transcript}”
            </p>
            {matchedOption && (
              <div className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] text-xs font-mono font-bold text-[var(--admin-text-primary)]">
                <CheckIcon className="w-3.5 h-3.5" />
                <span>MATCHED OPTION: {matchedOption.label}</span>
              </div>
            )}
            <div className="flex items-center justify-center gap-2.5 pt-1">
              <button
                type="button"
                onClick={() => {
                  const token = ++turnTokenRef.current;
                  void startListening(token);
                }}
                disabled={busy}
                className="admin-btn-secondary h-10 px-4 text-xs font-bold uppercase"
              >
                {copy.voice.tryAgain}
              </button>
              <button
                type="button"
                onClick={handleConfirmSpoken}
                disabled={busy}
                className="admin-btn-primary h-10 px-6 text-xs font-bold uppercase"
              >
                {copy.voice.confirmAndNext}
              </button>
            </div>
          </div>
        )}

        {phase === "ERROR" && errorMessage && (
          <div className="w-full max-w-lg p-3 rounded-[4px] border border-amber-500/40 bg-amber-500/5 text-xs text-[var(--admin-text-secondary)] flex items-center justify-between gap-3">
            <div className="flex items-center gap-2 text-left">
              <WarningIcon className="w-4 h-4 text-amber-500 shrink-0" />
              <span>{errorMessage}</span>
            </div>
            <button
              type="button"
              onClick={() => {
                const token = ++turnTokenRef.current;
                void startListening(token);
              }}
              className="admin-btn-secondary h-8 px-3 text-[11px] font-bold uppercase shrink-0"
            >
              {copy.voice.tryAgain}
            </button>
          </div>
        )}
      </div>

      {/* Bottom Dock: Instant Fallback Option Pills (Zero Scroll) */}
      <div className="pt-3 border-t border-[var(--admin-border)] shrink-0 space-y-2">
        <div className="text-center font-mono text-[10px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
          {copy.voice.orTapOption}
        </div>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-2 max-w-2xl mx-auto">
          {question.options.map((opt) => (
            <button
              key={opt.code}
              type="button"
              disabled={busy || phase === "SUBMITTING"}
              onClick={() => handleDirectOption(opt.code)}
              className="h-10 px-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-action-bg)] hover:bg-[var(--admin-surface-subtle)] text-xs font-bold text-[var(--admin-text-primary)] transition-all truncate disabled:opacity-50"
            >
              {opt.label}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}
