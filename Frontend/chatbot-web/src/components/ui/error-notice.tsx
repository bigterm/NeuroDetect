import { ConversationApiError } from "@/lib/api/conversation-client";
import { RefreshIcon, WarningIcon } from "@/components/ui/icons";

export interface FriendlyError {
  code: string;
  title: string;
  description: string;
  correlationId: string | null;
}

const errorCopy: Record<string, { title: string; description: string }> = {
  CONVERSATION_SERVICE_UNAVAILABLE: {
    title: "The conversation service is unavailable",
    description: "Your place has not been cleared. Check that the local services are running, then try again.",
  },
  CONVERSATION_SERVICE_TIMEOUT: {
    title: "This is taking longer than expected",
    description: "The result may still be processing. Retry uses the same request reference so it will not intentionally create a duplicate.",
  },
  REQUEST_TIMEOUT: {
    title: "This is taking longer than expected",
    description: "The result may still be processing. Retry uses the same request reference so it will not intentionally create a duplicate.",
  },
  NETWORK_ERROR: {
    title: "We could not reach the local service",
    description: "Check the backend connection and try again. Your confirmed answers remain with the backend.",
  },
  ASSESSMENT_SERVICE_UNAVAILABLE: {
    title: "Assessment Service is unavailable",
    description: "The questionnaire cannot advance right now. Please try the same request again shortly.",
  },
  QUESTION_BANK_UNAVAILABLE: {
    title: "Question content is temporarily unavailable",
    description: "No answer was guessed or recorded. Try again once Question Bank Service is available.",
  },
  CONVERSATION_STORAGE_UNAVAILABLE: {
    title: "Conversation storage is unavailable",
    description: "We could not safely confirm this change. Please try again when the database is available.",
  },
  INCORRECT_QUESTION: {
    title: "The question has changed",
    description: "Refresh the current question before answering so stale information is not submitted.",
  },
  INCORRECT_QUESTION_VERSION: {
    title: "The question version has changed",
    description: "Refresh the current question before answering. The previous selection was not submitted.",
  },
  CONCURRENT_MODIFICATION: {
    title: "This conversation changed elsewhere",
    description: "Reload the authoritative state before continuing.",
  },
  INVALID_ANSWER: {
    title: "That answer is not available",
    description: "Choose one of the response options shown for the current question.",
  },
  TRANSLATION_UNAVAILABLE: {
    title: "Reviewed translation is not available yet",
    description: "Hindi and Hinglish questionnaire content is not approved in this development build. Continue in English without creating a second assessment.",
  },
  START_RECONCILIATION_REQUIRED: {
    title: "The start result is uncertain",
    description: "Assessment creation may have completed. The service has stopped automatic retries to avoid creating a duplicate.",
  },
  DUPLICATE_REQUEST_CONFLICT: {
    title: "This request reference was already used differently",
    description: "Reload the conversation before trying a new action.",
  },
  CONVERSATION_NOT_FOUND: {
    title: "Conversation not found",
    description: "Check the conversation reference. This prototype does not use possession of an ID as production authentication.",
  },
  MALFORMED_RESPONSE: {
    title: "The service returned incomplete data",
    description: "The interface will not guess missing questionnaire content. Please retry after checking the backend.",
  },
};

export function toFriendlyError(error: unknown): FriendlyError {
  if (error instanceof ConversationApiError) {
    const known = errorCopy[error.code];
    return {
      code: error.code,
      title: known?.title ?? "The request could not be completed",
      description: known?.description ?? error.message,
      correlationId: error.correlationId,
    };
  }
  return {
    code: "UNEXPECTED_ERROR",
    title: "Something went wrong",
    description: "The request could not be completed. No unconfirmed answer has been treated as saved.",
    correlationId: null,
  };
}

interface ErrorNoticeProps {
  error: FriendlyError;
  onRetry?: () => void;
  retryLabel?: string;
  compact?: boolean;
}

export function ErrorNotice({ error, onRetry, retryLabel = "Try again", compact = false }: ErrorNoticeProps) {
  return (
    <section
      className={`rounded-2xl border border-[#e8b4a4] bg-[#fff7f3] ${compact ? "p-4" : "p-5 sm:p-6"}`}
      role="alert"
      aria-labelledby="error-title"
    >
      <div className="flex items-start gap-3.5">
        <span className="grid size-9 shrink-0 place-items-center rounded-full bg-[#f7ded4] text-[#8a3e2b]">
          <WarningIcon className="size-5" />
        </span>
        <div className="min-w-0 flex-1">
          <h2 id="error-title" className="font-semibold text-[#6c2f20]">{error.title}</h2>
          <p className="mt-1 text-[0.95rem] leading-6 text-[#744538]">{error.description}</p>
          {error.correlationId && (
            <p className="mt-2 break-all text-xs text-[#8f6256]">
              Support reference: {error.correlationId}
            </p>
          )}
          {onRetry && (
            <button type="button" className="button-secondary mt-4" onClick={onRetry}>
              <RefreshIcon className="size-4" />
              {retryLabel}
            </button>
          )}
        </div>
      </div>
    </section>
  );
}
