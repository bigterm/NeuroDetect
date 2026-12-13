import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import DoctorReviewQueuePage from "./page";
import { identityApi } from "@/lib/api/identity-client";
import { reviewApi } from "@/lib/api/review-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getDoctorCases: vi.fn(),
  },
}));

vi.mock("@/lib/api/review-client", () => ({
  reviewApi: {
    getMyReviews: vi.fn(),
  },
}));

describe("DoctorReviewQueuePage (D06)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and clinical review worklist", async () => {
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

    vi.mocked(reviewApi.getMyReviews).mockResolvedValueOnce([
      {
        id: "rev-1",
        caseId: "case-1",
        assessmentId: "asm-1",
        doctorReference: "doc-1",
        reviewStatus: "IN_PROGRESS",
        version: 1,
        createdAt: "2026-11-20T10:00:00Z",
        updatedAt: "2026-11-20T10:00:00Z",
      },
    ]);

    render(<DoctorReviewQueuePage />);

    expect(screen.getByRole("heading", { name: "CLINICAL / REVIEW QUEUE" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL WORKSPACE // DIAGNOSTIC TRIAGE")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL IN QUEUE")).toBeInTheDocument();
      expect(screen.getByText("AWAITING CLINICIAN")).toBeInTheDocument();
      expect(screen.getByText("IN PROGRESS / DRAFT")).toBeInTheDocument();
      expect(screen.getByText("COMPLETED / RELEASED")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
      expect(screen.getByText("CASE-2026-0001")).toBeInTheDocument();
      expect(screen.getByText("CONTINUE")).toBeInTheDocument();
    });
  });
});
