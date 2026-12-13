import { CheckIcon, SparkIcon } from "@/components/ui/icons";
import type { CandidateAnswer } from "@/types/conversation";

interface CandidateConfirmationProps {
  candidate: CandidateAnswer;
  busy: boolean;
  onConfirm: () => void;
  onChange: () => void;
}

export function CandidateConfirmation({ candidate, busy, onConfirm, onChange }: CandidateConfirmationProps) {
  const rawLabel = candidate.proposedOptionLabel ?? candidate.proposedOptionCode;
  const label = rawLabel.replace(/\s*\((?:synthetic\s+fixture|परीक्षण|test)\)/gi, "").trim();
  return (
    <section className="mt-4 rounded-[4px] border border-[var(--admin-border-strong)] bg-[var(--admin-surface-subtle)] p-4 sm:p-5 shadow-sm" aria-labelledby="candidate-title">
      <div className="flex items-start gap-3">
        <span className="w-9 h-9 rounded-[4px] bg-[var(--admin-surface)] border border-[var(--admin-border)] flex items-center justify-center shrink-0 text-[var(--admin-text-primary)]">
          <SparkIcon className="size-4.5" />
        </span>
        <div>
          <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">Local AI Suggestion</p>
          <h3 id="candidate-title" className="mt-0.5 text-sm sm:text-base font-bold text-[var(--admin-text-primary)]">
            I understood your answer as “{label}”.
          </h3>
          <p className="mt-1 text-xs text-[var(--admin-text-secondary)] leading-relaxed">
            Is that correct? The option has not been sent to Assessment Service yet.
          </p>
        </div>
      </div>
      <div className="mt-4 flex flex-col gap-2.5 sm:flex-row">
        <button
          type="button"
          className="admin-btn-primary h-[38px] px-5 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2 shadow-sm"
          onClick={onConfirm}
          disabled={busy}
        >
          {busy ? <span className="loading-dot" aria-hidden="true" /> : <CheckIcon className="size-4" />}
          {busy ? "Confirming…" : `Confirm “${label}”`}
        </button>
        <button
          type="button"
          className="admin-btn-secondary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] inline-flex items-center shadow-sm"
          onClick={onChange}
          disabled={busy}
        >
          Change answer
        </button>
      </div>
    </section>
  );
}
