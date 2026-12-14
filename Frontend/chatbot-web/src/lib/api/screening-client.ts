export interface ScreeningSession {
  id: string;
  patientId: string;
  status: string;
  currentQuestionId?: string | null;
  currentQuestionnaireCode?: string | null;
  currentQuestionnaireVersion?: number | null;
  answeredCount: number;
  startedAt: string;
  completedAt?: string | null;
  lastActivityAt?: string | null;
}

export interface NextQuestionData {
  sessionId: string;
  status: string;
  decisionType: string;
  questionId?: string | null;
  questionnaireCode?: string | null;
  questionnaireVersion?: number;
  questionText?: string | null;
  responseFormat?: string | null;
  options: string[];
  isCompleted: boolean;
}

export interface ScreeningResponseItem {
  id: string;
  sessionId: string;
  questionId: string;
  questionnaireCode: string;
  questionnaireVersion: number;
  questionText?: string | null;
  answerStatus: string;
  answerValue?: string | null;
  originalResponseText?: string | null;
  answeredAt: string;
}

export interface ScreeningResultData {
  id: string;
  sessionId: string;
  scoringVersion: string;
  score?: number | null;
  interpretation: string;
  clinicalSummary: string;
  domainScoresJson?: string | null;
  clinicianReviewStatus: string;
  completedAt: string;
  disclaimer: string;
}

export interface DoctorReviewRecord {
  id: string;
  doctorReference: string;
  doctorName?: string | null;
  clinicalNotes: string;
  reviewDecision: string;
  reviewedAt: string;
}

export interface NormalizedModalityOutput {
  modality: string;
  modelVersion: string;
  status: string;
  outputs: Record<string, unknown>;
  limitations: string[];
  processedAt: string;
}

export interface MultimodalAssessmentOverview {
  assessmentId: string;
  patientId: string;
  questionnaireCode: string;
  questionnaireVersion: number;
  assessmentStatus: string;
  modalities: NormalizedModalityOutput[];
  hasCombinedRiskScore: boolean;
  combinedRiskScore?: number | null;
  combinedInterpretation: string;
  clinicalDisclaimer: string;
  generatedAt: string;
}

export interface AdaptiveBeliefState {
  asdProbability: number;
  adhdProbability: number;
  asdAdhdProbability: number;
  healthyProbability: number;
  leadingCategory: string;
  confidence: number;
  topTwoMargin: number;
  entropy: number;
  answeredCount: number;
  uncertainCount: number;
  uncertainRatio: number;
  redFlagCount: number;
  redFlagQuestionIds: string[];
  activePathway: string;
  categorySwitched: boolean;
  sufficientToStop: boolean;
  stoppingReason?: string | null;
  topTriggerQuestionIds: string[];
  asdRating?: number;
  adhdRating?: number;
  asdAdhdRating?: number;
  normalRating?: number;
  aiPredictedCategory?: string | null;
  aiModelVersion?: string | null;
  aiRationale?: string | null;
}

export interface DoctorScreeningReviewDetail {
  sessionId: string;
  patientId: string;
  status: string;
  startedAt: string;
  completedAt?: string | null;
  questionnaireCode?: string | null;
  questionnaireVersion?: number | null;
  result: ScreeningResultData;
  responses: ScreeningResponseItem[];
  reviews: DoctorReviewRecord[];
}

export interface StartScreeningInput {
  patientId: string;
  questionnaireCode?: string;
  questionnaireVersion?: number;
  respondentType?: string;
  ageMonths?: number;
  district?: string;
  presentingConcerns?: string[];
}

export interface SubmitResponseInput {
  answerValue: string;
  originalResponseText?: string;
  answerSource?: string;
  idempotencyKey?: string;
}

export interface DoctorReviewInput {
  clinicalNotes: string;
  reviewDecision: "CONFIRMED_SCREENING" | "FURTHER_EVALUATION_NEEDED" | "INCONCLUSIVE" | "DRAFT_SAVED";
  doctorName?: string;
}

