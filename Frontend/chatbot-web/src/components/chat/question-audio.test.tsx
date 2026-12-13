import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { QuestionAudio } from "@/components/chat/question-audio";

const props = {
  conversationId: "11111111-1111-4111-8111-111111111111",
  questionId: "DEV-COMMON-001",
  questionnaireVersion: 1,
  language: "en",
};
const createObjectURL = vi.fn(() => "blob:question-audio");
const revokeObjectURL = vi.fn();

beforeEach(() => {
  createObjectURL.mockClear();
  revokeObjectURL.mockClear();
  vi.stubGlobal("URL", { ...URL, createObjectURL, revokeObjectURL });
  vi.spyOn(HTMLMediaElement.prototype, "play").mockImplementation(function play(this: HTMLMediaElement) {
    this.dispatchEvent(new Event("play"));
    return Promise.resolve();
  });
  vi.spyOn(HTMLMediaElement.prototype, "pause").mockImplementation(function pause(this: HTMLMediaElement) {
    this.dispatchEvent(new Event("pause"));
  });
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
});

describe("QuestionAudio", () => {
  it("loads only on user action and supports pause, resume and replay", async () => {
    const user = userEvent.setup();
    const fetchMock = vi.spyOn(globalThis, "fetch").mockResolvedValue(
      new Response(new Blob(["RIFF-synthetic"], { type: "audio/wav" }), {
        status: 200,
        headers: { "Content-Type": "audio/wav" },
      }),
    );
    const view = render(<QuestionAudio {...props} />);

    expect(fetchMock).not.toHaveBeenCalled();
    await user.click(screen.getByRole("button", { name: "Listen to question" }));
    expect(fetchMock).toHaveBeenCalledWith(
      `/api/conversations/${props.conversationId}/questions/${props.questionId}/audio?questionnaireVersion=1&language=en`,
      expect.objectContaining({ method: "GET", cache: "no-store" }),
    );
    const audio = view.container.querySelector("audio")!;
    await waitFor(() => expect(audio.getAttribute("src")).toBe("blob:question-audio"));
    fireEvent.play(audio);
    expect(screen.getByRole("button", { name: "Pause question audio" })).toBeVisible();

    await user.click(screen.getByRole("button", { name: "Pause question audio" }));
    fireEvent.pause(audio);
    expect(screen.getByRole("button", { name: "Resume question audio" })).toBeVisible();
    await user.click(screen.getByRole("button", { name: "Resume question audio" }));
    fireEvent.play(audio);
    expect(screen.getByRole("button", { name: "Pause question audio" })).toBeVisible();

    Object.defineProperty(audio, "currentTime", { configurable: true, writable: true, value: 1.5 });
    fireEvent.ended(audio);
    await user.click(screen.getByRole("button", { name: "Replay question audio" }));
    fireEvent.play(audio);
    expect(audio.currentTime).toBe(0);
    expect(screen.getByRole("button", { name: "Pause question audio" })).toBeVisible();

    view.unmount();
    expect(revokeObjectURL).toHaveBeenCalledWith("blob:question-audio");
  });

  it("keeps the questionnaire usable when local synthesis is unavailable", async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      new Response(
        JSON.stringify({
          code: "TTS_SERVICE_UNAVAILABLE",
          message: "Question audio is temporarily unavailable. You can continue reading and answering.",
        }),
        { status: 503, headers: { "Content-Type": "application/json" } },
      ),
    );
    render(<QuestionAudio {...props} />);

    await user.click(screen.getByRole("button", { name: "Listen to question" }));
    await waitFor(() => expect(screen.getByRole("alert")).toHaveTextContent("continue reading and answering"));
    expect(screen.getByRole("button", { name: "Listen to question" })).toBeEnabled();
  });
});
