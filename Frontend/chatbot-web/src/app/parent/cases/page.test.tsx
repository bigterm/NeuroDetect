import { cleanup, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import ParentCasesPage from "./page";
import { caseApi } from "@/lib/api/case-client";

vi.mock("@/lib/api/case-client", () => ({
  caseApi: {
    getMyCases: vi.fn(),
  },
}));

describe("ParentCasesPage (P07)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, and case evaluation ledger", async () => {
    vi.mocked(caseApi.getMyCases).mockResolvedValueOnce([
      {
        id: "case-1",
        caseReference: "CASE-2026-0001",
        submissionReference: "SUB-123",
        childDisplayName: "Leo Miller",
        assessmentId: "asm-1",
        status: "AWAITING_ASSIGNMENT",
        createdAt: "2026-11-20T10:00:00Z",
        updatedAt: "2026-11-20T10:00:00Z",
      },
    ]);

    render(<ParentCasesPage />);

    expect(screen.getByRole("heading", { name: "SCREENING / HISTORY" })).toBeInTheDocument();
    expect(screen.getByText("CLINICAL RECORDS // CASE ARCHIVE")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL CASES")).toBeInTheDocument();
      expect(screen.getAllByText("AWAITING CLINICIAN").length).toBeGreaterThanOrEqual(1);
      expect(screen.getByText("UNDER REVIEW")).toBeInTheDocument();
      expect(screen.getByText("FINALIZED REVIEWS")).toBeInTheDocument();
      expect(screen.getByText("CASE-2026-0001")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    });
  });
});
