import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import ParentDashboardPage from "./page";
import { identityApi } from "@/lib/api/identity-client";
import { conversationApi } from "@/lib/api/conversation-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getDashboardStats: vi.fn(),
    deleteAssessment: vi.fn(),
  },
}));

vi.mock("@/lib/api/conversation-client", () => ({
  conversationApi: {
    deleteConversation: vi.fn(),
  },
}));

describe("ParentDashboardPage (P01)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and recent activity", async () => {
    vi.mocked(identityApi.getDashboardStats).mockResolvedValueOnce({
      caregiverName: "Caregiver User",
      registeredChildrenCount: 1,
      activeAssessmentsCount: 1,
      completedAssessmentsCount: 0,
      recentAssessments: [
        {
          id: "asm-1",
          childId: "child-1",
          childDisplayName: "Leo Miller",
          startedAt: "2026-11-20T10:00:00Z",
          status: "ACTIVE",
          conversationId: "conv-1",
          assessmentId: "asm-1",
          completedAt: null,
        },
      ],
    });

    render(<ParentDashboardPage />);

    expect(screen.getByRole("heading", { name: "PATIENT / OVERVIEW" })).toBeInTheDocument();
    expect(screen.getByText("CAREGIVER WORKSPACE // SECURE ACCESS")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("LINKED CHILDREN")).toBeInTheDocument();
      expect(screen.getByText("ACTIVE SCREENINGS")).toBeInTheDocument();
      expect(screen.getByText("COMPLETED SCREENINGS")).toBeInTheDocument();
      expect(screen.getByText("CONSENT STATUS")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller — Developmental Screening")).toBeInTheDocument();
    });
  });

  it("allows user to discard/delete a screening session via confirmation modal", async () => {
    vi.mocked(identityApi.getDashboardStats).mockResolvedValueOnce({
      caregiverName: "Caregiver User",
      registeredChildrenCount: 1,
      activeAssessmentsCount: 1,
      completedAssessmentsCount: 0,
      recentAssessments: [
        {
          id: "asm-1",
          childId: "child-1",
          childDisplayName: "Leo Miller",
          startedAt: "2026-11-20T10:00:00Z",
          status: "ACTIVE",
          conversationId: "conv-1",
          assessmentId: "asm-1",
          completedAt: null,
        },
      ],
    });
    vi.mocked(identityApi.deleteAssessment).mockResolvedValueOnce(undefined);
    vi.mocked(conversationApi.deleteConversation).mockResolvedValueOnce(undefined);

    render(<ParentDashboardPage />);

    await waitFor(() => {
      expect(screen.getByText("Leo Miller — Developmental Screening")).toBeInTheDocument();
    });

    // Click discard button on the active screening card
    const discardBtn = screen.getByRole("button", { name: /discard/i });
    fireEvent.click(discardBtn);

    // Confirmation modal should appear
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText("Discard Screening Conversation?")).toBeInTheDocument();
    expect(screen.getByText(/Are you sure you want to permanently delete the screening session for/i)).toBeInTheDocument();

    // Confirm delete
    const confirmBtn = screen.getByRole("button", { name: /confirm delete/i });
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(identityApi.deleteAssessment).toHaveBeenCalledWith("asm-1");
      expect(conversationApi.deleteConversation).toHaveBeenCalledWith("conv-1");
      expect(screen.getByText(/Screening conversation for Leo Miller was permanently deleted/i)).toBeInTheDocument();
    });
  });
});
