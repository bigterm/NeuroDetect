import { createRequestId } from "@/lib/request-id";
import {
  ContractError,
  parseApiError,
  parseConversationResponse,
  parseConversationSummary,
  parseMessagePage,
  parseProgress,
  parseTranscriptionResponse,
} from "@/lib/api/conversation-contracts";
import type {
  ConversationProgress,
  ConversationResponse,
  ConversationSummary,
  MessagePage,
  MessageRequest,
  StartConversationRequest,
  SupportedLanguage,
  TranscriptionResponse,
  UpdatePreferencesRequest,
} from "@/types/conversation";

const API_BASE = "/api/conversations";
const REQUEST_TIMEOUT_MS = 70_000;
const TRANSCRIPTION_TIMEOUT_MS = 130_000;
const SYNTHESIS_TIMEOUT_MS = 35_000;

export interface QuestionAudioResponse {
  blob: Blob;
  model: string | null;
  language: string | null;
  durationSeconds: number | null;
  inferenceSeconds: number | null;
  cache: "HIT" | "MISS" | null;
}

export class ConversationApiError extends Error {
  readonly code: string;
  readonly status: number;
  readonly correlationId: string | null;
  readonly retryable: boolean;

  constructor(
    code: string,
    message: string,
    status: number,
    correlationId: string | null = null,
    retryable = false,
  ) {
    super(message);
    this.name = "ConversationApiError";
    this.code = code;
    this.status = status;
    this.correlationId = correlationId;
    this.retryable = retryable;
  }
}

async function readJson(response: Response): Promise<unknown> {
  const text = await response.text();
  if (!text.trim()) return null;
  try {
    return JSON.parse(text) as unknown;
  } catch {
    throw new ConversationApiError(
      "MALFORMED_RESPONSE",
      "The conversation service returned unreadable data.",
      502,
    );
  }
}

