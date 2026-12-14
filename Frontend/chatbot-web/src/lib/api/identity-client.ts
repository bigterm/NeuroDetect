export interface UserProfile {
  id: string;
  subject: string;
  email: string | null;
  displayName: string | null;
  phoneNumber: string | null;
  preferredLanguage: string;
  accountType: "PARENT" | "DOCTOR" | "ADMIN";
  doctorVerificationStatus: "NOT_APPLICABLE" | "PENDING" | "APPROVED" | "REJECTED" | "SUSPENDED";
  active: boolean;
  medicalRegistrationNumber?: string | null;
  specialty?: string | null;
  hospitalAffiliation?: string | null;
  verificationSubmittedAt?: string | null;
  verificationReviewedAt?: string | null;
  verificationNotes?: string | null;
}

export interface UpdateProfileInput {
  displayName: string;
  phoneNumber?: string | null;
  preferredLanguage: "en" | "hi" | "hi-Latn";
}

export interface Child {
  id: string;
  displayName: string;
  birthDate: string | null;
  relationshipType: string;
  state?: string | null;
  district?: string | null;
}

export interface ChildDetail {
  id: string;
  displayName: string;
  birthDate: string | null;
  relationshipType: string;
  state?: string | null;
  district?: string | null;
  hasActiveConsent: boolean;
  consentGrantedAt: string | null;
  assessmentCount: number;
}

export interface CreateChildInput {
  displayName: string;
  birthDate?: string | null;
  relationshipType: string;
  state?: string | null;
  district?: string | null;
}

export interface UpdateChildInput {
  displayName: string;
  birthDate?: string | null;
  relationshipType: string;
  state?: string | null;
  district?: string | null;
}

export interface ConsentVersion {
  id: string;
  code: string;
  version: number;
  title: string | null;
  content: string | null;
  effectiveAt: string;
}

export interface ConsentStatus {
  childId: string;
  hasActiveConsent: boolean;
  consentRecordId: string | null;
  consentVersionId: string | null;
  consentCode: string | null;
  consentVersion: number | null;
  grantedAt: string | null;
  revokedAt: string | null;
}

export interface ChildAssessment {
  id: string;
  childId: string;
  childDisplayName: string;
  conversationId: string;
  assessmentId: string | null;
  status: string;
  startedAt: string;
  completedAt: string | null;
}

export interface ParentDashboardStats {
  caregiverName: string | null;
  registeredChildrenCount: number;
  activeAssessmentsCount: number;
  completedAssessmentsCount: number;
  recentAssessments: ChildAssessment[];
}

// --- Doctor Portal Interfaces ---

export interface DoctorOnboardingInput {
  displayName: string;
  phoneNumber?: string | null;
  medicalRegistrationNumber: string;
  specialty: string;
  hospitalAffiliation?: string | null;
}

export interface DoctorProfileUpdateInput {
  displayName: string;
  phoneNumber?: string | null;
  preferredLanguage: "en" | "hi" | "hi-Latn";
  medicalRegistrationNumber?: string | null;
  specialty?: string | null;
  hospitalAffiliation?: string | null;
}

export interface DoctorDashboardStats {
  doctorName: string | null;
  verificationStatus: string;
  active: boolean;
  assignedCaseCount: number;
  casesAwaitingReview: number;
  recentCases: DoctorCaseSummary[];
}

export interface DoctorCaseSummary {
  caseId: string;
  childId: string;
  clinicalCaseId: string | null;
  assessmentId: string | null;
  caseReference: string;
  childDisplayName: string;
  childAge: string;
  assessmentStatus: string;
  reviewStatus: string;
  permission: string;
  assignedAt: string;
  consentActive: boolean;
}

export interface DoctorAssessmentSummary {
  ageMonths: number | null;
  district: string | null;
  firstConcernAgeMonths: number | null;
  presentingConcerns: string | null;
  startedAt: string | null;
  completedAt: string | null;
}

export interface DoctorQuestionHistoryItem {
  questionId: string;
  prompt: string;
  confirmedOptionCode: string;
  confirmedOptionLabel: string;
  confirmedAt: string;
}

export interface DoctorCaseDetail {
  caseId: string;
  clinicalCaseId: string | null;
  caseReference: string;
  childId: string;
  childDisplayName: string;
  childAge: string;
  assessmentStatus: string;
  reviewStatus: string;
  permission: string;
  assignedAt: string;
  expiresAt: string | null;
  consentActive: boolean;
  consentGrantedAt: string | null;
  conversationId: string | null;
  assessmentId: string | null;
  assessmentSummary: DoctorAssessmentSummary | null;
  questionHistory: DoctorQuestionHistoryItem[];
}

