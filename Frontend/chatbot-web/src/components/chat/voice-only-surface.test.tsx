import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { VoiceOnlySurface } from "./voice-only-surface";

vi.mock("@/lib/api/conversation-client", () => ({
  conversationApi: {
    questionAudio: vi.fn(),
    transcribe: vi.fn(),
  },
  ConversationApiError: class extends Error {},
}));

describe("VoiceOnlySurface", () => {
  afterEach(() => {
    cleanup();
    vi.clearAllMocks();
  });

  it("renders localized Hindi voice orb, caption, fallback options, and switch-to-text control", () => {
    const onSelectOption = vi.fn();
    const onSwitchToText = vi.fn();

    render(
      <VoiceOnlySurface
        conversationId="conv-1"
        question={{
          questionId: "COM-001",
          questionnaireCode: "CASST_COMBINED_PARENT",
          questionnaireVersion: 2,
          responseFormat: "SINGLE_CHOICE",
          options: [
            { code: "YES", label: "हाँ" },
            { code: "NO", label: "नहीं" },
            { code: "NOT_SURE", label: "पता नहीं" },
            { code: "NOT_APPLICABLE", label: "लागू नहीं" },
          ],
          contentStatus: "PUBLISHED",
        }}
        questionText="क्या आपके बच्चे का ध्यान जल्दी भटक जाता है?"
        language="hi"
        answeredCount={3}
        busy={false}
        onSelectOption={onSelectOption}
        onSubmitFreeText={vi.fn()}
        onSwitchToText={onSwitchToText}
      />,
    );

    expect(screen.getByText("क्या आपके बच्चे का ध्यान जल्दी भटक जाता है?")).toBeInTheDocument();
    expect(screen.getByText("Q4 · HI")).toBeInTheDocument();

    fireEvent.click(screen.getByRole("button", { name: "हाँ" }));
    expect(onSelectOption).toHaveBeenCalledWith("YES");

    fireEvent.click(screen.getByRole("button", { name: "टेक्स्ट पर जाएँ" }));
    expect(onSwitchToText).toHaveBeenCalledTimes(1);
  });
});
