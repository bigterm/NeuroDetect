import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminAnalyticsPage from "./page";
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

describe("AdminAnalyticsPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders the header, 4 KPI cards, and all 4 dynamic visualization panels", async () => {
    vi.mocked(caseApi.getAdminCases).mockResolvedValueOnce({
      items: [
        {
          id: "case-1",
          caseReference: "CASE-2026-0001",
          assessmentId: "3faee15a",
          submissionReference: "SUB-001",
          status: "REVIEW_COMPLETED",
          createdAt: "2026-11-19T10:00:00Z",
          updatedAt: "2026-11-21T10:00:00Z",
        },
        {
          id: "case-2",
          caseReference: "CASE-2026-0002",
          assessmentId: "8549c2a5",
          submissionReference: "SUB-002",
          status: "UNDER_REVIEW",
          createdAt: "2026-11-20T12:00:00Z",
          updatedAt: "2026-11-21T14:00:00Z",
        },
        {
          id: "case-3",
          caseReference: "CASE-2026-0003",
          assessmentId: "3121f8fe",
          submissionReference: "SUB-003",
          status: "AWAITING_ASSIGNMENT",
          createdAt: "2026-11-21T15:00:00Z",
          updatedAt: "2026-11-21T15:00:00Z",
        },
      ],
      page: 0,
      size: 100,
      totalElements: 3,
      totalPages: 1,
    });
    vi.mocked(identityApi.getAdminDashboardStats).mockResolvedValueOnce({} as any);

    render(<AdminAnalyticsPage />);

    expect(screen.getByRole("heading", { name: "CLINICAL / ANALYTICS" })).toBeInTheDocument();
    expect(screen.getByText("AI & RESEARCH // AGGREGATE INSIGHTS")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("TOTAL CLINICAL COHORT")).toBeInTheDocument();
      expect(screen.getByText("COMPLETED REVIEWS")).toBeInTheDocument();
      expect(screen.getByText("PENDING REVIEW QUEUE")).toBeInTheDocument();
      expect(screen.getByText("UNASSIGNED INTAKES")).toBeInTheDocument();
    });

    // 4 Visualizations
    expect(screen.getByText("CASE VOLUME & COMPLETION TRENDS")).toBeInTheDocument();
    expect(screen.getByText("CLINICAL SCREENING DOMAINS")).toBeInTheDocument();
    expect(screen.getByText("AGE COHORT BREAKDOWN")).toBeInTheDocument();
    expect(screen.getByText("CLINICIAN TURNAROUND TIME")).toBeInTheDocument();
  });

  it("filters metrics when selecting timeframe buttons", async () => {
    const user = userEvent.setup();
    vi.mocked(caseApi.getAdminCases).mockResolvedValueOnce({
      items: [
        {
          id: "case-1",
          caseReference: "CASE-2026-0001",
          assessmentId: "3faee15a",
          submissionReference: "SUB-001",
          status: "REVIEW_COMPLETED",
          createdAt: new Date().toISOString(),
          updatedAt: new Date().toISOString(),
        },
      ],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
    });
    vi.mocked(identityApi.getAdminDashboardStats).mockResolvedValueOnce({} as any);

    render(<AdminAnalyticsPage />);

    const last30dBtn = await screen.findByRole("button", { name: /LAST 30 DAYS/i });
    expect(last30dBtn).toBeInTheDocument();

    await user.click(last30dBtn);
    expect(screen.getByText("TOTAL CLINICAL COHORT")).toBeInTheDocument();
  });
});
