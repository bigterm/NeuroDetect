import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminAiModelsPage from "./page";

const MOCK_OVERVIEW = {
  liveModel: {
    id: "11111111-1111-1111-1111-111111111111",
    modelTag: "qwen3:4b",
    baseModel: "qwen3:4b",
    role: "LIVE",
    status: "READY",
    accuracyScore: 0.81,
    asdAdhdF1: 0.76,
    hindiParityScore: 0.84,
    safetyGatePassed: true,
    trainingSamplesCount: 0,
    notes: "Baseline model",
    createdBy: "SYSTEM_BOOTSTRAP",
    createdAt: "2026-12-14T00:00:00Z",
    promotedAt: "2026-12-14T00:00:00Z",
  },
  shadowModel: null,
  totalDatasets: 1,
  totalTrainingRecords: 42,
  totalDoctorFeedbackCases: 4,
  doctorOverrideCount: 1,
  doctorAgreementRate: 0.75,
  pendingConsentVerifiedCases: 2,
  activeTrainingJobs: 0,
  versions: [
    {
      id: "11111111-1111-1111-1111-111111111111",
      modelTag: "qwen3:4b",
      baseModel: "qwen3:4b",
      role: "LIVE",
      status: "READY",
      accuracyScore: 0.81,
      asdAdhdF1: 0.76,
      hindiParityScore: 0.84,
      safetyGatePassed: true,
      trainingSamplesCount: 0,
      notes: "Baseline model",
      createdBy: "SYSTEM_BOOTSTRAP",
      createdAt: "2026-12-14T00:00:00Z",
      promotedAt: "2026-12-14T00:00:00Z",
    },
  ],
  datasets: [
    {
      id: "22222222-2222-2222-2222-222222222222",
      name: "casst-sft-v1.jsonl",
      sourceType: "ADMIN_JSONL_UPLOAD",
      format: "SFT_JSONL",
      recordCount: 42,
      validRecordCount: 42,
      piiScrubbed: true,
      consentVerified: true,
      validationStatus: "VALIDATED",
      sha256: "abc123",
      uploadedBy: "admin",
      createdAt: "2026-12-14T00:00:00Z",
    },
  ],
  jobs: [],
  recentFeedback: [],
};

describe("AdminAiModelsPage Qwen Fine-Tuning Studio", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    global.fetch = vi.fn().mockImplementation(async (url: string) => {
      if (String(url).includes("/api/ai-models/overview")) {
        return {
          ok: true,
          status: 200,
          text: async () => JSON.stringify(MOCK_OVERVIEW),
        };
      }
      return {
        ok: true,
        status: 200,
        text: async () => JSON.stringify({ unreadCount: 0 }),
      };
    }) as any;
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it("renders the live serving model, KPI cards, JSONL upload, and fine-tuning controls", async () => {
    render(<AdminAiModelsPage />);

    expect(screen.getByRole("heading", { name: "AI / MODELS & QWEN TRAINING" })).toBeInTheDocument();
    expect(screen.getByText("AI & RESEARCH // ZERO-DOWNTIME FINE-TUNING")).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("LIVE SERVING MODEL")).toBeInTheDocument();
      expect(screen.getByText("DOCTOR AGREEMENT RATE")).toBeInTheDocument();
      expect(screen.getByText("75%")).toBeInTheDocument();
      expect(screen.getByText("casst-sft-v1.jsonl")).toBeInTheDocument();
    });

    expect(screen.getByRole("button", { name: /UPLOAD & VALIDATE JSONL/i })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /START FINE-TUNING JOB/i })).toBeInTheDocument();
  });

  it("refreshes AI model overview when clicking REFRESH", async () => {
    const user = userEvent.setup();
    render(<AdminAiModelsPage />);

    const refreshBtn = await screen.findByRole("button", { name: /^REFRESH$/i });
    await user.click(refreshBtn);

    expect(global.fetch).toHaveBeenCalledWith(
      "/api/ai-models/overview",
      expect.objectContaining({ cache: "no-store" }),
    );
  });
});
