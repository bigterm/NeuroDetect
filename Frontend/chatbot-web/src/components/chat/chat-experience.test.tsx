import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ChatExperience } from "@/components/chat/chat-experience";
import type {
  ConversationProgress,
  ConversationResponse,
  ConversationSummary,
  MessagePage,
} from "@/types/conversation";

const mocks = vi.hoisted(() => ({
  get: vi.fn(),
  current: vi.fn(),
  progress: vi.fn(),
  messages: vi.fn(),
  pause: vi.fn(),
  resume: vi.fn(),
  sendMessage: vi.fn(),
  confirm: vi.fn(),
  reject: vi.fn(),
  submit: vi.fn(),
}));

vi.mock("@/lib/api/conversation-client", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/api/conversation-client")>();
  return { ...actual, conversationApi: mocks };
});

const conversationId = "11111111-1111-4111-8111-111111111111";
const assessmentId = "22222222-2222-4222-8222-222222222222";

const current: ConversationResponse = {
  conversationId,
  assessmentId,
  conversationStatus: "ACTIVE",
  assessmentStatus: "IN_PROGRESS",
  language: "en",
  nextAction: "AWAIT_USER_INPUT",
  message: {
    id: "33333333-3333-4333-8333-333333333333",
    sequenceNumber: 2,
    role: "ASSISTANT",
    type: "QUESTION",
    text: "Does your child respond when called?",
    language: "en",
    questionId: "DEV-COMMON-001",
    questionnaireCode: "DEV_COMMON_FIXTURE",
    questionnaireVersion: 1,
    createdAt: "2026-11-19T08:00:00Z",
  },
  question: {
    questionId: "DEV-COMMON-001",
    questionnaireCode: "DEV_COMMON_FIXTURE",
    questionnaireVersion: 1,
    responseFormat: "SINGLE_CHOICE",
    options: [
      { code: "YES", label: "Yes" },
      { code: "NO", label: "No" },
    ],
    contentStatus: "SYNTHETIC_TEST_ONLY",
  },
  candidateAnswer: null,
  assessmentVersion: 2,
  submissionReference: null,
  developmentOnly: true,
};

const summary: ConversationSummary = {
  conversationId,
  assessmentId,
  participantReference: null,
  conversationStatus: "ACTIVE",
  assessmentStatus: "IN_PROGRESS",
  language: "en",
  assessmentVersion: 2,
  submissionReference: null,
  createdAt: "2026-11-19T07:55:00Z",
  updatedAt: "2026-11-19T08:00:00Z",
  lastMessageAt: "2026-11-19T08:00:00Z",
  completedAt: null,
};

const progress: ConversationProgress = {
  conversationId,
  assessmentId,
  assessmentStatus: "IN_PROGRESS",
  presentedQuestionCount: 1,
  activeResponseCount: 0,
  domains: [],
  furtherResponsesNeeded: true,
  resumable: false,
  assessmentVersion: 2,
};

const messagePage: MessagePage = {
  page: 0,
  size: 50,
  totalElements: 2,
  totalPages: 1,
  messages: [
    {
      id: "44444444-4444-4444-8444-444444444444",
      sequenceNumber: 1,
      role: "ASSISTANT",
      type: "WELCOME",
      text: "Welcome to the development assessment.",
      language: "en",
      questionId: null,
      questionnaireCode: null,
      questionnaireVersion: null,
      createdAt: "2026-11-19T07:55:00Z",
    },
    current.message!,
  ],
};

beforeEach(() => {
  window.localStorage.clear();
  for (const mock of Object.values(mocks)) mock.mockReset();
  mocks.get.mockResolvedValue(summary);
  mocks.current.mockResolvedValue(current);
  mocks.progress.mockResolvedValue(progress);
  mocks.messages.mockResolvedValue(messagePage);
});

afterEach(() => cleanup());

describe("ChatExperience", () => {
  it("restores authoritative history/current/progress and pauses the same conversation", async () => {
    const user = userEvent.setup();
    const paused: ConversationResponse = {
      ...current,
      conversationStatus: "PAUSED",
      assessmentStatus: "PAUSED",
      nextAction: "PAUSED",
      message: {
        ...current.message!,
        id: "55555555-5555-4555-8555-555555555555",
        sequenceNumber: 3,
        type: "SYSTEM_NOTICE",
        text: "The conversation is paused. Confirmed assessment answers have been preserved.",
      },
    };
    mocks.pause.mockResolvedValue(paused);

    render(<ChatExperience conversationId={conversationId} />);

    expect(await screen.findByText("Welcome to the development assessment.")).toBeInTheDocument();
    expect(screen.getAllByText("Does your child respond when called?").length).toBeGreaterThan(0);
    expect(screen.getByText("Questions presented").previousSibling).toHaveTextContent("1");
    expect(mocks.get).toHaveBeenCalledWith(conversationId);
    expect(mocks.current).toHaveBeenCalledWith(conversationId);
    expect(mocks.messages).toHaveBeenCalledWith(conversationId, 0, 50);

    await user.click(screen.getByRole("button", { name: "Pause assessment" }));
    await screen.findByRole("heading", { name: "Your confirmed answers are preserved" });
    expect(mocks.pause).toHaveBeenCalledWith(conversationId, expect.stringMatching(/^pause-/));
    expect(window.localStorage.getItem("neurodetect:last-conversation-id")).toBe(conversationId);
    await waitFor(() => expect(screen.getByRole("button", { name: "Resume assessment" })).toBeEnabled());
  });

  it("shows a clear safety handoff instead of leaving the caregiver at a dead end", async () => {
    mocks.current.mockResolvedValue({
      ...current,
      assessmentStatus: "CLINICAL_ESCALATION_REQUIRED",
      nextAction: "CLINICAL_REVIEW_REQUIRED",
      question: null,
      message: {
        ...current.message!,
        type: "SYSTEM_NOTICE",
        text: "Please stop this screening and contact a healthcare professional.",
      },
    });

    render(<ChatExperience conversationId={conversationId} />);

    expect(await screen.findByRole("heading", { name: "Please arrange a clinician review" }))
      .toBeInTheDocument();
    expect(screen.getByRole("alert")).toHaveTextContent("not monitored in real time");
    expect(screen.getByRole("alert")).toHaveTextContent("local emergency services");
    expect(screen.getByRole("button", { name: "Submit for clinical review" })).toBeEnabled();
    expect(screen.getByRole("link", { name: "Return to dashboard" })).toHaveAttribute(
      "href",
      "/parent/dashboard",
    );
  });
});
