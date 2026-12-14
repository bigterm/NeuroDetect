import { CheckIcon, ClockIcon } from "@/components/ui/icons";
import type { ConversationProgress } from "@/types/conversation";

function titleCase(value: string): string {
  return value
    .toLowerCase()
    .split("_")
    .map((part) => part.charAt(0).toUpperCase() + part.slice(1))
    .join(" ");
}

interface ProgressPanelProps {
  progress: ConversationProgress;
  conversationId: string;
}

export function ProgressPanel({ progress, conversationId }: ProgressPanelProps) {
  const applicableQuestionCount = progress.domains.reduce(
    (total, domain) => total + domain.applicableQuestionCount,
    0,
  );
  const isLargeAdaptivePool = applicableQuestionCount > 40;
  const displayTargetCount = isLargeAdaptivePool
    ? Math.max(15, Math.min(25, progress.activeResponseCount + 4))
    : applicableQuestionCount;
  const completionPercent = displayTargetCount > 0
    ? Math.min(100, Math.round((progress.activeResponseCount / displayTargetCount) * 100))
    : 0;

  return (
    <aside className="space-y-4" aria-label="Assessment progress">
      {/* Stage & Telemetry Card */}
      <section className="admin-card rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 shadow-sm space-y-4">
        <div className="flex items-start justify-between gap-3 border-b border-[var(--admin-border-subtle)] pb-3">
          <div>
            <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">Current stage</p>
            <h2 className="mt-1 text-base font-bold tracking-tight text-[var(--admin-text-primary)] uppercase">
              {titleCase(progress.assessmentStatus)}
            </h2>
          </div>
          <span className="w-8 h-8 rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-primary)] shrink-0">
            {progress.assessmentStatus === "SUBMITTED" ? <CheckIcon className="size-4 text-emerald-500" /> : <ClockIcon className="size-4 text-amber-500" />}
          </span>
        </div>

        {/* 2-column counters matching test DOM contract */}
        <div className="grid grid-cols-2 gap-3">
          <div className="rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] p-3">
            <p className="text-xl font-bold font-mono text-[var(--admin-text-primary)]">{progress.presentedQuestionCount}</p>
            <p className="mt-1 text-[11px] font-mono uppercase text-[var(--admin-text-muted)] leading-tight">Questions presented</p>
          </div>
          <div className="rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] p-3">
            <p className="text-xl font-bold font-mono text-[var(--admin-text-primary)]">{progress.activeResponseCount}</p>
            <p className="mt-1 text-[11px] font-mono uppercase text-[var(--admin-text-muted)] leading-tight">Confirmed responses</p>
          </div>
        </div>

        {applicableQuestionCount > 0 && (
          <div className="space-y-2" aria-label={`${progress.activeResponseCount} of ${displayTargetCount} questions answered`}>
            <div className="flex items-center justify-between text-[11px] font-mono text-[var(--admin-text-muted)]">
              <span>{isLargeAdaptivePool ? "Adaptive progress" : "Answered"}</span>
              <span>
                {isLargeAdaptivePool
                  ? `${progress.activeResponseCount} / ~${displayTargetCount}`
                  : `${progress.activeResponseCount}/${applicableQuestionCount}`}
              </span>
            </div>
            <div className="h-2 overflow-hidden rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)]">
              <div
                className="h-full bg-[var(--admin-action-bg)] transition-[width]"
                style={{ width: `${completionPercent}%` }}
              />
            </div>
          </div>
        )}

        <p className="text-[11px] font-mono text-[var(--admin-text-muted)] leading-relaxed">
          Progress is based on confirmed answers in the selected published questionnaire.
        </p>
      </section>

      {/* Domain Coverage Card */}
      {progress.domains.length > 0 && (
        <section className="admin-card rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 shadow-sm">
          <div className="border-b border-[var(--admin-border-subtle)] pb-2 mb-3">
            <h2 className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
              Questionnaire coverage
            </h2>
          </div>
          <ul className="space-y-2.5">
            {progress.domains.map((domain) => (
              <li key={domain.domain} className="flex items-center justify-between gap-3 border-b border-[var(--admin-border-subtle)] pb-2 last:border-0 last:pb-0 text-xs">
                <div>
                  <p className="font-semibold text-[var(--admin-text-primary)]">{titleCase(domain.domain)}</p>
                  <p className="text-[10px] font-mono text-[var(--admin-text-muted)] uppercase">{titleCase(domain.status)}</p>
                </div>
                <span className="shrink-0 font-mono text-xs font-bold px-2 py-0.5 rounded-[3px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] text-[var(--admin-text-primary)]">
                  {isLargeAdaptivePool
                    ? `${domain.resolvedQuestionCount} answered`
                    : `${domain.resolvedQuestionCount}/${domain.applicableQuestionCount}`}
                </span>
              </li>
            ))}
          </ul>
        </section>
      )}

      {/* Audit Reference Card */}
      <section className="rounded-[4px] border border-dashed border-[var(--admin-border-strong)] bg-[var(--admin-surface)] px-4 py-3 text-xs space-y-1">
        <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">Conversation reference</p>
        <p className="break-all font-mono text-xs text-[var(--admin-text-primary)] select-all">{conversationId}</p>
      </section>
    </aside>
  );
}
