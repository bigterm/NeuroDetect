import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { VoiceRecorder } from "@/components/chat/voice-recorder";

const mocks = vi.hoisted(() => ({
  transcribe: vi.fn(),
}));

vi.mock("@/lib/api/conversation-client", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/api/conversation-client")>();
  return {
    ...actual,
    conversationApi: {
      ...actual.conversationApi,
      transcribe: mocks.transcribe,
    },
  };
});

const conversationId = "11111111-1111-4111-8111-111111111111";
const stopTrack = vi.fn();
const getUserMedia = vi.fn();

class FakeMediaRecorder {
  static isTypeSupported = vi.fn(() => true);
  state: RecordingState = "inactive";
  ondataavailable: ((event: BlobEvent) => void) | null = null;
  onerror: ((event: Event) => void) | null = null;
  onstop: ((event: Event) => void) | null = null;
  readonly mimeType: string;

  constructor(_stream: MediaStream, options?: MediaRecorderOptions) {
    this.mimeType = options?.mimeType ?? "audio/webm";
  }

  start() {
    this.state = "recording";
  }

  requestData() {
    this.ondataavailable?.({
      data: new Blob(["synthetic-browser-audio"], { type: this.mimeType }),
    } as BlobEvent);
  }

  stop() {
    this.state = "inactive";
    queueMicrotask(() => this.onstop?.(new Event("stop")));
  }
}

beforeEach(() => {
  mocks.transcribe.mockReset();
  stopTrack.mockReset();
  getUserMedia.mockReset();
  getUserMedia.mockResolvedValue({ getTracks: () => [{ stop: stopTrack }] });
  Object.defineProperty(navigator, "mediaDevices", {
    configurable: true,
    value: { getUserMedia },
  });
  vi.stubGlobal("MediaRecorder", FakeMediaRecorder);
  vi.stubGlobal("URL", {
    ...URL,
    createObjectURL: vi.fn(() => "blob:synthetic-recording"),
    revokeObjectURL: vi.fn(),
  });
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

function transcription(text = "My child sometimes loses focus.") {
  return {
    conversationId,
    transcriptionRequestId: "voice-test-001",
    status: "TRANSCRIBED" as const,
    transcript: { text, detectedLanguage: "en", editable: true },
    requestedLanguage: "auto" as const,
    model: "faster-whisper-small",
    durationSeconds: 2.1,
    inferenceSeconds: 1.2,
    processingSeconds: 1.4,
    requiresUserConfirmation: true,
    warnings: [],
  };
}

describe("VoiceRecorder", () => {
  it("records, releases the microphone, exposes an editable transcript and waits for confirmation", async () => {
    const user = userEvent.setup();
    const onConfirmTranscript = vi.fn();
    mocks.transcribe.mockResolvedValue(transcription());
    render(
      <VoiceRecorder
        conversationId={conversationId}
        busy={false}
        onConfirmTranscript={onConfirmTranscript}
      />,
    );

    await user.click(screen.getByRole("button", { name: "Record a short answer" }));
    expect(getUserMedia).toHaveBeenCalledWith(expect.objectContaining({ video: false }));
    expect(await screen.findByText("Recording")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Stop recording" }));
    expect(await screen.findByText("Recording ready")).toBeInTheDocument();
    expect(stopTrack).toHaveBeenCalled();

    await user.click(screen.getByRole("button", { name: "Transcribe recording" }));
    const editor = await screen.findByLabelText("Review and edit the recognized words");
    expect(editor).toHaveValue("My child sometimes loses focus.");
    expect(onConfirmTranscript).not.toHaveBeenCalled();

    await user.clear(editor);
    await user.type(editor, "My edited transcript keeps the word not.");
    expect(onConfirmTranscript).not.toHaveBeenCalled();
    await user.click(screen.getByRole("button", { name: "Confirm transcript" }));
    expect(onConfirmTranscript).toHaveBeenCalledWith("My edited transcript keeps the word not.");
  });

  it("keeps one transcription request ID when an upload is retried", async () => {
    const user = userEvent.setup();
    mocks.transcribe
      .mockRejectedValueOnce(new Error("synthetic outage"))
      .mockResolvedValueOnce(transcription());
    render(
      <VoiceRecorder conversationId={conversationId} busy={false} onConfirmTranscript={vi.fn()} />,
    );

    await user.click(screen.getByRole("button", { name: "Record a short answer" }));
    await user.click(await screen.findByRole("button", { name: "Stop recording" }));
    await screen.findByText("Recording ready");
    await user.click(screen.getByRole("button", { name: "Transcribe recording" }));
    await user.click(await screen.findByRole("button", { name: "Retry transcription" }));
    await screen.findByLabelText("Review and edit the recognized words");

    expect(mocks.transcribe).toHaveBeenCalledTimes(2);
    expect(mocks.transcribe.mock.calls[1][4]).toBe(mocks.transcribe.mock.calls[0][4]);
  });

  it("handles permission denial without disabling typed answers", async () => {
    const user = userEvent.setup();
    getUserMedia.mockRejectedValue(new DOMException("denied", "NotAllowedError"));
    render(
      <VoiceRecorder conversationId={conversationId} busy={false} onConfirmTranscript={vi.fn()} />,
    );

    await user.click(screen.getByRole("button", { name: "Record a short answer" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("permission was denied");
    expect(screen.getByRole("button", { name: "Dismiss voice input" })).toBeVisible();
  });

  it("reports unsupported recording APIs clearly", async () => {
    const user = userEvent.setup();
    vi.stubGlobal("MediaRecorder", undefined);
    render(
      <VoiceRecorder conversationId={conversationId} busy={false} onConfirmTranscript={vi.fn()} />,
    );

    await user.click(screen.getByRole("button", { name: "Record a short answer" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("cannot record audio");
  });

  it("stops active microphone tracks when unmounted", async () => {
    const user = userEvent.setup();
    const view = render(
      <VoiceRecorder conversationId={conversationId} busy={false} onConfirmTranscript={vi.fn()} />,
    );
    await user.click(screen.getByRole("button", { name: "Record a short answer" }));
    await screen.findByText("Recording");
    view.unmount();
    await waitFor(() => expect(stopTrack).toHaveBeenCalled());
  });
});

