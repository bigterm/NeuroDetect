"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { conversationApi, ConversationApiError } from "@/lib/api/conversation-client";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { createRequestId } from "@/lib/request-id";
import {
  CheckIcon,
  MicrophoneIcon,
  RefreshIcon,
  SparkIcon,
  StopIcon,
  TrashIcon,
  WarningIcon,
} from "@/components/ui/icons";
import type { SupportedLanguage } from "@/types/conversation";

type RecorderState =
  | "IDLE"
  | "REQUESTING_PERMISSION"
  | "RECORDING"
  | "STOPPING"
  | "AUDIO_READY"
  | "UPLOADING"
  | "TRANSCRIBED"
  | "ERROR";

interface VoiceError {
  code: string;
  message: string;
}

interface VoiceRecorderProps {
  conversationId: string;
  busy: boolean;
  onConfirmTranscript: (text: string) => void;
}

const MAX_RECORDING_SECONDS = 60;
const MIME_CANDIDATES = [
  "audio/webm;codecs=opus",
  "audio/webm",
  "audio/mp4",
  "audio/ogg;codecs=opus",
];

const VOICE_LANGUAGE_OPTIONS: { value: SupportedLanguage | "auto"; label: string }[] = [
  { value: "auto", label: "Detect automatically" },
  { value: "en", label: "English" },
  { value: "hi", label: "Hindi" },
  { value: "hi-Latn", label: "Hinglish" },
];

