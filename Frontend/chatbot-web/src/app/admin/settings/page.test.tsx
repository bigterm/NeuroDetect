import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminSettingsPage from "./page";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getActiveConsentVersion: vi.fn(),
  },
}));

describe("AdminSettingsPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders the refined header, 4 KPI cards, profile form, toggles, and compliance notice", async () => {
    vi.mocked(identityApi.getActiveConsentVersion).mockResolvedValueOnce({
      id: "consent-v1",
      code: "ND-CONSENT-2026-V1",
      version: 1,
      title: "Parental Screening Protocol",
      content: "Statutory Consent Content",
      effectiveAt: "2026-01-01T00:00:00Z",
    });

    render(<AdminSettingsPage />);

    await waitFor(() => {
      expect(screen.getByText(/ND-CONSENT-2026-V1/i)).toBeInTheDocument();
    });

    // Header & Save Action
    expect(screen.getByRole("heading", { name: "SYSTEM / SETTINGS" })).toBeInTheDocument();
    expect(screen.getByText("SYSTEM // CONFIGURATION")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /save system configuration settings/i })).toBeInTheDocument();

    // 4 KPI Status Cards
    expect(screen.getByText("SECURITY TIER")).toBeInTheDocument();
    expect(screen.getByText("REGULATORY PROTOCOL")).toBeInTheDocument();
    expect(screen.getByText("SESSION TIMEOUT")).toBeInTheDocument();
    expect(screen.getByText("AUDIT RETENTION")).toBeInTheDocument();

    // Institutional Profile Inputs
    expect(screen.getByLabelText(/Healthcare Institution Name/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Administrative IT Contact Email/i)).toBeInTheDocument();

    // Operational Controls & Toggles
    expect(screen.getByText("AUTOMATED CLINICAL ASSIGNMENT")).toBeInTheDocument();
    expect(screen.getByText("PRECLINICAL AI DECISION SUPPORT")).toBeInTheDocument();
    expect(screen.getByText("STRICT TWO-FACTOR (MFA) ENFORCEMENT")).toBeInTheDocument();
    expect(screen.getByText("REAL-TIME AUDIT TELEMETRY")).toBeInTheDocument();
    expect(screen.getByText("MAINTENANCE / READ-ONLY GUARD")).toBeInTheDocument();

    // Regulatory Notice
    expect(screen.getByText("PRECLINICAL REGULATORY COMPLIANCE")).toBeInTheDocument();
    expect(screen.getByText(/NeuroDetect \/ NeuroAI is an experimental clinical decision-support/i)).toBeInTheDocument();
  });

  it("shows confirmation banner when saving settings", async () => {
    const user = userEvent.setup();

    vi.mocked(identityApi.getActiveConsentVersion).mockResolvedValueOnce({
      id: "consent-v1",
      code: "ND-CONSENT-2026-V1",
      version: 1,
      title: "Parental Screening Protocol",
      content: "Statutory Consent Content",
      effectiveAt: "2026-01-01T00:00:00Z",
    });

    render(<AdminSettingsPage />);

    const saveBtn = screen.getByRole("button", { name: /save system configuration settings/i });
    await user.click(saveBtn);

    expect(screen.getByText(/Institutional configuration preferences updated successfully/i)).toBeInTheDocument();
  });
});
