import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminCasesPage from "./page";
import { caseApi } from "@/lib/api/case-client";

vi.mock("@/lib/api/case-client", () => ({
  caseApi: {
    getAdminCases: vi.fn(),
  },
}));

describe("AdminCasesPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and clinical reviews table", async () => {
    vi.mocked(caseApi.getAdminCases).mockResolvedValueOnce({
      items: [
        {
          id: "case-1",
          caseReference: "CASE-2026-0001",
          assessmentId: "3faee15a",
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

    render(<AdminCasesPage />);

    expect(screen.getByRole("heading", { name: "CLINICAL / REVIEWS" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL OPERATIONS // REVIEWS")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL CLINICAL CASES")).toBeInTheDocument();
      expect(screen.getByText("AWAITING ASSIGNMENT")).toBeInTheDocument();
      expect(screen.getByText("UNDER CLINICAL REVIEW")).toBeInTheDocument();
      expect(screen.getByText("REVIEWS FINALIZED")).toBeInTheDocument();
    });

    expect(screen.getByText("CASE-2026-0001")).toBeInTheDocument();
    expect(screen.getByText("Leo Miller")).toBeInTheDocument();
  });

  it("has primary action button linking to assignments", () => {
    vi.mocked(caseApi.getAdminCases).mockResolvedValueOnce({
      items: [],
      page: 0,
      size: 15,
      totalElements: 0,
      totalPages: 0,
    });

    render(<AdminCasesPage />);

    const link = screen.getByRole("link", { name: /\+ ASSIGN CLINICIAN/i });
    expect(link).toHaveAttribute("href", "/admin/assignments");
  });
});
