import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminAssessmentsPage from "./page";
import { caseApi } from "@/lib/api/case-client";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("@/lib/api/case-client", () => ({
  caseApi: {
    getAdminCases: vi.fn(),
  },
}));

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getAdminDashboardStats: vi.fn(),
  },
}));

describe("AdminAssessmentsPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and assessment sessions table", async () => {
    vi.mocked(caseApi.getAdminCases).mockResolvedValueOnce({
      items: [
        {
          id: "case-1",
          caseReference: "CASE-2026-0001",
          assessmentId: "3faee15a-1111-2222-3333-444455556666",
          submissionReference: "SUB-001",
          status: "REVIEW_COMPLETED",
          createdAt: "2026-11-20T10:00:00Z",
          updatedAt: "2026-11-21T10:00:00Z",
          childDisplayName: "Leo Miller",
          childReference: "CHILD-001",
          assignedDoctorName: "Doctor User",
        },
      ],
      page: 0,
      size: 15,
      totalElements: 1,
      totalPages: 1,
    });
    vi.mocked(identityApi.getAdminDashboardStats).mockResolvedValueOnce({
      assessmentsByStatus: {
        COMPLETED: 1,
        ACTIVE: 0,
        SUBMITTED: 0,
      },
    } as any);

    render(<AdminAssessmentsPage />);

    expect(screen.getByRole("heading", { name: "ASSESSMENT / SESSIONS" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL OPERATIONS // SCREENING SESSIONS")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL ASSESSMENTS")).toBeInTheDocument();
      expect(screen.getByText("IN PROGRESS / ACTIVE")).toBeInTheDocument();
      expect(screen.getByText("SUBMITTED FOR REVIEW")).toBeInTheDocument();
      expect(screen.getByText("COMPLETED & ARCHIVED")).toBeInTheDocument();
    });

    expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    expect(screen.getByText(/assessment session record/i)).toBeInTheDocument();
  });

  it("has primary action button linking to assignments", () => {
    vi.mocked(caseApi.getAdminCases).mockResolvedValueOnce({
      items: [],
      page: 0,
      size: 15,
      totalElements: 0,
      totalPages: 0,
    });
    vi.mocked(identityApi.getAdminDashboardStats).mockResolvedValueOnce(null as any);

    render(<AdminAssessmentsPage />);

    const link = screen.getByRole("link", { name: /\+ ASSIGN CLINICIAN/i });
    expect(link).toHaveAttribute("href", "/admin/assignments");
  });
});
