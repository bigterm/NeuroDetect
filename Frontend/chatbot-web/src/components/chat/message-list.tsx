import { memo, useEffect, useRef } from "react";
import type { ChatMessage } from "@/types/conversation";

const typeLabels: Partial<Record<ChatMessage["type"], string>> = {
  CLARIFICATION: "Clarification",
  CANDIDATE_PROPOSAL: "Needs your confirmation",
  SYSTEM_NOTICE: "Important",
  COMPLETION_NOTICE: "Assessment update",
};

function readableTime(value: string | null): string | null {
  if (!value) return null;
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return null;
  return new Intl.DateTimeFormat(undefined, { hour: "numeric", minute: "2-digit" }).format(parsed);
}

function cleanMessageText(text: string): string {
  if (
    text.includes("ATTENTION_CONCENTRATION") &&
    (text.toLowerCase().includes("select one or more") || text.toLowerCase().includes("presenting concerns") || text.toLowerCase().includes("presenting concern"))
  ) {
    return "Please select one or more areas of developmental concern (e.g. social communication, attention, speech).";
  }
  return text
    .replace(/^SYNTHETIC\s+DEVELOPMENT\s+FIXTURE\s+ONLY:\s*/i, "")
    .replace(/^TEST\s+ITEM\s*\([^)]*\):\s*/i, "")
    .replace(/^परीक्षण\s+आइटम\s*\([^)]*\):\s*/i, "")
    .replace(/\s*\((?:synthetic\s+fixture|परीक्षण|test)\)/gi, "")
    .trim();
}

interface MessageListProps {
  messages: ChatMessage[];
  hasEarlier: boolean;
  loadingEarlier: boolean;
  onLoadEarlier: () => void;
}

export const MessageList = memo(function MessageList({
  messages,
  hasEarlier,
  loadingEarlier,
  onLoadEarlier,
}: MessageListProps) {
  const endRef = useRef<HTMLDivElement>(null);
  const latestSequence = messages.at(-1)?.sequenceNumber ?? 0;

  useEffect(() => {
    endRef.current?.scrollIntoView({ block: "end", behavior: "auto" });
  }, [latestSequence]);

  return (
    <section className="chat-history max-h-[480px] min-h-[220px] overflow-y-auto p-4 sm:p-5 bg-[var(--admin-surface-subtle)] space-y-4" aria-label="Conversation history">
      {hasEarlier && (
        <div className="mb-4 flex justify-center">
          <button
            type="button"
            className="admin-btn-secondary h-[32px] px-3 text-xs font-bold uppercase rounded-[4px]"
            onClick={onLoadEarlier}
            disabled={loadingEarlier}
          >
            {loadingEarlier ? "Loading earlier messages…" : "Load earlier messages"}
          </button>
        </div>
      )}
      <ol className="space-y-4">
        {messages.map((message) => {
          const isUser = message.role === "USER";
          const label = typeLabels[message.type];
          const time = readableTime(message.createdAt);
          return (
            <li
              key={message.id ?? `${message.sequenceNumber}-${message.type}`}
              className={`flex items-end gap-2.5 ${isUser ? "justify-end" : "justify-start"}`}
            >
              {!isUser && (
                <div className="w-6 h-6 rounded-[3px] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] font-mono font-bold text-[9px] flex items-center justify-center shrink-0 mb-1">
                  AI
                </div>
              )}
              <article
                className={`max-w-[90%] sm:max-w-[80%] rounded-[4px] p-3.5 text-xs sm:text-sm leading-relaxed ${
                  isUser
                    ? "bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] shadow-sm"
                    : message.type === "CLARIFICATION" || message.type === "CANDIDATE_PROPOSAL"
                      ? "border border-amber-500/40 bg-[var(--admin-surface)] text-[var(--admin-text-primary)] shadow-sm"
                      : "border border-[var(--admin-border)] bg-[var(--admin-surface)] text-[var(--admin-text-primary)] shadow-sm"
                }`}
                lang={message.language}
              >
                {label && (
                  <p className={`mb-1 text-[10px] font-mono font-bold uppercase tracking-wider ${
                    isUser ? "text-[var(--admin-text-muted)]" : "text-amber-500"
                  }`}>
                    {label}
                  </p>
                )}
                <p className="whitespace-pre-wrap">{cleanMessageText(message.text)}</p>
                {time && (
                  <time
                    className={`mt-1.5 block text-right font-mono text-[10px] ${
                      isUser ? "opacity-70" : "text-[var(--admin-text-muted)]"
                    }`}
                    dateTime={message.createdAt ?? undefined}
                  >
                    {time}
                  </time>
                )}
              </article>
            </li>
          );
        })}
      </ol>
      <div ref={endRef} />
    </section>
  );
});
