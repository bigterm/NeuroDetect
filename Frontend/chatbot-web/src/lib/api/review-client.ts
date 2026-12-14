export type ReviewStatus =
  | "NOT_STARTED"
  | "IN_PROGRESS"
  | "INFORMATION_REQUESTED"
  | "READY_FOR_APPROVAL"
  | "APPROVED"
  | "RETURNED_FOR_REVISION"
  | "RELEASED";

export interface ReviewHistoryItem {
  id: string;
  action: string;
  actorReference: string;
  timestamp: string;
  details?: string | null;
}

export interface ClinicalReviewSummary {
  id: string;
  caseId: string;
  assessmentId: string;
  doctorReference: string;
  reviewStatus: ReviewStatus;
  version: number;
  createdAt: string;
  updatedAt: string;
  approvedAt?: string | null;
  releasedAt?: string | null;
}

export interface ClinicalReviewDetail {
  id: string;
  caseId: string;
  assessmentId: string;
  doctorReference: string;
  reviewStatus: ReviewStatus;
  version: number;
  createdAt: string;
  updatedAt: string;
  approvedAt?: string | null;
  approvedBy?: string | null;
  releasedAt?: string | null;
  releasedBy?: string | null;
  currentNoteText?: string | null;
  currentNoteUpdatedAt?: string | null;
  history: ReviewHistoryItem[];
}

export interface SaveNotesInput {
  noteText: string;
  expectedVersion?: number;
}

export interface RequestInfoInput {
  reason: string;
  questions?: string[];
  expectedVersion?: number;
}

export interface SubmitReviewInput {
  expectedVersion?: number;
}

export interface ApproveReviewInput {
  comments?: string;
  expectedVersion?: number;
  aiPredictedCategory?: string;
  aiConfidence?: number;
  doctorVerdict?: "CORRECT" | "OVERRIDE";
  doctorVerifiedCategory?: string;
  trainingConsentGranted?: boolean;
  beforePdfRef?: string;
  afterPdfRef?: string;
  topTriggerQuestionIds?: string[];
  redFlagQuestionIds?: string[];
}

export interface ReturnReviewInput {
  reason: string;
  expectedVersion?: number;
}

export interface ReleaseReviewInput {
  expectedVersion?: number;
}

export class ReviewApiError extends Error {
  readonly code: string;
  readonly status: number;

  constructor(code: string, message: string, status: number) {
    super(message);
    this.name = "ReviewApiError";
    this.code = code;
    this.status = status;
  }
}

const API_BASE = "/api/reviews";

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
    let code = "REVIEW_REQUEST_FAILED";
    let message = `Request to ${path} failed (${response.status})`;
    try {
      const errorJson = await response.json();
      if (errorJson && typeof errorJson === "object") {
        if ("code" in errorJson && typeof errorJson.code === "string") code = errorJson.code;
        if ("message" in errorJson && typeof errorJson.message === "string") message = errorJson.message;
      }
    } catch {
      // Fallback message
    }
    throw new ReviewApiError(code, message, response.status);
  }

  return response.json();
}

export async function startReview(caseId: string): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>("", {
    method: "POST",
    body: JSON.stringify({ caseId }),
  });
}

export async function getReview(reviewId: string): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/${encodeURIComponent(reviewId)}`);
}

export async function getReviewByCase(caseId: string): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/case/${encodeURIComponent(caseId)}`);
}

export async function getMyReviews(): Promise<ClinicalReviewSummary[]> {
  return request<ClinicalReviewSummary[]>("/my");
}

export async function saveNotes(reviewId: string, input: SaveNotesInput): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/${encodeURIComponent(reviewId)}/notes`, {
    method: "PUT",
    body: JSON.stringify(input),
  });
}

export async function requestInformation(reviewId: string, input: RequestInfoInput): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/${encodeURIComponent(reviewId)}/request-information`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function submitReview(reviewId: string, input: SubmitReviewInput = {}): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/${encodeURIComponent(reviewId)}/submit`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function approveReview(reviewId: string, input: ApproveReviewInput = {}): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/${encodeURIComponent(reviewId)}/approve`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function returnReview(reviewId: string, input: ReturnReviewInput): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/${encodeURIComponent(reviewId)}/return`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function releaseReview(reviewId: string, input: ReleaseReviewInput = {}): Promise<ClinicalReviewDetail> {
  return request<ClinicalReviewDetail>(`/${encodeURIComponent(reviewId)}/release`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function getReviewHistory(reviewId: string): Promise<ReviewHistoryItem[]> {
  return request<ReviewHistoryItem[]>(`/${encodeURIComponent(reviewId)}/history`);
}

export const reviewApi = {
  startReview,
  getReview,
  getReviewByCase,
  getMyReviews,
  saveNotes,
  requestInformation,
  submitReview,
  approveReview,
  returnReview,
  releaseReview,
  getReviewHistory,
};
