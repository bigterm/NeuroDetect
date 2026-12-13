import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import DoctorReportsPage from "./page";
import { identityApi } from "@/lib/api/identity-client";
import { reportApi } from "@/lib/api/report-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getDoctorCases: vi.fn(),
  },
}));

vi.mock("@/lib/api/report-client", () => ({
  reportApi: {
    getCaseReports: vi.fn(),
    getDownloadUrl: vi.fn().mockReturnValue("/mock-download-url"),
  },
}));

describe("DoctorReportsPage (D08)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and reports ledger table", async () => {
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
        reviewStatus: "COMPLETED",
      },
    ]);

    vi.mocked(reportApi.getCaseReports).mockResolvedValueOnce([
      {
        id: "rep-1",
        caseId: "case-1",
        caseReference: "CASE-2026-0001",
        assessmentId: "asm-1",
        submissionReference: "SUB-001",
        reportReference: "REP-2026-0001",
        reportType: "CLINICIAN_REVIEWED_REPORT",
        reportVersion: 1,
        status: "AVAILABLE",
        generatedAt: "2026-11-21T12:00:00Z",
        createdAt: "2026-11-21T11:55:00Z",
      },
    ]);

    render(<DoctorReportsPage />);

    expect(screen.getByRole("heading", { name: "CLINICAL / REPORTS" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL WORKSPACE // REPORT ARCHIVE")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL ARCHIVED REPORTS")).toBeInTheDocument();
      expect(screen.getByText("AVAILABLE PDFS")).toBeInTheDocument();
      expect(screen.getByText("CLINICIAN SIGN-OFFS")).toBeInTheDocument();
      expect(screen.getByText("REP-2026-0001")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    });
  });
});