// --- Admin Portal Interfaces ---

export interface PagedResult<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AdminAuditEventSummary {
  id: string;
  occurredAt: string;
  actorSubject: string;
  eventType: string;
  targetType: string | null;
  targetId: string | null;
  outcome: string;
  detailsJson: string;
}

export interface AdminDashboardStats {
  parentAccounts: number;
  pendingDoctorApplications: number;
  activeVerifiedDoctors: number;
  assessmentsByStatus: Record<string, number>;
  systemWarnings: string[];
  recentAdminActions: AdminAuditEventSummary[];
}

export interface AdminUserSummary {
  id: string;
  keycloakSubject: string;
  email: string | null;
  displayName: string | null;
  accountType: string;
  doctorVerificationStatus: string;
  active: boolean;
  createdAt: string;
}

export interface AdminUserDetail {
  id: string;
  keycloakSubject: string;
  email: string | null;
  displayName: string | null;
  phoneNumber: string | null;
  preferredLanguage: string;
  accountType: string;
  doctorVerificationStatus: string;
  medicalRegistrationNumber: string | null;
  specialty: string | null;
  hospitalAffiliation: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
  auditHistory: AdminAuditEventSummary[];
}

export interface AdminUserStatusUpdateInput {
  active: boolean;
  reason: string;
}

export interface AdminDoctorQueueItem {
  id: string;
  displayName: string;
  email: string | null;
  phoneNumber: string | null;
  medicalRegistrationNumber: string | null;
  specialty: string | null;
  hospitalAffiliation: string | null;
  doctorVerificationStatus: string;
  active: boolean;
  verificationSubmittedAt: string | null;
  verificationReviewedAt: string | null;
  verificationNotes: string | null;
}

export interface AdminDoctorVerificationInput {
  status: "APPROVED" | "REJECTED" | "SUSPENDED" | "PENDING";
  notes: string;
}

export interface AdminEligibleCase {
  childId: string;
  childDisplayName: string;
  childAge: string;
  assessmentStatus: string;
  assessmentStartedAt: string | null;
  consentActive: boolean;
}

export interface AdminEligibleDoctor {
  doctorProfileId: string;
  displayName: string;
  medicalRegistrationNumber: string | null;
  specialty: string | null;
  hospitalAffiliation: string | null;
}

export interface AdminPatientSummary {
  childId: string;
  displayName: string;
  birthDate: string | null;
  relationshipType: string;
  assessmentId: string | null;
  assessmentStatus: string;
  registeredAt: string;
  clinicalCaseId: string | null;
  caseReference: string | null;
  assignedDoctorName: string | null;
}

export interface AdminCaseAssignmentSummary {
  grantId: string;
  childId: string;
  childDisplayName: string;
  childAge: string;
  doctorProfileId: string;
  doctorDisplayName: string;
  doctorRegistrationNumber: string | null;
  permission: string;
  grantedAt: string;
  expiresAt: string | null;
  revokedAt: string | null;
  assignmentStatus: "ACTIVE" | "REVOKED" | "EXPIRED";
}

export interface AdminCreateAssignmentInput {
  childId: string;
  doctorProfileId: string;
  permission: "VIEW_CASE" | "REVIEW_ASSESSMENT";
  expiresAt?: string | null;
}

export class IdentityApiError extends Error {
  readonly code: string;
  readonly status: number;

  constructor(code: string, message: string, status: number) {
    super(message);
    this.name = "IdentityApiError";
    this.code = code;
    this.status = status;
  }
}

const API_BASE = "/api/identity";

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
    let code = "IDENTITY_REQUEST_FAILED";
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
    throw new IdentityApiError(code, message, response.status);
  }

  if (response.status === 204) return null as T;
  return response.json() as Promise<T>;
}

