import Link from "next/link";
import { BrandMark } from "@/components/ui/brand-mark";
import { PauseIcon, PlayIcon } from "@/components/ui/icons";
import { ThemeToggle } from "@/components/auth/ThemeToggle";
import { AdminSelect, type SelectOption } from "@/components/admin/AdminSelect";
import type { InteractionMode, SupportedLanguage } from "@/types/conversation";

const LANGUAGE_OPTIONS: SelectOption<SupportedLanguage>[] = [
  { value: "en", label: "English (US)" },
  { value: "hi", label: "Hindi (हिन्दी)" },
  { value: "hi-Latn", label: "Hinglish / Roman Hindi" },
];

const MODE_OPTIONS: SelectOption<InteractionMode>[] = [
  { value: "TEXT_ONLY", label: "Text Only" },
  { value: "TEXT_AND_AUDIO", label: "Text + Audio" },
  { value: "AUDIO_ONLY", label: "Audio Only" },
];

interface ChatHeaderProps {
  language: string;
  interactionMode?: InteractionMode;
  stage: string;
  canPause: boolean;
  canResume: boolean;
  busy: boolean;
  onPause: () => void;
  onResume: () => void;
  onLanguageRequest: (language: SupportedLanguage) => void;
  onModeChange?: (mode: InteractionMode) => void;
}

export function ChatHeader({
  language,
  interactionMode = "TEXT_AND_AUDIO",
  stage,
  canPause,
  canResume,
  busy,
  onPause,
  onResume,
  onLanguageRequest,
  onModeChange,
}: ChatHeaderProps) {
  return (
    <header className="sticky top-0 z-30 h-[80px] border-b border-[var(--admin-border)] bg-[var(--admin-surface)] transition-colors">
      <div className="mx-auto flex h-full max-w-[1360px] items-center justify-between gap-3 px-4 sm:px-6">
        {/* Brand & Eyebrow */}
        <div className="flex items-center gap-3">
          <Link
            href="/parent/dashboard"
            className="flex items-center gap-2.5 group focus-visible:outline-offset-4"
            aria-label="NeuroAI Caregiver Dashboard"
          >
            <div className="w-8 h-8 rounded-[4px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] font-black text-sm flex items-center justify-center transition-transform group-hover:scale-105">
              AI
            </div>
            <div className="flex flex-col">
              <span className="font-extrabold text-sm tracking-wider text-[var(--admin-text-primary)] uppercase leading-none">
                NEUROAI
              </span>
              <span className="text-[10px] font-mono text-[var(--admin-text-muted)] tracking-wider uppercase mt-0.5">
                CLINICAL INTAKE // SCREENING
              </span>
            </div>
          </Link>
        </div>

        {/* Center: Stage telemetry badge */}
        <div className="hidden md:flex items-center gap-2">
          <div className="px-3 py-1 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] flex items-center gap-2 text-xs font-mono">
            <span className="w-1.5 h-1.5 rounded-full bg-emerald-500 animate-pulse" />
            <span className="text-[var(--admin-text-muted)] uppercase">STAGE:</span>
            <span className="font-bold text-[var(--admin-text-primary)] uppercase tracking-wide">
              {stage}
            </span>
          </div>
        </div>

        {/* Actions & Controls */}
        <div className="flex items-center gap-2 sm:gap-2.5">
          <Link
            href="/parent/dashboard"
            className="admin-btn-secondary h-[36px] px-3 text-xs uppercase font-bold rounded-[4px] inline-flex items-center gap-1 shadow-sm"
          >
            <span>← DASHBOARD</span>
          </Link>

          <div className="w-[145px] sm:w-[155px]">
            <AdminSelect<SupportedLanguage>
              value={(language === "en" ? "en" : language) as SupportedLanguage}
              onChange={(val) => onLanguageRequest(val)}
              options={LANGUAGE_OPTIONS}
              size="sm"
              align="right"
              aria-label="Questionnaire language"
            />
          </div>

          {onModeChange && (
            <div className="hidden sm:block w-[135px]">
              <AdminSelect<InteractionMode>
                value={interactionMode}
                onChange={(val) => onModeChange(val)}
                options={MODE_OPTIONS}
                size="sm"
                align="right"
                aria-label="Interaction mode"
              />
            </div>
          )}

          {canPause && (
            <button
              type="button"
              className="admin-btn-secondary h-[36px] px-3 text-xs uppercase font-bold rounded-[4px] inline-flex items-center gap-1.5"
              aria-label="Pause assessment"
              title="Pause assessment"
              disabled={busy}
              onClick={onPause}
            >
              <PauseIcon className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">Pause</span>
            </button>
          )}

          {canResume && (
            <button
              type="button"
              className="admin-btn-primary h-[36px] px-3 text-xs uppercase font-bold rounded-[4px] inline-flex items-center gap-1.5"
              aria-label="Resume from header"
              title="Resume assessment"
              disabled={busy}
              onClick={onResume}
            >
              <PlayIcon className="w-3.5 h-3.5" />
              <span className="hidden sm:inline">Resume</span>
            </button>
          )}

          <div className="w-[1px] h-5 bg-[var(--admin-border)] mx-1" />

          <ThemeToggle className="w-9 h-9 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] flex items-center justify-center text-[var(--admin-text-secondary)] hover:bg-[var(--admin-surface-hover)] transition-colors cursor-pointer" />
        </div>
      </div>
    </header>
  );
}
