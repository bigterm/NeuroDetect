import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { reportApi, ReportApiError } from "./report-client";

describe("ReportApiClient", () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it("generateReport calls POST /api/reports", async () => {
    const mockSummary = {
      id: "rep-1",
      reportReference: "REP-TEST01",
      caseId: "case-1",
      caseReference: "CASE-001",
      assessmentId: "asm-1",
      submissionReference: "SUB-001",
      reportType: "UNREVIEWED_ASSESSMENT_SUMMARY" as const,
      reportVersion: 1,
      status: "AVAILABLE" as const,
      createdAt: "2026-11-20T10:00:00Z",
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => mockSummary,
    } as Response);

    const result = await reportApi.generateReport({
      caseId: "case-1",
      assessmentId: "asm-1",
    });

    expect(result).toEqual(mockSummary);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/reports", {
      method: "POST",
      headers: expect.objectContaining({ "Content-Type": "application/json" }),
      body: JSON.stringify({ caseId: "case-1", assessmentId: "asm-1" }),
      cache: "no-store",
    });
  });

  it("getReport calls /api/reports/:id", async () => {
    const mockSummary = {
      id: "rep-1",
      reportReference: "REP-TEST01",
      status: "AVAILABLE" as const,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockSummary,
    } as Response);

    const result = await reportApi.getReport("rep-1");
    expect(result).toEqual(mockSummary);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/reports/rep-1", expect.any(Object));
  });

  it("getCaseReports calls /api/reports/case/:caseId", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => [],
    } as Response);

    const result = await reportApi.getCaseReports("case-1");
    expect(result).toEqual([]);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/reports/case/case-1", expect.any(Object));
  });

  it("retryReport calls POST /api/reports/:id/retry", async () => {
    const mockSummary = {
      id: "rep-1",
      status: "GENERATING" as const,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockSummary,
    } as Response);

    const result = await reportApi.retryReport("rep-1");
    expect(result).toEqual(mockSummary);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/reports/rep-1/retry", {
      method: "POST",
      headers: expect.objectContaining({ "Content-Type": "application/json" }),
      cache: "no-store",
    });
  });

  it("throws ReportApiError when backend fails", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 403,
      json: async () => ({
        code: "ACCESS_DENIED",
        message: "You are not authorized for this report.",
      }),
    } as Response);

    await expect(reportApi.getReport("rep-1")).rejects.toThrow(ReportApiError);
  });
});
