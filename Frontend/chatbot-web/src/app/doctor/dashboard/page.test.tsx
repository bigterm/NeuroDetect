import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import DoctorDashboardPage from "./page";
import { identityApi } from "@/lib/api/identity-client";
import { reviewApi } from "@/lib/api/review-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getDoctorDashboardStats: vi.fn(),
  },
}));

vi.mock("@/lib/api/review-client", () => ({
  reviewApi: {
    getMyReviews: vi.fn(),
  },
}));

describe("DoctorDashboardPage (D01)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and assigned reviews table", async () => {
    vi.mocked(identityApi.getDoctorDashboardStats).mockResolvedValueOnce({
      totalAssignedCases: 5,
      pendingReviewsCount: 2,
      completedReviewsCount: 3,
      verificationStatus: "APPROVED",
      active: true,
      doctorName: "Dr. Doctor User",
      registrationNumber: "MED-99482",
      recentCases: [
        {
          caseId: "case-1",
          caseReference: "CASE-2026-0001",
          childDisplayName: "Leo Miller",
          grantedAt: "2026-11-20T10:00:00Z",
          reviewStatus: "AWAITING_REVIEW",
        },
      ],
    } as any);

    vi.mocked(reviewApi.getMyReviews).mockResolvedValueOnce([
      {
        id: "rev-1",
        caseId: "case-1",
        assessmentId: "asm-1",
        doctorReference: "doc-1",
        reviewStatus: "IN_PROGRESS",
        version: 1,
        createdAt: "2026-11-20T10:00:00Z",
        updatedAt: "2026-11-21T10:00:00Z",
      },
    ]);

    render(<DoctorDashboardPage />);

    expect(screen.getByRole("heading", { name: "DOCTOR / OVERVIEW" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL WORKSPACE // AUTHORIZED REVIEWER")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("MY PATIENTS")).toBeInTheDocument();
      expect(screen.getByText("PENDING REVIEWS")).toBeInTheDocument();
      expect(screen.getByText("REVIEWS IN PROGRESS")).toBeInTheDocument();
      expect(screen.getByText("COMPLETED REVIEWS")).toBeInTheDocument();
      expect(screen.getByText("CASE-2026-0001")).toBeInTheDocument();
    });
  });

  it("shows credential alert when doctor is not approved", async () => {
    vi.mocked(identityApi.getDoctorDashboardStats).mockResolvedValueOnce({
      assignedCaseCount: 0,
      casesAwaitingReview: 0,
      verificationStatus: "PENDING",
      active: false,
      doctorName: "Dr. Unverified",
      recentCases: [],
    } as any);

    vi.mocked(reviewApi.getMyReviews).mockResolvedValueOnce([]);

    render(<DoctorDashboardPage />);

    await waitFor(() => {
      expect(screen.getByText(/Credential Verification: PENDING/i)).toBeInTheDocument();
      expect(
        screen.getByText(/Your medical registration credentials are currently/i)
      ).toBeInTheDocument();
    });
  });
});