export const identityApi = {
  // Common / Profile
  getProfile(): Promise<UserProfile> {
    return request<UserProfile>("/me");
  },

  updateProfile(data: UpdateProfileInput): Promise<UserProfile> {
    return request<UserProfile>("/profiles/self", {
      method: "PUT",
      body: JSON.stringify(data),
    });
  },

  // Parent Portal
  getChildren(): Promise<Child[]> {
    return request<Child[]>("/children");
  },

  getChild(childId: string): Promise<ChildDetail> {
    return request<ChildDetail>(`/children/${encodeURIComponent(childId)}`);
  },

  createChild(data: CreateChildInput): Promise<Child> {
    return request<Child>("/children", {
      method: "POST",
      body: JSON.stringify(data),
    });
  },

  deleteChild(childId: string): Promise<void> {
    return request<void>(`/children/${encodeURIComponent(childId)}`, {
      method: "DELETE",
    });
  },

  updateChild(childId: string, data: UpdateChildInput): Promise<ChildDetail> {
    return request<ChildDetail>(`/children/${encodeURIComponent(childId)}`, {
      method: "PUT",
      body: JSON.stringify(data),
    });
  },

  getActiveConsentVersion(): Promise<ConsentVersion> {
    return request<ConsentVersion>("/consents/active-version");
  },

  getChildConsent(childId: string): Promise<ConsentStatus> {
    return request<ConsentStatus>(`/consents/children/${encodeURIComponent(childId)}`);
  },

  recordConsent(childId: string, consentVersionId: string): Promise<{ id: string }> {
    return request<{ id: string }>("/consents", {
      method: "POST",
      body: JSON.stringify({ childId, consentVersionId }),
    });
  },

  withdrawConsent(childId: string): Promise<void> {
    return request<void>(`/consents/children/${encodeURIComponent(childId)}/withdraw`, {
      method: "POST",
    });
  },

  startChildAssessment(
    childId: string,
    language = "en",
    conversationId?: string,
    assessmentId?: string,
  ): Promise<ChildAssessment> {
    return request<ChildAssessment>(`/children/${encodeURIComponent(childId)}/assessments/start`, {
      method: "POST",
      body: JSON.stringify({
        language,
        ...(conversationId ? { conversationId } : {}),
        ...(assessmentId ? { assessmentId } : {}),
      }),
    });
  },

  getParentAssessments(): Promise<ChildAssessment[]> {
    return request<ChildAssessment[]>("/parent/assessments");
  },

  getChildAssessments(childId: string): Promise<ChildAssessment[]> {
    return request<ChildAssessment[]>(`/children/${encodeURIComponent(childId)}/assessments`);
  },

  getDashboardStats(): Promise<ParentDashboardStats> {
    return request<ParentDashboardStats>("/parent/dashboard/stats");
  },

  deleteAssessment(id: string): Promise<void> {
    return request<void>(`/parent/assessments/${encodeURIComponent(id)}`, {
      method: "DELETE",
    });
  },

  // Doctor Portal
  getDoctorProfile(): Promise<UserProfile> {
    return request<UserProfile>("/doctor/profile");
  },

  submitDoctorOnboarding(data: DoctorOnboardingInput): Promise<UserProfile> {
    return request<UserProfile>("/doctor/onboarding", {
      method: "PUT",
      body: JSON.stringify(data),
    });
  },

  updateDoctorProfile(data: DoctorProfileUpdateInput): Promise<UserProfile> {
    return request<UserProfile>("/doctor/profile", {
      method: "PUT",
      body: JSON.stringify(data),
    });
  },

  getDoctorDashboardStats(): Promise<DoctorDashboardStats> {
    return request<DoctorDashboardStats>("/doctor/dashboard/stats");
  },

  getDoctorCases(params?: { search?: string; status?: string; page?: number; size?: number }): Promise<DoctorCaseSummary[]> {
    const sp = new URLSearchParams();
    if (params?.search) sp.set("search", params.search);
    if (params?.status) sp.set("status", params.status);
    if (params?.page !== undefined) sp.set("page", String(params.page));
    if (params?.size !== undefined) sp.set("size", String(params.size));
    const qs = sp.toString() ? `?${sp.toString()}` : "";
    return request<DoctorCaseSummary[]>(`/doctor/cases${qs}`);
  },

  getDoctorCaseDetail(caseId: string): Promise<DoctorCaseDetail> {
    return request<DoctorCaseDetail>(`/doctor/cases/${encodeURIComponent(caseId)}`);
  },

  // Admin Portal
  getAdminDashboardStats(): Promise<AdminDashboardStats> {
    return request<AdminDashboardStats>("/admin/dashboard/stats");
  },

  getAdminPatients(params?: { search?: string; status?: string; page?: number; size?: number }): Promise<PagedResult<AdminPatientSummary>> {
    const sp = new URLSearchParams();
    if (params?.search) sp.set("search", params.search);
    if (params?.status) sp.set("status", params.status);
    if (params?.page !== undefined) sp.set("page", String(params.page));
    if (params?.size !== undefined) sp.set("size", String(params.size));
    const qs = sp.toString() ? `?${sp.toString()}` : "";
    return request<PagedResult<AdminPatientSummary>>(`/admin/patients${qs}`);
  },

  getAdminUsers(params?: { search?: string; role?: string; status?: string; page?: number; size?: number }): Promise<PagedResult<AdminUserSummary>> {
    const sp = new URLSearchParams();
    if (params?.search) sp.set("search", params.search);
    if (params?.role) sp.set("role", params.role);
    if (params?.status) sp.set("status", params.status);
    if (params?.page !== undefined) sp.set("page", String(params.page));
    if (params?.size !== undefined) sp.set("size", String(params.size));
    const qs = sp.toString() ? `?${sp.toString()}` : "";
    return request<PagedResult<AdminUserSummary>>(`/admin/users${qs}`);
  },

  getAdminUserDetail(userId: string): Promise<AdminUserDetail> {
    return request<AdminUserDetail>(`/admin/users/${encodeURIComponent(userId)}`);
  },

  updateAdminUserStatus(userId: string, data: AdminUserStatusUpdateInput): Promise<void> {
    return request<void>(`/admin/users/${encodeURIComponent(userId)}/status`, {
      method: "POST",
      body: JSON.stringify(data),
    });
  },

  getAdminDoctorsQueue(params?: { status?: string; search?: string; page?: number; size?: number }): Promise<PagedResult<AdminDoctorQueueItem>> {
    const sp = new URLSearchParams();
    if (params?.status) sp.set("status", params.status);
    if (params?.search) sp.set("search", params.search);
    if (params?.page !== undefined) sp.set("page", String(params.page));
    if (params?.size !== undefined) sp.set("size", String(params.size));
    const qs = sp.toString() ? `?${sp.toString()}` : "";
    return request<PagedResult<AdminDoctorQueueItem>>(`/admin/doctors${qs}`);
  },

  getAdminDoctorDetail(doctorId: string): Promise<AdminDoctorQueueItem> {
    return request<AdminDoctorQueueItem>(`/admin/doctors/${encodeURIComponent(doctorId)}`);
  },

  reviewAdminDoctorVerification(doctorId: string, data: AdminDoctorVerificationInput): Promise<void> {
    return request<void>(`/admin/doctors/${encodeURIComponent(doctorId)}/verification`, {
      method: "POST",
      body: JSON.stringify(data),
    });
  },

  getAdminAssignments(params?: { status?: string; search?: string; page?: number; size?: number }): Promise<PagedResult<AdminCaseAssignmentSummary>> {
    const sp = new URLSearchParams();
    if (params?.status) sp.set("status", params.status);
    if (params?.search) sp.set("search", params.search);
    if (params?.page !== undefined) sp.set("page", String(params.page));
    if (params?.size !== undefined) sp.set("size", String(params.size));
    const qs = sp.toString() ? `?${sp.toString()}` : "";
    return request<PagedResult<AdminCaseAssignmentSummary>>(`/admin/assignments${qs}`);
  },

  getAdminEligibleCases(): Promise<AdminEligibleCase[]> {
    return request<AdminEligibleCase[]>("/admin/assignments/eligible-cases");
  },

  getAdminEligibleDoctors(): Promise<AdminEligibleDoctor[]> {
    return request<AdminEligibleDoctor[]>("/admin/assignments/eligible-doctors");
  },

  createAdminAssignment(data: AdminCreateAssignmentInput): Promise<{ id: string }> {
    return request<{ id: string }>("/admin/assignments", {
      method: "POST",
      body: JSON.stringify(data),
    });
  },

  revokeAdminAssignment(grantId: string, reason?: string): Promise<void> {
    const qs = reason ? `?reason=${encodeURIComponent(reason)}` : "";
    return request<void>(`/admin/assignments/${encodeURIComponent(grantId)}${qs}`, {
      method: "DELETE",
    });
  },

  getAdminAuditEvents(params?: { eventType?: string; outcome?: string; search?: string; page?: number; size?: number }): Promise<PagedResult<AdminAuditEventSummary>> {
    const sp = new URLSearchParams();
    if (params?.eventType) sp.set("eventType", params.eventType);
    if (params?.outcome) sp.set("outcome", params.outcome);
    if (params?.search) sp.set("search", params.search);
    if (params?.page !== undefined) sp.set("page", String(params.page));
    if (params?.size !== undefined) sp.set("size", String(params.size));
    const qs = sp.toString() ? `?${sp.toString()}` : "";
    return request<PagedResult<AdminAuditEventSummary>>(`/admin/audit-events${qs}`);
  },
};
