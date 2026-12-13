export interface QuestionnaireSummary {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  category: "ASD" | "ADHD" | "COMBINED";
  minimumAgeMonths?: number | null;
  maximumAgeMonths?: number | null;
  publishedVersion: number;
}

export interface QuestionnaireMetadata {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  category: "ASD" | "ADHD" | "COMBINED";
  respondentType: string;
  minimumAgeMonths?: number | null;
  maximumAgeMonths?: number | null;
  publishedVersion?: number | null;
}

export interface AdminQuestionnaireSummary {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  category: "ASD" | "ADHD" | "COMBINED";
  respondentType: string;
  minimumAgeMonths?: number | null;
  maximumAgeMonths?: number | null;
  latestVersion: number;
  latestVersionStatus?: "DRAFT" | "IN_REVIEW" | "PUBLISHED" | "ARCHIVED" | null;
  publishedVersion?: number | null;
  updatedAt: string;
}

export interface VersionSummary {
  id: string;
  versionNumber: number;
  status: "DRAFT" | "IN_REVIEW" | "PUBLISHED" | "ARCHIVED";
  publishedAt?: string | null;
  createdAt: string;
  notes?: string | null;
  questionCount: number;
  scoringConfig?: string | null;
}

export interface AdminQuestionnaireDetail {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  category: "ASD" | "ADHD" | "COMBINED";
  respondentType: string;
  minimumAgeMonths?: number | null;
  maximumAgeMonths?: number | null;
  createdAt: string;
  updatedAt: string;
  versions: VersionSummary[];
}

export interface AdminQuestionDetail {
  id: string;
  canonicalQuestionId: string;
  sourceQuestionNumber: number;
  sourceDocument: string;
  originalText: string;
  sourceLanguage: string;
  displayOrder: number;
  primaryDomain?: string | null;
  responseFormat?: string | null;
  questionType: string;
  allowedResponses?: string | null;
  branchingRules?: string | null;
  scoringRules?: string | null;
  required: boolean;
  clinicalReviewStatus: "DRAFT" | "PENDING_REVIEW" | "APPROVED" | "REJECTED";
  createdAt: string;
  hindiText?: string | null;
  hinglishText?: string | null;
  voiceReadableText?: string | null;
  approvedHelpText?: string | null;
}

export interface CreateQuestionnaireInput {
  code: string;
  name: string;
  description?: string;
  category: "ASD" | "ADHD" | "COMBINED";
  respondentType: "CAREGIVER";
  minimumAgeMonths?: number;
  maximumAgeMonths?: number;
  initialNotes?: string;
  scoringConfig?: string;
}

export interface CreateVersionInput {
  notes?: string;
  scoringConfig?: string;
  copyFromPrevious?: boolean;
}

export interface CreateQuestionInput {
  canonicalQuestionId: string;
  sourceQuestionNumber?: number;
  sourceDocument?: string;
  originalText: string;
  sourceLanguage?: string;
  displayOrder: number;
  primaryDomain?: string;
  responseFormat?: string;
  questionType?: string;
  allowedResponses?: string;
  branchingRules?: string;
  scoringRules?: string;
  required?: boolean;
  autoApprove?: boolean;
}

export class QuestionnaireApiError extends Error {
  readonly code: string;
  readonly status: number;

  constructor(code: string, message: string, status: number) {
    super(message);
    this.name = "QuestionnaireApiError";
    this.code = code;
    this.status = status;
  }
}

const API_BASE = "/api/questionnaires";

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
    let code = "QUESTIONNAIRE_REQUEST_FAILED";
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
    throw new QuestionnaireApiError(code, message, response.status);
  }

  return response.json();
}

export async function listQuestionnaires(): Promise<QuestionnaireSummary[]> {
  return request<QuestionnaireSummary[]>("");
}

export async function getQuestionnaire(id: string): Promise<QuestionnaireMetadata> {
  return request<QuestionnaireMetadata>(`/${encodeURIComponent(id)}`);
}

// Admin APIs
export async function adminListQuestionnaires(): Promise<AdminQuestionnaireSummary[]> {
  return request<AdminQuestionnaireSummary[]>("/admin/questionnaires");
}