export class ScreeningApiError extends Error {
  readonly code: string;
  readonly status: number;

  constructor(code: string, message: string, status: number) {
    super(message);
    this.name = "ScreeningApiError";
    this.code = code;
    this.status = status;
  }
}

const API_BASE = "/api/screenings";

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
    let code = "SCREENING_REQUEST_FAILED";
    let message = `Request to ${path} failed (${response.status})`;
    try {
      const errorJson = await response.json();
      if (errorJson && typeof errorJson === "object") {
        if ("code" in errorJson && typeof errorJson.code === "string") code = errorJson.code;
        if ("message" in errorJson && typeof errorJson.message === "string") message = errorJson.message;
      }
    } catch {
      // Fallback
    }
    throw new ScreeningApiError(code, message, response.status);
  }

  return response.json();
}

export async function startSession(input: StartScreeningInput): Promise<ScreeningSession> {
  return request<ScreeningSession>("/sessions", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function getSession(id: string): Promise<ScreeningSession> {
  return request<ScreeningSession>(`/sessions/${encodeURIComponent(id)}`);
}

export async function getNextQuestion(id: string): Promise<NextQuestionData> {
  return request<NextQuestionData>(`/sessions/${encodeURIComponent(id)}/next-question`);
}

export async function saveResponse(
  id: string,
  questionId: string,
  input: SubmitResponseInput,
): Promise<ScreeningResponseItem> {
  return request<ScreeningResponseItem>(
    `/sessions/${encodeURIComponent(id)}/responses/${encodeURIComponent(questionId)}`,
    {
      method: "PUT",
      body: JSON.stringify(input),
    },
  );
}

export async function completeSession(id: string): Promise<ScreeningResultData> {
  return request<ScreeningResultData>(`/sessions/${encodeURIComponent(id)}/complete`, {
    method: "POST",
  });
}

export async function getResult(id: string): Promise<ScreeningResultData> {
  return request<ScreeningResultData>(`/sessions/${encodeURIComponent(id)}/result`);
}

export async function getMultimodalOverview(id: string): Promise<MultimodalAssessmentOverview> {
  return request<MultimodalAssessmentOverview>(`/sessions/${encodeURIComponent(id)}/multimodal`);
}

// Doctor APIs
export async function getDoctorPatientScreenings(patientId: string): Promise<ScreeningSession[]> {
  return request<ScreeningSession[]>(`/doctor/patients/${encodeURIComponent(patientId)}/screenings`);
}

export async function getDoctorScreeningReview(sessionId: string): Promise<DoctorScreeningReviewDetail> {
  return request<DoctorScreeningReviewDetail>(`/doctor/screenings/${encodeURIComponent(sessionId)}/review`);
}

export async function getAdaptiveState(assessmentId: string): Promise<AdaptiveBeliefState> {
  return request<AdaptiveBeliefState>(`/assessments/${encodeURIComponent(assessmentId)}/adaptive-state`);
}

export async function getDoctorMultimodalOverview(sessionId: string): Promise<MultimodalAssessmentOverview> {
  return request<MultimodalAssessmentOverview>(`/doctor/screenings/${encodeURIComponent(sessionId)}/multimodal`);
}

export async function submitDoctorScreeningReview(
  sessionId: string,
  input: DoctorReviewInput,
): Promise<DoctorScreeningReviewDetail> {
  return request<DoctorScreeningReviewDetail>(
    `/doctor/screenings/${encodeURIComponent(sessionId)}/review`,
    {
      method: "POST",
      body: JSON.stringify(input),
    },
  );
}

export const screeningApi = {
  startSession,
  getSession,
  getNextQuestion,
  saveResponse,
  completeSession,
  getResult,
  getMultimodalOverview,
  getDoctorPatientScreenings,
  getDoctorScreeningReview,
  getAdaptiveState,
  getDoctorMultimodalOverview,
  submitDoctorScreeningReview,
};
