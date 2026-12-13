import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { reviewApi, ReviewApiError } from "./review-client";

describe("ReviewApiClient", () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it("startReview calls POST /api/reviews", async () => {
    const mockDetail = {
      id: "rev-1",
      caseId: "case-1",
      assessmentId: "asm-1",
      doctorReference: "doc-1",
      reviewStatus: "IN_PROGRESS" as const,
      version: 0,
      createdAt: "2026-11-20T10:00:00Z",
      updatedAt: "2026-11-20T10:00:00Z",
      history: [],
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDetail,
    } as Response);

    const result = await reviewApi.startReview("case-1");
    expect(result).toEqual(mockDetail);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/reviews", {
      method: "POST",
      headers: expect.objectContaining({ "Content-Type": "application/json" }),
      body: JSON.stringify({ caseId: "case-1" }),
      cache: "no-store",
    });
  });

  it("saveNotes calls PUT /api/reviews/:id/notes", async () => {
    const mockDetail = {
      id: "rev-1",
      currentNoteText: "Saved observation note.",
      version: 1,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDetail,
    } as Response);

    const result = await reviewApi.saveNotes("rev-1", {
      noteText: "Saved observation note.",
      expectedVersion: 0,
    });

    expect(result).toEqual(mockDetail);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/reviews/rev-1/notes", {
      method: "PUT",
      headers: expect.objectContaining({ "Content-Type": "application/json" }),
      body: JSON.stringify({ noteText: "Saved observation note.", expectedVersion: 0 }),
      cache: "no-store",
    });
  });

  it("approveReview calls POST /api/reviews/:id/approve", async () => {
    const mockDetail = {
      id: "rev-1",
      reviewStatus: "APPROVED" as const,
      approvedAt: "2026-11-20T10:30:00Z",
      approvedBy: "doc-1",
      version: 2,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDetail,
    } as Response);

    const result = await reviewApi.approveReview("rev-1", { comments: "Verified", expectedVersion: 1 });
    expect(result).toEqual(mockDetail);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/reviews/rev-1/approve", expect.any(Object));
  });

  it("throws ReviewApiError on failure response", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 409,
      json: async () => ({
        code: "INVALID_STATE_TRANSITION",
        message: "Only READY_FOR_APPROVAL reviews can be approved.",
      }),
    } as Response);

    await expect(reviewApi.approveReview("rev-1")).rejects.toThrow(ReviewApiError);
  });
});
