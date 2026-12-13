import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminAiModelsPage from "./page";

describe("AdminAiModelsPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
    global.fetch = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({
        status: "OPERATIONAL",
        servicesCount: 9,
        onlineCount: 9,
        services: [
          { name: "conversation-service", role: "core", status: "UP", statusCode: 200, latencyMs: 18 },
          { name: "speech-to-text-whisper", role: "ai", status: "UP", statusCode: 200, latencyMs: 15 },
          { name: "text-to-speech-kokoro", role: "ai", status: "UP", statusCode: 200, latencyMs: 14 },
          { name: "assessment-service", role: "core", status: "UP", statusCode: 200, latencyMs: 20 },
        ],
      }),
    } as any);
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it("renders the header, 4 KPI cards, and all configured AI model cards", async () => {
    render(<AdminAiModelsPage />);

    // Header
    expect(screen.getByRole("heading", { name: "AI / MODELS" })).toBeInTheDocument();
    expect(screen.getByText("AI & RESEARCH // MODEL OPERATIONS")).toBeInTheDocument();

    // 4 KPI Summary Cards
    await waitFor(() => {
      expect(screen.getByText("CONFIGURED AI RUNTIMES")).toBeInTheDocument();
      expect(screen.getByText("OPERATIONAL INFERENCE")).toBeInTheDocument();
      expect(screen.getByText("OFFLINE / UNREACHABLE")).toBeInTheDocument();
      expect(screen.getByText("AVERAGE INFERENCE LATENCY")).toBeInTheDocument();
    });

    // Configured model names
    expect(screen.getByText("Conversational Screening Dialogue Engine")).toBeInTheDocument();
    expect(screen.getByText("Whisper Speech-to-Text (STT)")).toBeInTheDocument();
    expect(screen.getByText("Kokoro Text-to-Speech (TTS)")).toBeInTheDocument();
    expect(screen.getByText("Multimodal Developmental Feature Pipeline")).toBeInTheDocument();
  });

  it("triggers health refresh when clicking the action button", async () => {
    const user = userEvent.setup();
    render(<AdminAiModelsPage />);

    const refreshBtn = await screen.findByRole("button", { name: /REFRESH TELEMETRY/i });
    expect(refreshBtn).toBeInTheDocument();

    await user.click(refreshBtn);
    expect(global.fetch).toHaveBeenCalledWith("/api/admin/health", { cache: "no-store" });
  });
});
