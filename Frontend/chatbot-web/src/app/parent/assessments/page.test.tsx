import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import MyAssessmentsPage from "./page";
import { identityApi } from "@/lib/api/identity-client";
import { conversationApi } from "@/lib/api/conversation-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getParentAssessments: vi.fn(),
    deleteAssessment: vi.fn(),
  },
}));

vi.mock("@/lib/api/conversation-client", () => ({
  conversationApi: {
    deleteConversation: vi.fn(),
  },
}));

describe("MyAssessmentsPage (P08)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and reports registry", async () => {
    vi.mocked(identityApi.getParentAssessments).mockResolvedValueOnce([
      {
        id: "asm-1",
        childId: "child-1",
        childDisplayName: "Leo Miller",
        assessmentId: "asm-1",
        startedAt: "2026-11-20T10:00:00Z",
        status: "COMPLETED",
        conversationId: "conv-1",
        completedAt: "2026-11-20T10:30:00Z",
      },
    ]);

    render(<MyAssessmentsPage />);

    expect(screen.getByRole("heading", { name: "RESULTS / REPORTS" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL OUTPUTS // DIAGNOSTIC ARCHIVE")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL ASSESSMENTS")).toBeInTheDocument();
      expect(screen.getByText("IN PROGRESS")).toBeInTheDocument();
      expect(screen.getByText("COMPLETED ASSESSMENTS")).toBeInTheDocument();
      expect(screen.getByText("OFFICIAL REPORTS")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
      expect(screen.getByText("PDF REPORT")).toBeInTheDocument();
    });
  });

  it("deletes an assessment after confirmation in modal", async () => {
    vi.mocked(identityApi.getParentAssessments).mockResolvedValueOnce([
      {
        id: "asm-1",
        childId: "child-1",
        childDisplayName: "Leo Miller",
        assessmentId: "asm-1",
        startedAt: "2026-11-20T10:00:00Z",
        status: "ACTIVE",
        conversationId: "conv-1",
        completedAt: null,
      },
    ]);
    vi.mocked(identityApi.deleteAssessment).mockResolvedValueOnce(undefined);
    vi.mocked(conversationApi.deleteConversation).mockResolvedValueOnce(undefined);

    render(<MyAssessmentsPage />);

    await waitFor(() => {
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    });

    const deleteBtn = screen.getByRole("button", { name: /delete conversation for leo miller/i });
    fireEvent.click(deleteBtn);

    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText("Discard Screening Conversation?")).toBeInTheDocument();

    const confirmBtn = screen.getByRole("button", { name: /confirm delete/i });
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(identityApi.deleteAssessment).toHaveBeenCalledWith("asm-1");
      expect(conversationApi.deleteConversation).toHaveBeenCalledWith("conv-1");
      expect(screen.getByText(/Screening session for Leo Miller deleted successfully/i)).toBeInTheDocument();
    });
  });
});