export function VoiceRecorder({
  conversationId,
  busy,
  onConfirmTranscript,
}: VoiceRecorderProps) {
  const [state, setState] = useState<RecorderState>("IDLE");
  const [elapsedSeconds, setElapsedSeconds] = useState(0);
  const [audioBlob, setAudioBlob] = useState<Blob | null>(null);
  const [audioUrl, setAudioUrl] = useState<string | null>(null);
  const [mimeType, setMimeType] = useState("");
  const [languageHint, setLanguageHint] = useState<SupportedLanguage | "auto">("auto");
  const [transcript, setTranscript] = useState("");
  const [detectedLanguage, setDetectedLanguage] = useState<string | null>(null);
  const [processingSeconds, setProcessingSeconds] = useState<number | null>(null);
  const [error, setError] = useState<VoiceError | null>(null);
  const mediaRecorderRef = useRef<MediaRecorder | null>(null);
  const mediaStreamRef = useRef<MediaStream | null>(null);
  const chunksRef = useRef<Blob[]>([]);
  const timerRef = useRef<number | null>(null);
  const startedAtRef = useRef(0);
  const discardOnStopRef = useRef(false);
  const requestIdRef = useRef("");
  const mountedRef = useRef(true);

  const stopTracks = useCallback(() => {
    mediaStreamRef.current?.getTracks().forEach((track) => track.stop());
    mediaStreamRef.current = null;
  }, []);

  const clearTimer = useCallback(() => {
    if (timerRef.current !== null) window.clearInterval(timerRef.current);
    timerRef.current = null;
  }, []);

  const releaseAudioUrl = useCallback(() => {
    setAudioUrl((current) => {
      if (current) URL.revokeObjectURL(current);
      return null;
    });
  }, []);

  const reset = useCallback(() => {
    clearTimer();
    stopTracks();
    releaseAudioUrl();
    chunksRef.current = [];
    requestIdRef.current = "";
    setAudioBlob(null);
    setMimeType("");
    setTranscript("");
    setDetectedLanguage(null);
    setProcessingSeconds(null);
    setElapsedSeconds(0);
    setError(null);
    setState("IDLE");
  }, [clearTimer, releaseAudioUrl, stopTracks]);

  const stopRecording = useCallback(() => {
    const recorder = mediaRecorderRef.current;
    if (!recorder || recorder.state === "inactive") return;
    clearTimer();
    setState("STOPPING");
    try {
      recorder.requestData();
    } catch {
      // Some browsers flush automatically when stop() is called.
    }
    recorder.stop();
    stopTracks();
  }, [clearTimer, stopTracks]);

  useEffect(() => {
    mountedRef.current = true;
    const stopWhenHidden = () => {
      if (document.visibilityState === "hidden" && mediaRecorderRef.current?.state === "recording") {
        stopRecording();
      }
    };
    document.addEventListener("visibilitychange", stopWhenHidden);
    return () => {
      mountedRef.current = false;
      document.removeEventListener("visibilitychange", stopWhenHidden);
      clearTimer();
      if (mediaRecorderRef.current && mediaRecorderRef.current.state !== "inactive") {
        discardOnStopRef.current = true;
        mediaRecorderRef.current.stop();
      }
      stopTracks();
      if (audioUrl) URL.revokeObjectURL(audioUrl);
    };
  }, [audioUrl, clearTimer, stopRecording, stopTracks]);

  useEffect(() => {
    if (state === "RECORDING" && elapsedSeconds >= MAX_RECORDING_SECONDS) stopRecording();
  }, [elapsedSeconds, state, stopRecording]);

  function supportedMimeType(): string | null {
    if (typeof MediaRecorder === "undefined") return null;
    return MIME_CANDIDATES.find((candidate) => MediaRecorder.isTypeSupported(candidate)) ?? null;
  }

  async function startRecording() {
    setError(null);
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === "undefined") {
      setError({
        code: "RECORDING_UNSUPPORTED",
        message: "This browser cannot record audio here. You can still type your answer.",
      });
      setState("ERROR");
      return;
    }
    const selectedMimeType = supportedMimeType();
    if (!selectedMimeType) {
      setError({
        code: "RECORDING_UNSUPPORTED",
        message: "This browser does not provide a supported recording format. You can still type your answer.",
      });
      setState("ERROR");
      return;
    }

    reset();
    setState("REQUESTING_PERMISSION");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({
        audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true },
        video: false,
      });
      if (!mountedRef.current) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }
      mediaStreamRef.current = stream;
      chunksRef.current = [];
      discardOnStopRef.current = false;
      const recorder = new MediaRecorder(stream, { mimeType: selectedMimeType });
      mediaRecorderRef.current = recorder;
      setMimeType(selectedMimeType);
      recorder.ondataavailable = (event) => {
        if (event.data.size > 0) chunksRef.current.push(event.data);
      };
      recorder.onerror = () => {
        clearTimer();
        stopTracks();
        if (!mountedRef.current) return;
        setError({
          code: "MICROPHONE_UNAVAILABLE",
          message: "Recording was interrupted. You can retry or type your answer.",
        });
        setState("ERROR");
      };
      recorder.onstop = () => {
        clearTimer();
        stopTracks();
        mediaRecorderRef.current = null;
        if (!mountedRef.current) return;
        if (discardOnStopRef.current) {
          discardOnStopRef.current = false;
          reset();
          return;
        }
        const recording = new Blob(chunksRef.current, { type: selectedMimeType });
        chunksRef.current = [];
        if (recording.size === 0) {
          setError({
            code: "EMPTY_AUDIO",
            message: "No audio was captured. Try recording again or type your answer.",
          });
          setState("ERROR");
          return;
        }
        requestIdRef.current = createRequestId("transcription");
        setAudioBlob(recording);
        setAudioUrl(URL.createObjectURL(recording));
        setState("AUDIO_READY");
      };
      recorder.start(250);
      startedAtRef.current = Date.now();
      setElapsedSeconds(0);
      setState("RECORDING");
      timerRef.current = window.setInterval(() => {
        setElapsedSeconds(Math.min(MAX_RECORDING_SECONDS, Math.floor((Date.now() - startedAtRef.current) / 1000)));
      }, 250);
    } catch (permissionError) {
      stopTracks();
      const denied = permissionError instanceof DOMException
        && ["NotAllowedError", "SecurityError"].includes(permissionError.name);
      setError({
        code: denied ? "MICROPHONE_PERMISSION_DENIED" : "MICROPHONE_UNAVAILABLE",
        message: denied
          ? "Microphone permission was denied. Allow it in browser settings or type your answer."
          : "No usable microphone is available. You can still type your answer.",
      });
      setState("ERROR");
    }
  }

  function cancelRecording() {
    if (mediaRecorderRef.current?.state === "recording") {
      discardOnStopRef.current = true;
      stopRecording();
      return;
    }
    reset();
  }

  function recordingFilename(): string {
    const normalized = mimeType.split(";", 1)[0];
    if (normalized === "audio/mp4") return "recording.mp4";
    if (normalized === "audio/ogg") return "recording.ogg";
    return "recording.webm";
  }

  async function uploadRecording() {
    if (!audioBlob || !requestIdRef.current) return;
    setError(null);
    setState("UPLOADING");
    try {
      const response = await conversationApi.transcribe(
        conversationId,
        audioBlob,
        recordingFilename(),
        languageHint,
        requestIdRef.current,
      );
      if (!response.requiresUserConfirmation || !response.transcript.editable) {
        throw new ConversationApiError(
          "INVALID_STT_RESPONSE",
          "The transcript was not returned as editable and unconfirmed.",
          502,
        );
      }
      setTranscript(response.transcript.text);
      setDetectedLanguage(response.transcript.detectedLanguage);
      setProcessingSeconds(response.processingSeconds);
      setState("TRANSCRIBED");
    } catch (uploadError) {
      const apiError = uploadError instanceof ConversationApiError ? uploadError : null;
      setError({
        code: apiError?.code ?? "TRANSCRIPTION_FAILED",
        message: apiError?.message ?? "The local transcription request failed. You can retry or type your answer.",
      });
      setState("ERROR");
    }
  }

  function confirmTranscript() {
    const edited = transcript.trim();
    if (!edited) {
      setError({
        code: "EMPTY_TRANSCRIPT",
        message: "The transcript is empty. Edit it, retry the recording, or type your answer.",
      });
      return;
    }
    setError(null);
    onConfirmTranscript(edited);
  }

  const recording = state === "RECORDING" || state === "STOPPING";
  const hasReusableAudio = Boolean(audioBlob);

  return (
    <section className="mt-4 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] p-4" aria-labelledby="voice-answer-title">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h3 id="voice-answer-title" className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
            Or answer by voice
          </h3>
          <p className="mt-1 text-xs text-[var(--admin-text-muted)] leading-relaxed">
            Audio stays on this local engine. You can review, edit, and confirm the transcript before submission.
          </p>
        </div>
        <div className="text-xs font-mono text-[var(--admin-text-muted)] flex items-center gap-2">
          <span>Spoken language:</span>
          <AdminSelect<SupportedLanguage | "auto">
            value={languageHint}
            onChange={(val) => setLanguageHint(val)}
            options={VOICE_LANGUAGE_OPTIONS}
            size="sm"
            disabled={recording || state === "UPLOADING"}
            aria-label="Spoken language"
          />
        </div>
      </div>

      <p className="sr-only" role="status" aria-live="polite">
        {voiceStatus(state, elapsedSeconds)}
      </p>

      {state === "IDLE" && (
        <button
          type="button"
          className="admin-btn-secondary mt-3 h-[36px] px-3.5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2"
          onClick={() => void startRecording()}
          disabled={busy}
        >
          <MicrophoneIcon className="size-4" /> Record a short answer
        </button>
      )}

      {state === "REQUESTING_PERMISSION" && (
        <div className="mt-3 flex items-center gap-2 text-xs font-mono text-[var(--admin-text-muted)]" role="status">
          <span className="loading-dot" aria-hidden="true" /> Waiting for microphone permission…
        </div>
      )}

      {recording && (
        <div className="mt-3 rounded-[4px] border border-red-500/30 bg-red-500/5 p-3.5">
          <div className="flex items-center justify-between gap-4">
            <p className="flex items-center gap-2 text-xs font-mono font-bold uppercase text-red-600">
              <span className="size-2 rounded-full bg-red-600 motion-safe:animate-pulse" aria-hidden="true" />
              {state === "STOPPING" ? "Finishing recording" : "Recording"}
            </p>
            <time className="font-mono text-xs text-[var(--admin-text-primary)]">{formatTime(elapsedSeconds)} / 01:00</time>
          </div>
          <div className="mt-3 flex flex-wrap gap-2">
            <button
              type="button"
              className="admin-btn-primary h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
              onClick={stopRecording}
              disabled={state === "STOPPING"}
            >
              <StopIcon className="size-4" /> Stop recording
            </button>
            <button
              type="button"
              className="admin-btn-secondary h-[34px] px-3.5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
              onClick={cancelRecording}
            >
              <TrashIcon className="size-4" /> Cancel
            </button>
          </div>
        </div>
      )}

      {(state === "AUDIO_READY" || state === "UPLOADING") && audioUrl && (
        <div className="mt-3">
          <p className="text-xs font-mono font-bold uppercase text-[var(--admin-text-primary)]">Recording ready</p>
          <audio className="mt-2 w-full h-[36px]" controls src={audioUrl} aria-label="Recorded answer preview" />
          <div className="mt-3 flex flex-wrap gap-2">
            <button
              type="button"
              className="admin-btn-primary h-[36px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2"
              onClick={() => void uploadRecording()}
              disabled={state === "UPLOADING" || busy}
            >
              {state === "UPLOADING" ? <span className="loading-dot" aria-hidden="true" /> : <SparkIcon className="size-4" />}
              {state === "UPLOADING" ? "Transcribing locally…" : "Transcribe recording"}
            </button>
            <button
              type="button"
              className="admin-btn-secondary h-[36px] px-3 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
              onClick={cancelRecording}
              disabled={state === "UPLOADING"}
            >
              <RefreshIcon className="size-4" /> Record again
            </button>
          </div>
        </div>
      )}

      {state === "TRANSCRIBED" && (
        <div className="mt-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-3.5 space-y-2">
          <label className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block" htmlFor="voice-transcript">
            Review and edit the recognized words
          </label>
          <textarea
            id="voice-transcript"
            className="admin-input !h-auto p-3 text-xs leading-relaxed rounded-[4px] w-full bg-[var(--admin-surface)] text-[var(--admin-text-primary)] border border-[var(--admin-border)] focus:outline-none focus:border-[var(--admin-focus)]"
            rows={4}
            maxLength={2000}
            value={transcript}
            onChange={(event) => {
              setTranscript(event.target.value);
              setError(null);
            }}
            aria-describedby="voice-transcript-help"
          />
          <p id="voice-transcript-help" className="text-[11px] font-mono text-[var(--admin-text-muted)]">
            {detectedLanguage ? `Detected: ${detectedLanguage}. ` : ""}
            {processingSeconds !== null ? `Processed in ${processingSeconds.toFixed(1)}s. ` : ""}
            Confirming sends this verified text for clinical question interpretation.
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            <button
              type="button"
              className="admin-btn-primary h-[36px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
              onClick={confirmTranscript}
              disabled={busy}
            >
              <CheckIcon className="size-4" /> Confirm transcript
            </button>
            <button
              type="button"
              className="admin-btn-secondary h-[36px] px-3 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-1.5"
              onClick={reset}
              disabled={busy}
            >
              <RefreshIcon className="size-4" /> Retry recording
            </button>
            <button
              type="button"
              className="h-[36px] px-3 text-xs font-mono uppercase text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)]"
              onClick={reset}
              disabled={busy}
            >
              Cancel voice input
            </button>
          </div>
        </div>
      )}

      {error && (
        <div className="mt-3 rounded-[4px] border border-red-500/30 bg-red-500/5 p-3 text-xs" role="alert">
          <p className="flex items-start gap-2 font-mono text-red-600">
            <WarningIcon className="mt-0.5 size-4 shrink-0" />
            <span>{error.message}</span>
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            {hasReusableAudio && (
              <button
                type="button"
                className="admin-btn-secondary h-[32px] px-3 text-xs font-bold uppercase rounded-[4px]"
                onClick={() => void uploadRecording()}
                disabled={busy}
              >
                Retry transcription
              </button>
            )}
            <button
              type="button"
              className="admin-btn-secondary h-[32px] px-3 text-xs font-bold uppercase rounded-[4px]"
              onClick={reset}
            >
              Dismiss voice input
            </button>
          </div>
        </div>
      )}
    </section>
  );
}

function formatTime(seconds: number): string {
  return `00:${String(seconds).padStart(2, "0")}`;
}

function voiceStatus(state: RecorderState, elapsedSeconds: number): string {
  switch (state) {
    case "REQUESTING_PERMISSION": return "Waiting for microphone permission.";
    case "RECORDING": return `Recording. ${elapsedSeconds} seconds elapsed.`;
    case "STOPPING": return "Stopping the recording.";
    case "AUDIO_READY": return "Recording ready for local transcription.";
    case "UPLOADING": return "Local speech recognition is processing the recording.";
    case "TRANSCRIBED": return "Transcript ready for review and editing.";
    case "ERROR": return "Voice input encountered an error. Text input remains available.";
    default: return "Voice input is ready.";
  }
}