async function request<T>(
  path: string,
  init: RequestInit,
  parse: (value: unknown) => T,
  timeoutMs = REQUEST_TIMEOUT_MS,
): Promise<T> {
  const controller = new AbortController();
  const timeout = window.setTimeout(() => controller.abort(), timeoutMs);
  const headers = new Headers(init.headers);
  headers.set("Accept", "application/json");
  headers.set("X-Correlation-ID", createRequestId("web"));
  if (!(init.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  try {
    const response = await fetch(`${API_BASE}${path}`, {
      ...init,
      cache: "no-store",
      credentials: "same-origin",
      headers,
      signal: controller.signal,
    });
    const payload = await readJson(response);

    if (!response.ok) {
      const apiError = parseApiError(payload);
      throw new ConversationApiError(
        apiError?.code ?? "REQUEST_FAILED",
        apiError?.message ?? "The request could not be completed.",
        response.status,
        apiError?.correlationId ?? response.headers.get("X-Correlation-ID"),
        response.status >= 500 || response.status === 429,
      );
    }

    try {
      return parse(payload);
    } catch (error) {
      if (error instanceof ContractError) {
        throw new ConversationApiError(
          "MALFORMED_RESPONSE",
          "The conversation service returned incomplete data.",
          502,
        );
      }
      throw error;
    }
  } catch (error) {
    if (error instanceof ConversationApiError) throw error;
    if (error instanceof DOMException && error.name === "AbortError") {
      throw new ConversationApiError(
        "REQUEST_TIMEOUT",
        "The request took longer than expected. Its final state is not yet known.",
        504,
        null,
        true,
      );
    }
    throw new ConversationApiError(
      "NETWORK_ERROR",
      "The conversation service could not be reached.",
      503,
      null,
      true,
    );
  } finally {
    window.clearTimeout(timeout);
  }
}

function jsonPost(body: unknown): RequestInit {
  return { method: "POST", body: JSON.stringify(body) };
}

export const conversationApi = {
  start(body: StartConversationRequest): Promise<ConversationResponse> {
    return request("", jsonPost(body), parseConversationResponse);
  },

  get(conversationId: string): Promise<ConversationSummary> {
    return request(`/${encodeURIComponent(conversationId)}`, { method: "GET" }, parseConversationSummary);
  },

  current(conversationId: string): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/current`,
      { method: "GET" },
      parseConversationResponse,
    );
  },

  updatePreferences(
    conversationId: string,
    body: UpdatePreferencesRequest,
  ): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/preferences`,
      { method: "PATCH", body: JSON.stringify(body) },
      parseConversationResponse,
    );
  },

  messages(conversationId: string, page = 0, size = 50): Promise<MessagePage> {
    const query = new URLSearchParams({ page: String(page), size: String(size) });
    return request(
      `/${encodeURIComponent(conversationId)}/messages?${query.toString()}`,
      { method: "GET" },
      parseMessagePage,
    );
  },

  progress(conversationId: string): Promise<ConversationProgress> {
    return request(
      `/${encodeURIComponent(conversationId)}/progress`,
      { method: "GET" },
      parseProgress,
    );
  },

  sendMessage(conversationId: string, body: MessageRequest): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/messages`,
      jsonPost(body),
      parseConversationResponse,
    );
  },

  transcribe(
    conversationId: string,
    audio: Blob,
    filename: string,
    languageHint: SupportedLanguage | "auto",
    clientRequestId: string,
  ): Promise<TranscriptionResponse> {
    const form = new FormData();
    form.append("audio", audio, filename);
    form.append("languageHint", languageHint);
    form.append("clientRequestId", clientRequestId);
    return request(
      `/${encodeURIComponent(conversationId)}/transcriptions`,
      { method: "POST", body: form },
      parseTranscriptionResponse,
      TRANSCRIPTION_TIMEOUT_MS,
    );
  },

  async questionAudio(
    conversationId: string,
    questionId: string,
    questionnaireVersion: number,
    language: string,
  ): Promise<QuestionAudioResponse> {
    const controller = new AbortController();
    const timeout = window.setTimeout(() => controller.abort(), SYNTHESIS_TIMEOUT_MS);
    const query = new URLSearchParams({ questionnaireVersion: String(questionnaireVersion), language });
    try {
      const response = await fetch(
        `${API_BASE}/${encodeURIComponent(conversationId)}/questions/${encodeURIComponent(questionId)}/audio?${query}`,
        {
          method: "GET",
          cache: "no-store",
          credentials: "same-origin",
          headers: {
            Accept: "audio/wav, application/json;q=0.9",
            "X-Correlation-ID": createRequestId("web-tts"),
          },
          signal: controller.signal,
        },
      );
      if (!response.ok) {
        const payload = await readJson(response);
        const apiError = parseApiError(payload);
        throw new ConversationApiError(
          apiError?.code ?? "TTS_SYNTHESIS_FAILED",
          apiError?.message ?? "Question audio could not be generated.",
          response.status,
          apiError?.correlationId ?? response.headers.get("X-Correlation-ID"),
          response.status >= 500 || response.status === 429,
        );
      }
      if (response.headers.get("Content-Type")?.split(";", 1)[0] !== "audio/wav") {
        throw new ConversationApiError("INVALID_TTS_RESPONSE", "The question audio response was invalid.", 502);
      }
      const numericHeader = (name: string) => {
        const value = response.headers.get(name);
        if (value === null) return null;
        const parsed = Number(value);
        return Number.isFinite(parsed) ? parsed : null;
      };
      return {
        blob: await response.blob(),
        model: response.headers.get("X-TTS-Model"),
        language: response.headers.get("X-TTS-Language"),
        durationSeconds: numericHeader("X-TTS-Duration-Seconds"),
        inferenceSeconds: numericHeader("X-TTS-Inference-Seconds"),
        cache: response.headers.get("X-TTS-Cache") as "HIT" | "MISS" | null,
      };
    } catch (error) {
      if (error instanceof ConversationApiError) throw error;
      if (error instanceof DOMException && error.name === "AbortError") {
        throw new ConversationApiError("TTS_TIMEOUT", "Question audio generation timed out.", 504);
      }
      throw new ConversationApiError(
        "TTS_SERVICE_UNAVAILABLE",
        "Question audio is unavailable. You can continue reading and answering.",
        503,
      );
    } finally {
      window.clearTimeout(timeout);
    }
  },

  pause(conversationId: string, clientRequestId: string): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/pause`,
      jsonPost({ clientRequestId }),
      parseConversationResponse,
    );
  },

  resume(conversationId: string, clientRequestId: string): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/resume`,
      jsonPost({ clientRequestId }),
      parseConversationResponse,
    );
  },

  confirm(
    conversationId: string,
    clientRequestId: string,
    candidateId: string,
  ): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/confirm`,
      jsonPost({ clientRequestId, candidateId }),
      parseConversationResponse,
    );
  },

  reject(
    conversationId: string,
    clientRequestId: string,
    candidateId: string,
  ): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/reject`,
      jsonPost({ clientRequestId, candidateId }),
      parseConversationResponse,
    );
  },

  submit(conversationId: string, clientRequestId: string): Promise<ConversationResponse> {
    return request(
      `/${encodeURIComponent(conversationId)}/submit`,
      jsonPost({ clientRequestId }),
      parseConversationResponse,
    );
  },

  async deleteConversation(conversationId: string): Promise<void> {
    const controller = new AbortController();
    const timeout = window.setTimeout(() => controller.abort(), 15_000);
    try {
      const response = await fetch(`${API_BASE}/${encodeURIComponent(conversationId)}`, {
        method: "DELETE",
        credentials: "same-origin",
        headers: {
          Accept: "application/json",
          "X-Correlation-ID": createRequestId("delete-conv"),
        },
        signal: controller.signal,
      });
      if (!response.ok && response.status !== 404) {
        throw new ConversationApiError("DELETE_FAILED", "Failed to delete conversation", response.status, null);
      }
    } finally {
      window.clearTimeout(timeout);
    }
  },
};
