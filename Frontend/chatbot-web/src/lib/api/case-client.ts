export type CaseStatus =
  | "SUBMITTED"
  | "AWAITING_ASSIGNMENT"
  | "ASSIGNED"
  | "UNDER_REVIEW"
  | "REVIEW_COMPLETED"
  | "CLOSED";

export interface CaseSummary {
  id: string;
  caseReference: string;
  assessmentId: string;
  submissionReference: string;
  childReference?: string | null;
  childDisplayName?: string | null;
  status: CaseStatus;
  createdAt: string;
  updatedAt: string;
  assignedDoctorName?: string | null;
  aiPredictedCategory?: string | null;
  aiConfidence?: number | null;
  asdRating?: number | null;
  adhdRating?: number | null;
  asdAdhdRating?: number | null;
  normalRating?: number | null;
}

export interface CaseStatusHistoryItem {
  id: string;
  caseId: string;
  fromStatus: CaseStatus | null;
  toStatus: CaseStatus;
  changedBy: string;
  reason: string;
  createdAt: string;
}

export interface CaseDetail {
  id: string;
  caseReference: string;
  assessmentId: string;
  submissionReference: string;
  childReference?: string | null;
  caregiverReference?: string | null;
  status: CaseStatus;
  createdAt: string;
  updatedAt: string;
  version: number;
  childDisplayName?: string | null;
  assignedDoctorName?: string | null;
  history: CaseStatusHistoryItem[];
}

export interface PagedResult<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface UpdateCaseStatusInput {
  targetStatus: CaseStatus;
  reason: string;
  expectedVersion: number;
}

export class CaseApiError extends Error {
  readonly code: string;
  readonly status: number;
  readonly technicalDetail?: string;

  constructor(code: string, message: string, status: number, technicalDetail?: string) {
    super(message);
    this.name = "CaseApiError";
    this.code = code;
    this.status = status;
    this.technicalDetail = technicalDetail;
  }
}

export function formatCaseErrorMessage(status: number, code?: string, rawMessage?: string): string {
  if (status === 401 || code === "UNAUTHENTICATED") {
    return "Your session has expired. Please sign in again.";
  }
  if (status === 403 || code === "ACCESS_DENIED" || code === "FORBIDDEN") {
    return "You don't have permission to view these records.";
  }
  if (
    status === 503 ||
    status === 504 ||
    code === "CASE_SERVICE_UNAVAILABLE" ||
    code === "CASE_SERVICE_TIMEOUT" ||
    code === "AUTH_SERVICE_UNAVAILABLE"
  ) {
    return "Patient records are temporarily unavailable. Please try again.";
  }
  if (
    rawMessage &&
    !rawMessage.includes("?") &&
    !rawMessage.includes("failed (") &&
    !rawMessage.includes("Request to") &&
    !rawMessage.includes("http") &&
    !rawMessage.includes("java.") &&
    !rawMessage.includes("SQLException")
  ) {
    return rawMessage;
  }
  return "Unable to load patient records.";
}

const API_BASE = "/api/cases";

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
    let code = "CASE_REQUEST_FAILED";
    let backendMessage: string | undefined;
    try {
      const errorJson = await response.json();
      if (errorJson && typeof errorJson === "object") {
        if ("code" in errorJson && typeof errorJson.code === "string") code = errorJson.code;
        if ("message" in errorJson && typeof errorJson.message === "string") backendMessage = errorJson.message;
        else if ("error" in errorJson && typeof errorJson.error === "string") backendMessage = errorJson.error;
      }
    } catch {
      // Non-JSON error body
    }

    const safeMessage = formatCaseErrorMessage(response.status, code, backendMessage);
    const technicalDetail = `Endpoint: ${path.split("?")[0]}, Status: ${response.status}, Code: ${code}`;

    // Developer diagnostics: logged safely without secrets
    if (typeof window !== "undefined" && process.env.NODE_ENV !== "production") {
      console.warn("[CASE_API_CLIENT_DIAGNOSTICS]", {
        category: "CASE_REGISTRY",
        safeEndpoint: path.split("?")[0] || "/",
        status: response.status,
        code,
        correlationId: response.headers?.get ? response.headers.get("X-Correlation-ID") : undefined,
      });
    }

    throw new CaseApiError(code, safeMessage, response.status, technicalDetail);
  }

  if (response.status === 204) return null as T;
  return response.json() as Promise<T>;
}

export const caseApi = {
  // Parent
  getMyCases(): Promise<CaseSummary[]> {
    return request<CaseSummary[]>("/my");
  },

  // Doctor
  getAssignedCases(): Promise<CaseSummary[]> {
    return request<CaseSummary[]>("/assigned");
  },

  // Admin
  getAdminCases(params?: {
    status?: string;
    search?: string;
    page?: number;
    size?: number;
  }): Promise<PagedResult<CaseSummary>> {
    const searchParams = new URLSearchParams();
    if (params?.status) searchParams.set("status", params.status);
    if (params?.search) searchParams.set("search", params.search);
    if (typeof params?.page === "number") searchParams.set("page", String(params.page));
    if (typeof params?.size === "number") searchParams.set("size", String(params.size));
    const query = searchParams.toString();
    return request<PagedResult<CaseSummary>>(query ? `?${query}` : "");
  },

  // Common Detail & History
  getCaseDetail(caseId: string): Promise<CaseDetail> {
    return request<CaseDetail>(`/${caseId}`);
  },

  getCaseHistory(caseId: string): Promise<CaseStatusHistoryItem[]> {
    return request<CaseStatusHistoryItem[]>(`/${caseId}/history`);
  },

  updateCaseStatus(caseId: string, input: UpdateCaseStatusInput): Promise<CaseDetail> {
    return request<CaseDetail>(`/${caseId}/status`, {
      method: "PATCH",
      body: JSON.stringify(input),
    });
  },
};
