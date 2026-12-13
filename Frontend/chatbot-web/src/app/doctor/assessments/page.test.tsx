import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import DoctorAssessmentsPage from "./page";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getDoctorCases: vi.fn(),
  },
}));

describe("DoctorAssessmentsPage (D04)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and assessment list", async () => {
    vi.mocked(identityApi.getDoctorCases).mockResolvedValueOnce([
      {
        caseId: "case-1",
        childId: "child-1",
        clinicalCaseId: "case-1",
        assessmentId: "assessment-1",
        caseReference: "CASE-2026-0001",
        childDisplayName: "Leo Miller",
        childAge: "6 yrs 7 mo",
        assessmentStatus: "SUBMITTED",
        permission: "REVIEW_ASSESSMENT",
        assignedAt: "2026-11-20T10:00:00Z",
        consentActive: true,
        reviewStatus: "AWAITING_REVIEW",
      },
    ]);

    render(<DoctorAssessmentsPage />);

    expect(screen.getByRole("heading", { name: "ASSESSMENT / WORKSPACE" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL OPERATIONS // SCREENING REGISTRY")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("ASSIGNED ASSESSMENTS")).toBeInTheDocument();
      expect(screen.getAllByText("AWAITING REVIEW").length).toBeGreaterThanOrEqual(1);
      expect(screen.getAllByText("IN PROGRESS").length).toBeGreaterThanOrEqual(1);
      expect(screen.getByText("FINALIZED REVIEWS")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    });
  });
});
