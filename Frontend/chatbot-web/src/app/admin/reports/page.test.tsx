import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminReportsPage from "./page";
import { caseApi } from "@/lib/api/case-client";
import { reportApi } from "@/lib/api/report-client";

vi.mock("@/lib/api/case-client", () => ({
  caseApi: {
    getAdminCases: vi.fn(),
  },
}));

vi.mock("@/lib/api/report-client", () => ({
  reportApi: {
    getCaseReports: vi.fn(),
    getDownloadUrl: vi.fn().mockReturnValue("/mock-download-url"),
    retryReport: vi.fn(),
  },
}));

describe("AdminReportsPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and reports table", async () => {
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
        },
      ],
      page: 0,
      size: 50,
      totalElements: 1,
      totalPages: 1,
    });
    vi.mocked(reportApi.getCaseReports).mockResolvedValueOnce([
      {
        id: "rep-1",
        caseId: "case-1",
        caseReference: "CASE-2026-0001",
        assessmentId: "3faee15a",
        submissionReference: "SUB-001",
        reportReference: "REP-2026-0001",
        reportType: "CLINICIAN_REVIEWED_REPORT",
        reportVersion: 1,
        status: "AVAILABLE",
        generatedAt: "2026-11-21T12:00:00Z",
        createdAt: "2026-11-21T11:55:00Z",
      },
    ]);

    render(<AdminReportsPage />);

    expect(screen.getByRole("heading", { name: "REPORT / VAULT" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL OPERATIONS // ARCHIVES")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL ARCHIVED REPORTS")).toBeInTheDocument();
      expect(screen.getByText("AVAILABLE PDFS")).toBeInTheDocument();
      expect(screen.getByText("GENERATING QUEUE")).toBeInTheDocument();
      expect(screen.getByText("FAILED JOBS")).toBeInTheDocument();
    });

    expect(screen.getByText("REP-2026-0001")).toBeInTheDocument();
    expect(screen.getByText("CASE-2026-0001")).toBeInTheDocument();
    expect(screen.getByText(/DPDP PROTECTED/i)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: /View Case/i })).toHaveAttribute("href", "/admin/cases/case-1");
  });
});
