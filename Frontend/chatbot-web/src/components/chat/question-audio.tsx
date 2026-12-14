"use client";

import { useEffect, useRef, useState } from "react";
import { conversationApi, ConversationApiError } from "@/lib/api/conversation-client";
import { PauseIcon, PlayIcon, ReplayIcon, SpeakerIcon, WarningIcon } from "@/components/ui/icons";

interface QuestionAudioProps {
  conversationId: string;
  questionId: string;
  questionnaireVersion: number;
  language: string;
  autoPlay?: boolean;
  onSpeakingChange?: (speaking: boolean) => void;
}

type PlaybackState = "IDLE" | "LOADING" | "READY" | "PLAYING" | "PAUSED" | "ENDED" | "ERROR";

export function QuestionAudio({
  conversationId,
  questionId,
  questionnaireVersion,
  language,
  autoPlay = false,
  onSpeakingChange,
}: QuestionAudioProps) {
  const [state, setState] = useState<PlaybackState>("IDLE");
  const [source, setSource] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [playbackRate, setPlaybackRate] = useState<1 | 0.85>(1);
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const playbackTokenRef = useRef(0);

  useEffect(() => {
    onSpeakingChange?.(state === "PLAYING");
  }, [state, onSpeakingChange]);

  useEffect(() => {
    const audio = audioRef.current;
    if (audio) {
      audio.playbackRate = playbackRate;
    }
  }, [playbackRate, source]);

  useEffect(() => {
    const audio = audioRef.current;
    return () => {
      playbackTokenRef.current += 1;
      audio?.pause();
      onSpeakingChange?.(false);
      if (source) URL.revokeObjectURL(source);
    };
  }, [conversationId, questionId, questionnaireVersion, language, source, onSpeakingChange]);

  async function loadAndPlay() {
    const token = ++playbackTokenRef.current;
    setState("LOADING");
    setError(null);
    try {
      const response = await conversationApi.questionAudio(
        conversationId,
        questionId,
        questionnaireVersion,
        language,
      );
      if (token !== playbackTokenRef.current) return;
      const url = URL.createObjectURL(response.blob);
      if (source) URL.revokeObjectURL(source);
      setSource(url);
      setState("READY");
      window.setTimeout(() => {
        if (token !== playbackTokenRef.current) return;
        const audio = audioRef.current;
        if (!audio) return;
        audio.playbackRate = playbackRate;
        void audio.play().catch(() => setState("READY"));
      }, 0);
    } catch (loadError) {
      if (token !== playbackTokenRef.current) return;
      const apiError = loadError instanceof ConversationApiError ? loadError : null;
      setError(apiError?.message ?? "Question audio could not be played.");
      setState("ERROR");
    }
  }

  useEffect(() => {
    if (!autoPlay) return;
    void loadAndPlay();
    // Only auto-trigger when question/language/mode mounts
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [autoPlay, conversationId, questionId, questionnaireVersion, language]);

  function togglePlayback() {
    const audio = audioRef.current;
    if (!audio || !source) {
      void loadAndPlay();
      return;
    }
    if (state === "PLAYING") {
      audio.pause();
      return;
    }
    if (state === "ENDED") audio.currentTime = 0;
    audio.playbackRate = playbackRate;
    void audio.play().catch(() => {
      setError("Your browser blocked audio playback. Select play again.");
      setState("READY");
    });
  }

  const label = state === "LOADING"
    ? "Generating question audio"
    : state === "PLAYING"
      ? "Pause question audio"
      : state === "PAUSED"
        ? "Resume question audio"
        : state === "ENDED"
          ? "Replay question audio"
          : state === "READY"
            ? "Play question audio"
            : "Listen to question";

  return (
    <div className="mt-3">
      <audio
        ref={audioRef}
        src={source ?? undefined}
        preload="none"
        onPlay={() => setState("PLAYING")}
        onPause={() => setState((current) => current === "ENDED" ? current : "PAUSED")}
        onEnded={() => setState("ENDED")}
        onError={() => {
          setError("The generated question audio could not be decoded by this browser.");
          setState("ERROR");
        }}
      />
      <div className="flex flex-wrap items-center gap-2">
        <button
          type="button"
          className="admin-btn-secondary h-[36px] px-3.5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2 shadow-sm"
          onClick={togglePlayback}
          disabled={state === "LOADING"}
          aria-label={label}
        >
          {state === "LOADING" ? <span className="loading-dot" aria-hidden="true" />
            : state === "PLAYING" ? <PauseIcon className="size-4" />
              : state === "ENDED" ? <ReplayIcon className="size-4" />
                : state === "PAUSED" ? <PlayIcon className="size-4" />
                  : <SpeakerIcon className="size-4" />}
          <span>{label}</span>
        </button>
        <button
          type="button"
          className="admin-btn-secondary h-[36px] px-2.5 text-[11px] font-mono font-bold uppercase rounded-[4px]"
          onClick={() => setPlaybackRate((r) => (r === 1 ? 0.85 : 1))}
          aria-label={playbackRate === 1 ? "Switch to slower audio speed" : "Switch to normal audio speed"}
        >
          {playbackRate === 0.85 ? "0.85x Slower" : "1.0x Normal"}
        </button>
      </div>
      {error && (
        <p className="mt-2 flex items-start gap-2 text-xs font-mono text-red-500" role="alert">
          <WarningIcon className="mt-0.5 size-3.5 shrink-0" /> <span>{error}</span>
        </p>
      )}
    </div>
  );
}
