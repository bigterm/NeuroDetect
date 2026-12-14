import { act, cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { Suspense } from "react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import DoctorReviewConsolePage from "./page";
import { reviewApi } from "@/lib/api/review-client";
import { screeningApi } from "@/lib/api/screening-client";

vi.mock("next/navigation", () => ({
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
}));

vi.mock("@/lib/api/review-client", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/lib/api/review-client")>();
  return {
    ...actual,
    reviewApi: {
      ...actual.reviewApi,
      getReview: vi.fn(),
      approveReview: vi.fn(),
    },
  };
});

vi.mock("@/lib/api/report-client", () => ({
  reportApi: {
    getCaseReports: vi.fn().mockResolvedValue([]),
    getDownloadUrl: vi.fn((id: string) => `/api/reports/${id}/download`),
  },
}));

vi.mock("@/lib/api/screening-client", () => ({
  screeningApi: {
    getAdaptiveState: vi.fn(),
  },
}));

describe("DoctorReviewConsolePage AI Verdict & Override Controls", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  it("displays AI preliminary hypothesis and submits OVERRIDE with DPDP training consent", async () => {
    vi.mocked(reviewApi.getReview).mockResolvedValueOnce({
      id: "rev-1",
      caseId: "case-1",
      assessmentId: "asm-1",
      doctorReference: "doc-1",
      reviewStatus: "READY_FOR_APPROVAL",
      version: 2,
      createdAt: "2026-12-14T06:00:00Z",
      updatedAt: "2026-12-14T06:00:00Z",
      currentNoteText: "Observed combined social and attention dysregulation.",
      history: [],
    });

    vi.mocked(screeningApi.getAdaptiveState).mockResolvedValueOnce({
      asdProbability: 0.78,
      adhdProbability: 0.12,
      asdAdhdProbability: 0.08,
      healthyProbability: 0.02,
      leadingCategory: "ASD",
      confidence: 0.78,
      topTwoMargin: 0.66,
      entropy: 0.42,
      answeredCount: 14,
      uncertainCount: 1,
      uncertainRatio: 0.07,
      redFlagCount: 1,
      redFlagQuestionIds: ["COM-010"],
      activePathway: "ASD",
      categorySwitched: false,
      sufficientToStop: true,
      stoppingReason: "HIGH_CONFIDENCE",
      topTriggerQuestionIds: ["ASD-001", "COM-010"],
    });

    vi.mocked(reviewApi.approveReview).mockResolvedValueOnce({
      id: "rev-1",
      caseId: "case-1",
      assessmentId: "asm-1",
      doctorReference: "doc-1",
      reviewStatus: "APPROVED",
      version: 3,
      createdAt: "2026-12-14T06:00:00Z",
      updatedAt: "2026-12-14T06:05:00Z",
      approvedAt: "2026-12-14T06:05:00Z",
      approvedBy: "doc-1",
      currentNoteText: "Observed combined social and attention dysregulation.",
      history: [],
    });

    const paramsPromise = Promise.resolve({ reviewId: "rev-1" });
    await act(async () => {
      render(
        <Suspense fallback={<div>loading</div>}>
          <DoctorReviewConsolePage params={paramsPromise} />
        </Suspense>,
      );
      await paramsPromise;
    });

    await waitFor(() => {
      expect(screen.getByText("AI PRELIMINARY HYPOTHESIS")).toBeInTheDocument();
      expect(screen.getByText("78% CONF")).toBeInTheDocument();
    });

    fireEvent.click(screen.getByText(/OVERRIDE AI VERDICT/i));
    fireEvent.change(screen.getByLabelText("DOCTOR VERIFIED CATEGORY *"), {
      target: { value: "ASD_ADHD" },
    });
    fireEvent.change(screen.getByLabelText("APPROVAL SIGN-OFF COMMENTS"), {
      target: { value: "Combined traits present across settings." },
    });
    fireEvent.click(screen.getByRole("checkbox"));
    fireEvent.click(screen.getByRole("button", { name: /CONFIRM OVERRIDE & SIGN/i }));
    fireEvent.click(screen.getByRole("button", { name: /CONFIRM APPROVAL/i }));

    await waitFor(() => {
      expect(reviewApi.approveReview).toHaveBeenCalledWith("rev-1", {
        comments: "Combined traits present across settings.",
        expectedVersion: 2,
        aiPredictedCategory: "ASD",
        aiConfidence: 0.78,
        doctorVerdict: "OVERRIDE",
        doctorVerifiedCategory: "ASD_ADHD",
        trainingConsentGranted: true,
        topTriggerQuestionIds: ["ASD-001", "COM-010"],
        redFlagQuestionIds: ["COM-010"],
      });
    });
  });
});
