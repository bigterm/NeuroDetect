import axe from "axe-core";
import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { WelcomeScreen } from "@/components/welcome/welcome-screen";

const mocks = vi.hoisted(() => ({
  push: vi.fn(),
  start: vi.fn(),
}));

vi.mock("next/navigation", () => ({
  useRouter: () => ({ push: mocks.push }),
}));

vi.mock("@/lib/api/conversation-client", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/api/conversation-client")>();
  return {
    ...actual,
    conversationApi: {
      ...actual.conversationApi,
      start: mocks.start,
    },
  };
});

const conversationId = "11111111-1111-4111-8111-111111111111";

beforeEach(() => {
  window.localStorage.clear();
  window.sessionStorage.clear();
  mocks.push.mockReset();
  mocks.start.mockReset();
});

afterEach(() => cleanup());

describe("WelcomeScreen", () => {
  it("explains the prototype, provides a labelled language selector, and has no obvious axe violations", async () => {
    const { container } = render(<WelcomeScreen />);

    expect(screen.getByRole("heading", { name: /a calmer way to share/i })).toBeInTheDocument();
    expect(screen.getByText(/does not provide a medical diagnosis/i)).toBeInTheDocument();
    expect(screen.getByLabelText("Questionnaire language")).toHaveValue("en");
    expect(screen.getByRole("button", { name: "Resume previous assessment" })).toBeDisabled();
    expect((await axe.run(container, { rules: { "color-contrast": { enabled: false } } })).violations).toEqual([]);
  });

  it("enables multilingual selection for English, Hindi, and Hinglish", async () => {
    const user = userEvent.setup();
    render(<WelcomeScreen />);

    await user.selectOptions(screen.getByLabelText("Questionnaire language"), "hi");
    expect(screen.getByLabelText("Questionnaire language")).toHaveValue("hi");
    expect(screen.getByRole("button", { name: "Start assessment" })).toBeEnabled();

    await user.selectOptions(screen.getByLabelText("Questionnaire language"), "hi-Latn");
    expect(screen.getByLabelText("Questionnaire language")).toHaveValue("hi-Latn");
    expect(screen.getByRole("button", { name: "Start assessment" })).toBeEnabled();
  });

  it("reuses the same start request ID when retrying an uncertain request", async () => {
    const user = userEvent.setup();
    mocks.start
      .mockRejectedValueOnce(new Error("offline"))
      .mockResolvedValueOnce({ conversationId });
    render(<WelcomeScreen />);

    await user.click(screen.getByRole("button", { name: "Start assessment" }));
    await screen.findByRole("button", { name: "Retry start" });
    const firstRequestId = mocks.start.mock.calls[0][0].clientRequestId;

    await user.click(screen.getByRole("button", { name: "Retry start" }));
    await waitFor(() => expect(mocks.push).toHaveBeenCalledWith(`/chat/${conversationId}`));

    expect(mocks.start).toHaveBeenCalledTimes(2);
    expect(mocks.start.mock.calls[1][0].clientRequestId).toBe(firstRequestId);
    expect(window.localStorage.getItem("neurodetect:last-conversation-id")).toBe(conversationId);
  });
});
