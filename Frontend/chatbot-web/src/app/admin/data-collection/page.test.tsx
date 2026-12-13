import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminDataCollectionPage from "./page";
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

describe("AdminDataCollectionPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders the header, 4 KPI cards, and research cohort table", async () => {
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
        },
        {
          id: "case-2",
          caseReference: "CASE-2026-0002",
          assessmentId: "8549c2a5-aaaa-bbbb-cccc-ddddeeeeffff",
          submissionReference: "SUB-002",
          status: "UNDER_REVIEW",
          createdAt: "2026-11-21T12:00:00Z",
          updatedAt: "2026-11-21T14:00:00Z",
        },
      ],
      page: 0,
      size: 100,
      totalElements: 2,
      totalPages: 1,
    });
    vi.mocked(identityApi.getAdminDashboardStats).mockResolvedValueOnce({} as any);

    render(<AdminDataCollectionPage />);

    expect(screen.getByRole("heading", { name: "DATA / COLLECTION" })).toBeInTheDocument();
    expect(screen.getByText("AI & RESEARCH // REGISTRY")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL CONSENTED COHORT")).toBeInTheDocument();
      expect(screen.getByText("COMPLETE STUDY FILES")).toBeInTheDocument();
      expect(screen.getByText("ACTIVE / SCREENING CASES")).toBeInTheDocument();
      expect(screen.getByText("DE-IDENTIFICATION COMPLIANCE")).toBeInTheDocument();
    });

    expect(screen.getByText("STUDY-P-0001")).toBeInTheDocument();
    expect(screen.getByText("STUDY-P-0002")).toBeInTheDocument();
    expect(screen.getByText(/consented research participant/i)).toBeInTheDocument();
  });

  it("opens export modal when clicking the export action button", async () => {
    const user = userEvent.setup();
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
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
    });
    vi.mocked(identityApi.getAdminDashboardStats).mockResolvedValueOnce({} as any);

    render(<AdminDataCollectionPage />);

    const exportBtn = await screen.findByRole("button", { name: /\+ EXPORT DATASET/i });
    expect(exportBtn).toBeInTheDocument();

    await user.click(exportBtn);

    expect(screen.getByText(/Export De-Identified Dataset/i)).toBeInTheDocument();
    expect(screen.getByText(/Download JSON Dataset/i)).toBeInTheDocument();
  });
});
