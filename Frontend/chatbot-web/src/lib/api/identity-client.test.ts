import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { identityApi, IdentityApiError } from "./identity-client";

describe("IdentityApiClient", () => {
  const originalFetch = globalThis.fetch;

  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    globalThis.fetch = originalFetch;
  });

  it("getProfile calls /api/identity/me", async () => {
    const mockProfile = {
      id: "prof-1",
      subject: "sub-1",
      email: "parent@example.com",
      displayName: "Parent One",
      phoneNumber: "+919876543210",
      preferredLanguage: "en",
      accountType: "PARENT",
      doctorVerificationStatus: "NOT_APPLICABLE",
      active: true,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockProfile,
    } as Response);

    const profile = await identityApi.getProfile();
    expect(profile).toEqual(mockProfile);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/identity/me", expect.any(Object));
  });

  it("updateProfile sends PUT to /api/identity/profiles/self", async () => {
    const input = {
      displayName: "Updated Name",
      phoneNumber: "+919999988888",
      preferredLanguage: "hi" as const,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ ...input, id: "prof-1" }),
    } as Response);

    const updated = await identityApi.updateProfile(input);
    expect(updated.displayName).toBe("Updated Name");
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/profiles/self",
      expect.objectContaining({
        method: "PUT",
        body: JSON.stringify(input),
      }),
    );
  });

  it("createChild sends POST to /api/identity/children", async () => {
    const input = {
      displayName: "Aarav",
      birthDate: "2021-06-15",
      relationshipType: "Mother",
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => ({ id: "child-1", ...input }),
    } as Response);

    const child = await identityApi.createChild(input);
    expect(child.id).toBe("child-1");
    expect(child.displayName).toBe("Aarav");
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/children",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify(input),
      }),
    );
  });

  it("getChild retrieves details from /api/identity/children/{childId}", async () => {
    const mockDetail = {
      id: "child-123",
      displayName: "Meera",
      birthDate: "2022-01-01",
      relationshipType: "Father",
      hasActiveConsent: true,
      consentGrantedAt: "2026-01-01T00:00:00Z",
      assessmentCount: 1,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDetail,
    } as Response);

    const detail = await identityApi.getChild("child-123");
    expect(detail.displayName).toBe("Meera");
    expect(detail.hasActiveConsent).toBe(true);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/identity/children/child-123", expect.any(Object));
  });

  it("startChildAssessment sends POST to /api/identity/children/{childId}/assessments/start", async () => {
    const mockAssessment = {
      id: "assess-1",
      childId: "child-1",
      childDisplayName: "Aarav",
      conversationId: "conv-1",
      assessmentId: "assess-1",
      status: "ACTIVE",
      startedAt: "2026-01-01T00:00:00Z",
      completedAt: null,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => mockAssessment,
    } as Response);

    const result = await identityApi.startChildAssessment("child-1", "en");
    expect(result.status).toBe("ACTIVE");
    expect(result.conversationId).toBe("conv-1");
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/children/child-1/assessments/start",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ language: "en" }),
      }),
    );
  });

  it("recordConsent and withdrawConsent invoke proper endpoints", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({ id: "consent-1" }),
    } as Response);

    const consentRes = await identityApi.recordConsent("child-1", "version-1");
    expect(consentRes.id).toBe("consent-1");

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 204,
    } as Response);

    await expect(identityApi.withdrawConsent("child-1")).resolves.toBeNull();
  });

  it("getDashboardStats fetches aggregated parent stats", async () => {
    const mockStats = {
      caregiverName: "Priya",
      registeredChildrenCount: 2,
      activeAssessmentsCount: 1,
      completedAssessmentsCount: 0,
      recentAssessments: [],
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockStats,
    } as Response);

    const stats = await identityApi.getDashboardStats();
    expect(stats.caregiverName).toBe("Priya");
    expect(stats.registeredChildrenCount).toBe(2);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/identity/parent/dashboard/stats", expect.any(Object));
  });

  // Doctor Portal Tests
  it("getDoctorProfile calls /api/identity/doctor/profile", async () => {
    const mockDoctor = {
      id: "doc-1",
      subject: "sub-doc",
      email: "dr.sharma@example.com",
      displayName: "Dr. A. Sharma",
      accountType: "DOCTOR",
      doctorVerificationStatus: "APPROVED",
      medicalRegistrationNumber: "MCI-12345",
      specialty: "Child Neurologist",
      hospitalAffiliation: "AIIMS New Delhi",
      active: true,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDoctor,
    } as Response);

    const doc = await identityApi.getDoctorProfile();
    expect(doc.displayName).toBe("Dr. A. Sharma");
    expect(doc.doctorVerificationStatus).toBe("APPROVED");
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/identity/doctor/profile", expect.any(Object));
  });

  it("submitDoctorOnboarding sends PUT to /api/identity/doctor/onboarding", async () => {
    const input = {
      displayName: "Dr. A. Sharma",
      medicalRegistrationNumber: "MCI-99999",
      specialty: "Pediatric Psychiatry",
      hospitalAffiliation: "NIMHANS",
      phoneNumber: "+919876543210",
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        id: "doc-1",
        accountType: "DOCTOR",
        doctorVerificationStatus: "PENDING",
        ...input,
      }),
    } as Response);

    const res = await identityApi.submitDoctorOnboarding(input);
    expect(res.doctorVerificationStatus).toBe("PENDING");
    expect(res.medicalRegistrationNumber).toBe("MCI-99999");
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/doctor/onboarding",
      expect.objectContaining({
        method: "PUT",
        body: JSON.stringify(input),
      }),
    );
  });

  it("updateDoctorProfile sends PUT to /api/identity/doctor/profile", async () => {
    const input = {
      displayName: "Dr. Ananya Sharma, MD",
      phoneNumber: "+919123456789",
      preferredLanguage: "en" as const,
      medicalRegistrationNumber: "MCI-99999-RENEWED",
      specialty: "Pediatric Neurology",
      hospitalAffiliation: "Fortis Healthcare",
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => ({
        id: "doc-1",
        doctorVerificationStatus: "PENDING",
        ...input,
      }),
    } as Response);

    const res = await identityApi.updateDoctorProfile(input);
    expect(res.displayName).toBe("Dr. Ananya Sharma, MD");
    expect(res.doctorVerificationStatus).toBe("PENDING");
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/doctor/profile",
      expect.objectContaining({
        method: "PUT",
        body: JSON.stringify(input),
      }),
    );
  });

  it("getDoctorDashboardStats fetches stats from /api/identity/doctor/dashboard/stats", async () => {
    const mockStats = {
      doctorName: "Dr. A. Sharma",
      verificationStatus: "APPROVED",
      active: true,
      assignedCaseCount: 5,
      casesAwaitingReview: 2,
      recentCases: [
        {
          caseId: "case-1",
          caseReference: "CASE-001",
          childDisplayName: "Child-842",
          childAge: "3 years",
          assessmentStatus: "COMPLETED",
          reviewStatus: "PENDING_REVIEW",
          permission: "READ_ONLY",
          assignedAt: "2026-03-01T10:00:00Z",
          consentActive: true,
        },
      ],
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockStats,
    } as Response);

    const stats = await identityApi.getDoctorDashboardStats();
    expect(stats.doctorName).toBe("Dr. A. Sharma");
    expect(stats.assignedCaseCount).toBe(5);
    expect(stats.casesAwaitingReview).toBe(2);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/identity/doctor/dashboard/stats", expect.any(Object));
  });

  it("getDoctorCases formats query params properly", async () => {
    const mockCases = [
      {
        caseId: "case-1",
        caseReference: "CASE-001",
        childDisplayName: "Child-842",
        childAge: "3 years",
        assessmentStatus: "COMPLETED",
        reviewStatus: "PENDING_REVIEW",
        permission: "READ_ONLY",
        assignedAt: "2026-03-01T10:00:00Z",
        consentActive: true,
      },
    ];

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockCases,
    } as Response);

    const res = await identityApi.getDoctorCases({ search: "Child-842", status: "COMPLETED", page: 0, size: 10 });
    expect(res).toHaveLength(1);
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/doctor/cases?search=Child-842&status=COMPLETED&page=0&size=10",
      expect.any(Object),
    );
  });

  it("getDoctorCaseDetail fetches specific case from /api/identity/doctor/cases/{caseId}", async () => {
    const mockDetail = {
      caseId: "case-100",
      caseReference: "CASE-100",
      childId: "child-100",
      childDisplayName: "Child-100",
      childAge: "3 years 6 months",
      assessmentStatus: "COMPLETED",
      reviewStatus: "PENDING_REVIEW",
      permission: "READ_ONLY",
      assignedAt: "2026-03-01T10:00:00Z",
      expiresAt: "2026-04-01T10:00:00Z",
      consentActive: true,
      consentGrantedAt: "2026-02-15T09:00:00Z",
      conversationId: "conv-100",
      assessmentId: "assess-100",
      assessmentSummary: {
        ageMonths: 42,
        district: "Bengaluru Urban",
        firstConcernAgeMonths: 24,
        presentingConcerns: "Speech delay, Reduced eye contact",
        startedAt: "2026-02-16T10:00:00Z",
        completedAt: "2026-02-16T10:45:00Z",
      },
      questionHistory: [],
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockDetail,
    } as Response);

    const detail = await identityApi.getDoctorCaseDetail("case-100");
    expect(detail.caseId).toBe("case-100");
    expect(detail.assessmentSummary?.district).toBe("Bengaluru Urban");
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/identity/doctor/cases/case-100", expect.any(Object));
  });

  // Admin Portal Tests
  it("getAdminDashboardStats fetches operational metrics", async () => {
    const mockStats = {
      parentAccounts: 42,
      pendingDoctorApplications: 3,
      activeVerifiedDoctors: 12,
      assessmentsByStatus: { ACTIVE: 10, COMPLETED: 25 },
      systemWarnings: ["3 doctor application(s) awaiting verification review."],
      recentAdminActions: [],
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockStats,
    } as Response);

    const res = await identityApi.getAdminDashboardStats();
    expect(res.parentAccounts).toBe(42);
    expect(res.pendingDoctorApplications).toBe(3);
    expect(globalThis.fetch).toHaveBeenCalledWith("/api/identity/admin/dashboard/stats", expect.any(Object));
  });

  it("getAdminUsers formats query parameters and receives paged results", async () => {
    const mockUsers = {
      items: [
        {
          id: "u-1",
          keycloakSubject: "sub-1",
          email: "user@test.org",
          displayName: "Test User",
          accountType: "PARENT",
          doctorVerificationStatus: "NOT_APPLICABLE",
          active: true,
          createdAt: "2026-03-01T00:00:00Z",
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    };

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      json: async () => mockUsers,
    } as Response);

    const res = await identityApi.getAdminUsers({ search: "Test", role: "PARENT", status: "ACTIVE", page: 0, size: 20 });
    expect(res.items).toHaveLength(1);
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/admin/users?search=Test&role=PARENT&status=ACTIVE&page=0&size=20",
      expect.any(Object),
    );
  });

  it("updateAdminUserStatus sends status mutation with justification", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 204,
    } as Response);

    await expect(
      identityApi.updateAdminUserStatus("u-1", { active: false, reason: "Terms breach" }),
    ).resolves.toBeNull();

    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/admin/users/u-1/status",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ active: false, reason: "Terms breach" }),
      }),
    );
  });

  it("reviewAdminDoctorVerification sends decision with justification", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 204,
    } as Response);

    await expect(
      identityApi.reviewAdminDoctorVerification("doc-1", {
        status: "APPROVED",
        notes: "Board certificate verified",
      }),
    ).resolves.toBeNull();

    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/admin/doctors/doc-1/verification",
      expect.objectContaining({
        method: "POST",
        body: JSON.stringify({ status: "APPROVED", notes: "Board certificate verified" }),
      }),
    );
  });

  it("createAdminAssignment and revokeAdminAssignment invoke proper endpoints", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 201,
      json: async () => ({ id: "grant-1" }),
    } as Response);

    const created = await identityApi.createAdminAssignment({
      childId: "child-1",
      doctorProfileId: "doc-1",
      permission: "VIEW_CASE",
    });
    expect(created.id).toBe("grant-1");
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/admin/assignments",
      expect.objectContaining({ method: "POST" }),
    );

    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 204,
    } as Response);

    await expect(identityApi.revokeAdminAssignment("grant-1", "Case closed")).resolves.toBeNull();
    expect(globalThis.fetch).toHaveBeenCalledWith(
      "/api/identity/admin/assignments/grant-1?reason=Case%20closed",
      expect.objectContaining({ method: "DELETE" }),
    );
  });

  it("throws IdentityApiError on non-ok responses with parsed code and message", async () => {
    globalThis.fetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 428,
      json: async () => ({
        code: "CONSENT_REQUIRED",
        message: "Active consent is required to start an assessment.",
      }),
    } as Response);

    await expect(identityApi.startChildAssessment("child-no-consent")).rejects.toThrow(IdentityApiError);

    try {
      await identityApi.startChildAssessment("child-no-consent");
    } catch (err) {
      const apiErr = err as IdentityApiError;
      expect(apiErr.status).toBe(428);
      expect(apiErr.code).toBe("CONSENT_REQUIRED");
      expect(apiErr.message).toBe("Active consent is required to start an assessment.");
    }
  });
});
