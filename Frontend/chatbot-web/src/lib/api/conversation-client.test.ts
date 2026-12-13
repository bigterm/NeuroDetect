import { afterEach, describe, expect, it, vi } from "vitest";
import { conversationApi, ConversationApiError } from "@/lib/api/conversation-client";

const conversationId = "11111111-1111-4111-8111-111111111111";
const assessmentId = "22222222-2222-4222-8222-222222222222";

function responsePayload(overrides: Record<string, unknown> = {}) {
  return {
    conversationId,
    assessmentId,
    conversationStatus: "ACTIVE",
    assessmentStatus: "INTAKE_IN_PROGRESS",
    language: "en",
    nextAction: "AWAIT_USER_INPUT",
    message: {
      id: "33333333-3333-4333-8333-333333333333",
      sequenceNumber: 1,
      role: "ASSISTANT",
      type: "INTAKE_QUESTION",
      text: "Please enter the child's age in months.",
      language: "en",
      questionId: null,
      questionnaireCode: null,
      questionnaireVersion: null,
      createdAt: "2026-11-19T08:00:00Z",
    },
    question: null,
    candidateAnswer: null,
    assessmentVersion: 1,
    submissionReference: null,
    developmentOnly: true,
    ...overrides,
  };
}

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe("conversationApi", () => {
  it("creates a conversation with the exact stable client request ID", async () => {
    const fetchMock = vi.spyOn(globalThis, "fetch").mockResolvedValue(jsonResponse(responsePayload(), 201));

    const result = await conversationApi.start({ language: "en", clientRequestId: "start-stable-001" });

    expect(result.conversationId).toBe(conversationId);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe("/api/conversations");
    expect(init?.method).toBe("POST");
    expect(JSON.parse(String(init?.body))).toEqual({
      language: "en",
      clientRequestId: "start-stable-001",
    });
  });

  it("uses the backend pagination contract for message history", async () => {
    const fetchMock = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse({
        page: 2,
        size: 50,
        totalElements: 101,
        totalPages: 3,
        messages: [responsePayload().message],
      }),
    );

    const page = await conversationApi.messages(conversationId, 2, 50);

    expect(page.page).toBe(2);
    expect(page.messages[0].sequenceNumber).toBe(1);
    expect(fetchMock.mock.calls[0][0]).toBe(
      `/api/conversations/${conversationId}/messages?page=2&size=50`,
    );
  });

  it("parses candidate answers without treating them as confirmed", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse(
        responsePayload({
          assessmentStatus: "IN_PROGRESS",
          nextAction: "AWAIT_USER_CONFIRMATION",
          candidateAnswer: {
            candidateId: "44444444-4444-4444-8444-444444444444",
            questionId: "DEV-COMMON-001",
            questionnaireCode: "DEV_COMMON_FIXTURE",
            questionnaireVersion: 1,
            proposedOptionCode: "YES",
            proposedOptionLabel: "Yes",
            detectedLanguage: "en",
            status: "PENDING_CONFIRMATION",
            createdAt: "2026-11-19T08:01:00Z",
          },
        }),
      ),
    );

    const result = await conversationApi.current(conversationId);
    expect(result.nextAction).toBe("AWAIT_USER_CONFIRMATION");
    expect(result.candidateAnswer?.status).toBe("PENDING_CONFIRMATION");
  });

  it("maps structured backend errors and preserves the correlation reference", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse(
        {
          code: "TRANSLATION_UNAVAILABLE",
          message: "Reviewed questionnaire content is currently available only in English.",
          path: "/api/v1/conversations",
          correlationId: "corr-123",
          timestamp: "2026-11-19T08:00:00Z",
        },
        409,
      ),
    );

    await expect(conversationApi.start({ language: "hi", clientRequestId: "lang-001" })).rejects.toMatchObject({
      code: "TRANSLATION_UNAVAILABLE",
      status: 409,
      correlationId: "corr-123",
    } satisfies Partial<ConversationApiError>);
  });

  it("rejects malformed success data instead of guessing missing fields", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(jsonResponse({ conversationId }));

    await expect(conversationApi.current(conversationId)).rejects.toMatchObject({
      code: "MALFORMED_RESPONSE",
      status: 502,
    } satisfies Partial<ConversationApiError>);
  });

  it("uploads browser audio as multipart without overriding its boundary", async () => {
    const fetchMock = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse({
        conversationId,
        transcriptionRequestId: "voice-stable-001",
        status: "TRANSCRIBED",
        transcript: {
          text: "My child sometimes loses focus.",
          detectedLanguage: "en",
          editable: true,
        },
        requestedLanguage: "auto",
        model: "faster-whisper-small",
        durationSeconds: 2.1,
        inferenceSeconds: 1.2,
        processingSeconds: 1.4,
        requiresUserConfirmation: true,
        warnings: [],
      }),
    );

    const recording = new Blob(["synthetic-audio"], { type: "audio/webm;codecs=opus" });
    const result = await conversationApi.transcribe(
      conversationId,
      recording,
      "recording.webm",
      "auto",
      "voice-stable-001",
    );

    const [url, init] = fetchMock.mock.calls[0];
    const headers = new Headers(init?.headers);
    expect(url).toBe(`/api/conversations/${conversationId}/transcriptions`);
    expect(init?.body).toBeInstanceOf(FormData);
    expect(headers.has("Content-Type")).toBe(false);
    expect(result.transcript.editable).toBe(true);
    expect(result.requiresUserConfirmation).toBe(true);
  });

  it("downloads question audio as a binary WAV with synthesis metadata", async () => {
    const wav = new Blob(["RIFF-synthetic-question"], { type: "audio/wav" });
    const fetchMock = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      new Response(wav, {
        status: 200,
        headers: {
          "Content-Type": "audio/wav",
          "X-TTS-Model": "en_US-kristin-medium",
          "X-TTS-Language": "en",
          "X-TTS-Duration-Seconds": "1.25",
          "X-TTS-Inference-Seconds": "0.2",
          "X-TTS-Cache": "MISS",
        },
      }),
    );

    const result = await conversationApi.questionAudio(conversationId, "DEV-COMMON-001", 1, "en");

    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe(
      `/api/conversations/${conversationId}/questions/DEV-COMMON-001/audio?questionnaireVersion=1&language=en`,
    );
    expect(new Headers(init?.headers).get("Accept")).toBe("audio/wav, application/json;q=0.9");
    expect(result.blob.type).toBe("audio/wav");
    expect(result).toMatchObject({
      model: "en_US-kristin-medium",
      language: "en",
      durationSeconds: 1.25,
      inferenceSeconds: 0.2,
      cache: "MISS",
    });
  });

  it("preserves a safe TTS outage error while leaving other API actions available", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      jsonResponse(
        {
          code: "TTS_SERVICE_UNAVAILABLE",
          message: "Question audio is temporarily unavailable. You can continue reading and answering.",
          correlationId: "tts-corr-001",
        },
        503,
      ),
    );

    await expect(
      conversationApi.questionAudio(conversationId, "DEV-COMMON-001", 1, "en"),
    ).rejects.toMatchObject({
      code: "TTS_SERVICE_UNAVAILABLE",
      status: 503,
      correlationId: "tts-corr-001",
    } satisfies Partial<ConversationApiError>);
  });
});
