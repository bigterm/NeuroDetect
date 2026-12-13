import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { caseApi, CaseApiError } from "./case-client";

describe("CaseApiClient", () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it("getMyCases calls /api/cases/my", async () => {
    const mockCases = [
      {
        id: "case-1",
        caseReference: "CASE-001",
        assessmentId: "asm-1",
        submissionReference: "SUB-001",
        status: "SUBMITTED" as const,
        createdAt: "2026-11-20T10:00:00Z",
        updatedAt: "2026-11-20T10:00:00Z",
      },
    ];

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockCases,
    } as Response);

    const result = await caseApi.getMyCases();
    expect(result).toEqual(mockCases);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/cases/my", expect.any(Object));
  });

  it("getAssignedCases calls /api/cases/assigned", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => [],
    } as Response);

    const result = await caseApi.getAssignedCases();
    expect(result).toEqual([]);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/cases/assigned", expect.any(Object));
  });

  it("getAdminCases includes search and filter params", async () => {
    const mockPaged = {
      items: [],
      page: 0,
      size: 15,
      totalElements: 0,
      totalPages: 0,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockPaged,
    } as Response);

    const result = await caseApi.getAdminCases({
      status: "SUBMITTED",
      search: "CASE-001",
      page: 1,
      size: 10,
    });

    expect(result).toEqual(mockPaged);
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/cases?status=SUBMITTED&search=CASE-001&page=1&size=10",
      expect.any(Object)
    );
  });

  it("getCaseDetail calls /api/cases/:id", async () => {
    const mockDetail = {
      id: "case-1",
      caseReference: "CASE-001",
      assessmentId: "asm-1",
      submissionReference: "SUB-001",
      status: "AWAITING_ASSIGNMENT" as const,
      createdAt: "2026-11-20T10:00:00Z",
      updatedAt: "2026-11-20T10:00:00Z",
      version: 1,
      history: [],
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDetail,
    } as Response);

    const result = await caseApi.getCaseDetail("case-1");
    expect(result).toEqual(mockDetail);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/cases/case-1", expect.any(Object));
  });

  it("updateCaseStatus calls PATCH /api/cases/:id/status", async () => {
    const mockDetail = {
      id: "case-1",
      caseReference: "CASE-001",
      status: "ASSIGNED" as const,
      version: 2,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDetail,
    } as Response);

    const result = await caseApi.updateCaseStatus("case-1", {
      targetStatus: "ASSIGNED",
      reason: "Assigned by admin",
      expectedVersion: 1,
    });

    expect(result).toEqual(mockDetail);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/cases/case-1/status", {
      method: "PATCH",
      headers: expect.objectContaining({
        "Content-Type": "application/json",
      }),
      body: JSON.stringify({
        targetStatus: "ASSIGNED",
        reason: "Assigned by admin",
        expectedVersion: 1,
      }),
      cache: "no-store",
    });
  });

  it("throws CaseApiError on upstream failure", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 409,
      json: async () => ({
        code: "OPTIMISTIC_LOCK_CONFLICT",
        message: "The case was modified by another transaction.",
      }),
    } as Response);

    await expect(
      caseApi.updateCaseStatus("case-1", {
        targetStatus: "CLOSED",
        reason: "Duplicate case",
        expectedVersion: 1,
      })
    ).rejects.toThrow(CaseApiError);
  });
});
