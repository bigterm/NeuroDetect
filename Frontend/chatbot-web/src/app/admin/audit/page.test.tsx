import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminAuditPage from "./page";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getAdminAuditEvents: vi.fn(),
  },
}));

describe("AdminAuditPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders the refined header, 4 KPI summary cards, and audit event table", async () => {
    vi.mocked(identityApi.getAdminAuditEvents).mockResolvedValueOnce({
      items: [
        {
          id: "evt-1",
          actorSubject: "3121f8fe-53ce-4ba8-9999-abcdef123456",
          eventType: "CASE_ACCESS_GRANTED",
          targetType: "CHILD",
          targetId: "c1111111",
          outcome: "SUCCESS",
          detailsJson: '{"childId":"c1111111","permission":"VIEW_CASE"}',
          occurredAt: "2026-11-21T16:23:44Z",
        },
        {
          id: "evt-2",
          actorSubject: "8549c2a5-7a54-4321-8888-fedcba654321",
          eventType: "ASSESSMENT_STARTED",
          targetType: "ASSESSMENT",
          targetId: "3faee15a",
          outcome: "SUCCESS",
          detailsJson: '{"assessmentId":"3faee15a"}',
          occurredAt: "2026-11-21T11:53:25Z",
        },
      ],
      page: 0,
      size: 50,
      totalElements: 2,
      totalPages: 1,
    });

    render(<AdminAuditPage />);

    // Header
    expect(screen.getByRole("heading", { name: "SYSTEM / AUDIT" })).toBeInTheDocument();
    expect(screen.getByText("SYSTEM // AUDIT TRAIL")).toBeInTheDocument();

    // 4 KPI cards
    await waitFor(() => {
      expect(screen.getByText("TOTAL AUDIT EVENTS")).toBeInTheDocument();
      expect(screen.getByText("SECURITY & ACCESS")).toBeInTheDocument();
      expect(screen.getByText("VERIFIED SUCCESS")).toBeInTheDocument();
      expect(screen.getByText("BLOCKED / ANOMALIES")).toBeInTheDocument();
    });

    // Events in table
    expect(screen.getByText("CASE_ACCESS_GRANTED")).toBeInTheDocument();
    expect(screen.getByText("ASSESSMENT_STARTED")).toBeInTheDocument();
    expect(screen.getByText(/CHILD:c1111111/i)).toBeInTheDocument();

    // Footer
    expect(screen.getByText(/immutable audit record/i)).toBeInTheDocument();
  });

  it("opens JSON inspector modal when clicking Details", async () => {
    const user = userEvent.setup();

    vi.mocked(identityApi.getAdminAuditEvents).mockResolvedValueOnce({
      items: [
        {
          id: "evt-1",
          actorSubject: "3121f8fe-53ce-4ba8-9999-abcdef123456",
          eventType: "CASE_ACCESS_GRANTED",
          targetType: "CHILD",
          targetId: "c1111111",
          outcome: "SUCCESS",
          detailsJson: '{"childId":"c1111111","permission":"VIEW_CASE"}',
          occurredAt: "2026-11-21T16:23:44Z",
        },
      ],
      page: 0,
      size: 50,
      totalElements: 1,
      totalPages: 1,
    });

    render(<AdminAuditPage />);

    await waitFor(() => {
      expect(screen.getByText("CASE_ACCESS_GRANTED")).toBeInTheDocument();
    });

    const detailsBtn = screen.getByRole("button", { name: "DETAILS" });
    await user.click(detailsBtn);

    // Inspector modal opens
    expect(screen.getByRole("heading", { name: "CASE_ACCESS_GRANTED" })).toBeInTheDocument();
    expect(screen.getByText(/Event Payload JSON:/i)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "CLOSE INSPECTOR" })).toBeInTheDocument();
  });
});
