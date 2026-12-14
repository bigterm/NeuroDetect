export type ReportStatus = "PENDING" | "GENERATING" | "AVAILABLE" | "FAILED";
export type ReportType = "UNREVIEWED_ASSESSMENT_SUMMARY" | "CLINICIAN_REVIEWED_REPORT";

export interface ReportSummary {
  id: string;
  reportReference: string;
  caseId: string;
  caseReference: string;
  assessmentId: string;
  submissionReference: string;
  reportType: ReportType;
  reportVersion: number;
  status: ReportStatus;
  fileSizeBytes?: number | null;
  generatedAt?: string | null;
  createdAt: string;
  errorMessage?: string | null;
}

export interface GenerateReportInput {
  caseId?: string;
  assessmentId?: string;
  reportType?: ReportType;
  language?: string;
}

export class ReportApiError extends Error {
  readonly code: string;
  readonly status: number;

  constructor(code: string, message: string, status: number) {
    super(message);
    this.name = "ReportApiError";
    this.code = code;
    this.status = status;
  }
}

const API_BASE = "/api/reports";

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: {
      Accept: "application/json",
      "Content-Type": "application/json",
      ...init?.headers,
    },
    cache: "no-store",
  });

  if (!response.ok) {
    let code = "REPORT_REQUEST_FAILED";
    let message = `Request to ${path} failed (${response.status})`;
    try {
      const errorJson = await response.json();
      if (errorJson && typeof errorJson === "object") {
        if ("code" in errorJson && typeof errorJson.code === "string") code = errorJson.code;
        if ("message" in errorJson && typeof errorJson.message === "string") message = errorJson.message;
      }
    } catch {
      // Non-JSON error body
    }
    throw new ReportApiError(code, message, response.status);
  }

  if (response.status === 204) return null as T;
  return response.json() as Promise<T>;
}

export const reportApi = {
  generateReport(input: GenerateReportInput): Promise<ReportSummary> {
    return request<ReportSummary>("", {
      method: "POST",
      body: JSON.stringify(input),
    });
  },

  getReport(reportId: string): Promise<ReportSummary> {
    return request<ReportSummary>(`/${reportId}`);
  },

  listAdminReports(): Promise<ReportSummary[]> {
    return request<ReportSummary[]>("/admin");
  },

  getCaseReports(caseId: string): Promise<ReportSummary[]> {
    return request<ReportSummary[]>(`/case/${caseId}`);
  },

  retryReport(reportId: string): Promise<ReportSummary> {
    return request<ReportSummary>(`/${reportId}/retry`, {
      method: "POST",
    });
  },

  getDownloadUrl(reportId: string): string {
    return `${API_BASE}/${reportId}/download`;
  },
};