export async function adminGetQuestionnaire(id: string): Promise<AdminQuestionnaireDetail> {
  return request<AdminQuestionnaireDetail>(`/admin/questionnaires/${encodeURIComponent(id)}`);
}

export async function adminCreateQuestionnaire(input: CreateQuestionnaireInput): Promise<AdminQuestionnaireDetail> {
  return request<AdminQuestionnaireDetail>("/admin/questionnaires", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function adminCreateVersion(id: string, input: CreateVersionInput): Promise<AdminQuestionnaireDetail> {
  return request<AdminQuestionnaireDetail>(`/admin/questionnaires/${encodeURIComponent(id)}/versions`, {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function adminListQuestions(id: string, versionId: string): Promise<AdminQuestionDetail[]> {
  return request<AdminQuestionDetail[]>(
    `/admin/questionnaires/${encodeURIComponent(id)}/versions/${encodeURIComponent(versionId)}/questions`,
  );
}

export async function adminAddQuestion(
  id: string,
  versionId: string,
  input: CreateQuestionInput,
): Promise<AdminQuestionDetail> {
  return request<AdminQuestionDetail>(
    `/admin/questionnaires/${encodeURIComponent(id)}/versions/${encodeURIComponent(versionId)}/questions`,
    {
      method: "POST",
      body: JSON.stringify(input),
    },
  );
}

export async function adminApproveQuestion(
  id: string,
  versionId: string,
  questionId: string,
): Promise<AdminQuestionDetail> {
  return request<AdminQuestionDetail>(
    `/admin/questionnaires/${encodeURIComponent(id)}/versions/${encodeURIComponent(versionId)}/questions/${encodeURIComponent(questionId)}/approve`,
    {
      method: "PUT",
    },
  );
}

export async function adminPublishVersion(id: string, versionId: string): Promise<AdminQuestionnaireDetail> {
  return request<AdminQuestionnaireDetail>(
    `/admin/questionnaires/${encodeURIComponent(id)}/versions/${encodeURIComponent(versionId)}/publish`,
    {
      method: "PUT",
    },
  );
}

export async function adminArchiveVersion(id: string, versionId: string): Promise<AdminQuestionnaireDetail> {
  return request<AdminQuestionnaireDetail>(
    `/admin/questionnaires/${encodeURIComponent(id)}/versions/${encodeURIComponent(versionId)}/archive`,
    {
      method: "PUT",
    },
  );
}

// ==========================================
// Admin Question Bank Models & API
// ==========================================

export interface AdminOptionDto {
  code: string;
  englishLabel: string;
  hindiLabel?: string | null;
  hinglishLabel?: string | null;
  order: number;
}

export interface AdminQuestionRow {
  id: string;
  canonicalQuestionId: string;
  canonicalAlias?: string | null;
  category: "ASD" | "ADHD" | "COMBINED" | string;
  primaryDomain?: string | null;
  sourcePage?: string | null;
  sourceDocument?: string | null;
  displayOrder: number;
  previewText?: string | null;
  englishText: string;
  hindiText?: string | null;
  hinglishText?: string | null;
  approvedHelpText?: string | null;
  optionsCount: number;
  options: AdminOptionDto[];
  status: "PUBLISHED" | "DRAFT" | "ARCHIVED" | string;
  clinicalReviewStatus?: string | null;
  updatedAt: string;
}

export interface AdminQuestionMetrics {
  totalQuestions: number;
  asdQuestions: number;
  adhdQuestions: number;
  commonQuestions: number;
  publishedQuestions: number;
  archivedQuestions: number;
}

export interface AdminQuestionPage {
  content: AdminQuestionRow[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
  metrics: AdminQuestionMetrics;
}

export interface CreateAdminOptionRequest {
  code: string;
  englishLabel: string;
  hindiLabel?: string;
  hinglishLabel?: string;
  order: number;
}

export interface CreateAdminQuestionRequest {
  category: string;
  canonicalQuestionId?: string;
  primaryDomain?: string;
  sourcePage?: string;
  sourceDocument?: string;
  questionType?: string;
  englishText: string;
  englishHelp?: string;
  hindiText?: string;
  hindiHelp?: string;
  hinglishText?: string;
  hinglishHelp?: string;
  options?: CreateAdminOptionRequest[];
  status?: string;
}

export interface UpdateAdminQuestionRequest {
  primaryDomain?: string;
  sourcePage?: string;
  englishText: string;
  englishHelp?: string;
  hindiText?: string;
  hindiHelp?: string;
  hinglishText?: string;
  hinglishHelp?: string;
  options?: CreateAdminOptionRequest[];
  status?: string;
}

export interface ExportPdfFilter {
  category?: string;
  language?: string;
  status?: string;
  scope?: string;
}

export async function adminListQuestionBank(params?: {
  page?: number;
  size?: number;
  search?: string;
  category?: string;
  domain?: string;
  status?: string;
  language?: string;
}): Promise<AdminQuestionPage> {
  const query = new URLSearchParams();
  if (params?.page !== undefined) query.set("page", String(params.page));
  if (params?.size !== undefined) query.set("size", String(params.size));
  if (params?.search) query.set("search", params.search);
  if (params?.category) query.set("category", params.category);
  if (params?.domain) query.set("domain", params.domain);
  if (params?.status) query.set("status", params.status);
  if (params?.language) query.set("language", params.language);
  const qStr = query.toString();
  return request<AdminQuestionPage>(`/admin/questions${qStr ? `?${qStr}` : ""}`);
}

export async function adminGetQuestionBankMetrics(): Promise<AdminQuestionMetrics> {
  return request<AdminQuestionMetrics>("/admin/questions/metrics");
}

export async function adminGetQuestionBankItem(id: string): Promise<AdminQuestionRow> {
  return request<AdminQuestionRow>(`/admin/questions/${encodeURIComponent(id)}`);
}

export async function adminCreateQuestionBankItem(input: CreateAdminQuestionRequest): Promise<AdminQuestionRow> {
  return request<AdminQuestionRow>("/admin/questions", {
    method: "POST",
    body: JSON.stringify(input),
  });
}

export async function adminUpdateQuestionBankItem(
  id: string,
  input: UpdateAdminQuestionRequest,
): Promise<AdminQuestionRow> {
  return request<AdminQuestionRow>(`/admin/questions/${encodeURIComponent(id)}`, {
    method: "PUT",
    body: JSON.stringify(input),
  });
}

export async function adminArchiveQuestionBankItem(id: string): Promise<AdminQuestionRow> {
  return request<AdminQuestionRow>(`/admin/questions/${encodeURIComponent(id)}/archive`, {
    method: "POST",
  });
}

export async function adminRestoreQuestionBankItem(id: string): Promise<AdminQuestionRow> {
  return request<AdminQuestionRow>(`/admin/questions/${encodeURIComponent(id)}/restore`, {
    method: "POST",
  });
}

export async function adminDeleteQuestionBankItem(id: string): Promise<void> {
  return request<void>(`/admin/questions/${encodeURIComponent(id)}`, {
    method: "DELETE",
  });
}

export async function adminPublishQuestionBankItem(id: string): Promise<AdminQuestionRow> {
  return request<AdminQuestionRow>(`/admin/questions/${encodeURIComponent(id)}/publish`, {
    method: "POST",
  });
}

export async function adminExportQuestionBankItems(filter: ExportPdfFilter): Promise<AdminQuestionRow[]> {
  return request<AdminQuestionRow[]>("/admin/questions/export", {
    method: "POST",
    body: JSON.stringify(filter),
  });
}

export const questionnaireApi = {
  listQuestionnaires,
  getQuestionnaire,
  adminListQuestionnaires,
  adminGetQuestionnaire,
  adminCreateQuestionnaire,
  adminCreateVersion,
  adminListQuestions,
  adminAddQuestion,
  adminApproveQuestion,
  adminPublishVersion,
  adminArchiveVersion,
  adminListQuestionBank,
  adminGetQuestionBankMetrics,
  adminGetQuestionBankItem,
  adminCreateQuestionBankItem,
  adminUpdateQuestionBankItem,
  adminArchiveQuestionBankItem,
  adminRestoreQuestionBankItem,
  adminDeleteQuestionBankItem,
  adminPublishQuestionBankItem,
  adminExportQuestionBankItems,
};
