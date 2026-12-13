import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import DoctorPatientsPage from "./page";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getDoctorCases: vi.fn(),
  },
}));

describe("DoctorPatientsPage (D02)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and assigned patient roster", async () => {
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

    render(<DoctorPatientsPage />);

    expect(screen.getByRole("heading", { name: "MY / PATIENTS" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL PRACTICE // PATIENT DIRECTORY")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("ASSIGNED PATIENTS")).toBeInTheDocument();
      expect(screen.getByText("AWAITING REVIEW")).toBeInTheDocument();
      expect(screen.getByText("IN REVIEW")).toBeInTheDocument();
      expect(screen.getByText("COMPLETED REVIEWS")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
      expect(screen.getByText("CASE-2026-0001")).toBeInTheDocument();
    });
  });
});
