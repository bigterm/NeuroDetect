import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminAssignmentsPage from "./page";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getAdminAssignments: vi.fn(),
    getAdminEligibleCases: vi.fn(),
    getAdminEligibleDoctors: vi.fn(),
    createAdminAssignment: vi.fn(),
    revokeAdminAssignment: vi.fn(),
  },
}));

vi.mock("next/link", () => ({
  default: ({ children, href, ...props }: any) => (
    <a href={href} {...props}>
      {children}
    </a>
  ),
}));

describe("AdminAssignmentsPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders the refined header, enlarged create assignment button, and 3 KPI cards", async () => {
    vi.mocked(identityApi.getAdminAssignments).mockResolvedValueOnce({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });
    vi.mocked(identityApi.getAdminEligibleCases).mockResolvedValueOnce([
      {
        childId: "child-1",
        childDisplayName: "Leo Miller",
        childAge: "6 years, 7 months",
        assessmentStatus: "Active",
        assessmentStartedAt: "2026-11-20T10:00:00Z",
        consentActive: true,
      },
    ]);
    vi.mocked(identityApi.getAdminEligibleDoctors).mockResolvedValueOnce([
      {
        doctorProfileId: "doc-1",
        displayName: "Sarah Jenkins",
        medicalRegistrationNumber: "MED-99482",
        specialty: "Pediatric Neurology",
        hospitalAffiliation: "Metropolitan Children's Hospital",
      },
    ]);

    render(<AdminAssignmentsPage />);

    // Header & Create Assignment
    expect(screen.getByRole("heading", { name: "DOCTOR-PATIENT / ASSIGNMENTS" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /create clinical assignment/i })).toBeInTheDocument();
    expect(screen.getByText("+ CREATE ASSIGNMENT")).toBeInTheDocument();

    // 3 KPI cards & Panel Heading
    await waitFor(() => {
      expect(screen.getAllByText("ACTIVE ASSIGNMENTS")).toHaveLength(2);
      expect(screen.getByText("ELIGIBLE CASES")).toBeInTheDocument();
      expect(screen.getByText("VERIFIED DOCTORS")).toBeInTheDocument();
    });

    // Unassigned Cases Section
    expect(screen.getByRole("heading", { name: /unassigned cases/i })).toBeInTheDocument();
    expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    expect(screen.getByText("CONSENT OK")).toBeInTheDocument();
    expect(screen.getByText("Age:")).toBeInTheDocument();
    expect(screen.getByText("6 years, 7 months")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: /assign doctor/i })).toBeInTheDocument();

    // Genuine Empty State in Active Assignments
    expect(screen.getByRole("heading", { name: "NO ACTIVE ASSIGNMENTS YET" })).toBeInTheDocument();
    expect(screen.getByText(/1 eligible patient is awaiting clinician assignment/i)).toBeInTheDocument();
  });

  it("pre-selects child when clicking ASSIGN DOCTOR on patient card and opens modal", async () => {
    const user = userEvent.setup();

    vi.mocked(identityApi.getAdminAssignments).mockResolvedValueOnce({
      items: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
    });
    vi.mocked(identityApi.getAdminEligibleCases).mockResolvedValueOnce([
      {
        childId: "child-1",
        childDisplayName: "Leo Miller",
        childAge: "6 years, 7 months",
        assessmentStatus: "Active",
        assessmentStartedAt: "2026-11-20T10:00:00Z",
        consentActive: true,
      },
    ]);
    vi.mocked(identityApi.getAdminEligibleDoctors).mockResolvedValueOnce([]);

    render(<AdminAssignmentsPage />);

    await waitFor(() => {
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    });

    const assignBtn = screen.getByRole("button", { name: /assign doctor/i });
    await user.click(assignBtn);

    // Modal opens with pre-selected summary banner
    expect(screen.getByRole("heading", { name: "CREATE DOCTOR-PATIENT ASSIGNMENT" })).toBeInTheDocument();
    expect(screen.getAllByText("Leo Miller")).toHaveLength(2);
  });

  it("renders populated assignment table when backend returns active grants", async () => {
    vi.mocked(identityApi.getAdminAssignments).mockResolvedValueOnce({
      items: [
        {
          grantId: "grant-1",
          childId: "child-1",
          childDisplayName: "Leo Miller",
          childAge: "6 years",
          doctorProfileId: "doc-1",
          doctorDisplayName: "Sarah Jenkins",
          doctorRegistrationNumber: "MED-99482",
          permission: "REVIEW_ASSESSMENT",
          grantedAt: "2026-11-21T09:00:00Z",
          expiresAt: null,
          revokedAt: null,
          assignmentStatus: "ACTIVE",
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });
    vi.mocked(identityApi.getAdminEligibleCases).mockResolvedValueOnce([]);
    vi.mocked(identityApi.getAdminEligibleDoctors).mockResolvedValueOnce([]);

    render(<AdminAssignmentsPage />);

    await waitFor(() => {
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
      expect(screen.getByText("Dr. Sarah Jenkins")).toBeInTheDocument();
      expect(screen.getByText("REVIEW_ASSESSMENT")).toBeInTheDocument();
      expect(screen.getByText("21/11/2026")).toBeInTheDocument();
      expect(screen.getByRole("button", { name: "Revoke" })).toBeInTheDocument();
    });
  });

  it("prevents duplicate assignment submission when active grant already exists", async () => {
    const user = userEvent.setup();

    vi.mocked(identityApi.getAdminAssignments).mockResolvedValueOnce({
      items: [
        {
          grantId: "grant-1",
          childId: "child-1",
          childDisplayName: "Leo Miller",
          childAge: "6 years, 7 months",
          doctorProfileId: "doc-1",
          doctorDisplayName: "Sarah Jenkins",
          doctorRegistrationNumber: "MED-99482",
          permission: "VIEW_CASE",
          grantedAt: "2026-11-21T09:00:00Z",
          expiresAt: null,
          revokedAt: null,
          assignmentStatus: "ACTIVE",
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });
    vi.mocked(identityApi.getAdminEligibleCases).mockResolvedValueOnce([
      {
        childId: "child-1",
        childDisplayName: "Leo Miller",
        childAge: "6 years, 7 months",
        assessmentStatus: "Active",
        assessmentStartedAt: "2026-11-20T10:00:00Z",
        consentActive: true,
      },
    ]);
    vi.mocked(identityApi.getAdminEligibleDoctors).mockResolvedValueOnce([
      {
        doctorProfileId: "doc-1",
        displayName: "Sarah Jenkins",
        medicalRegistrationNumber: "MED-99482",
        specialty: "Pediatric Neurology",
        hospitalAffiliation: "Metropolitan Children's Hospital",
      },
    ]);

    render(<AdminAssignmentsPage />);

    await waitFor(() => {
      expect(screen.getAllByText("Leo Miller")).toHaveLength(2);
    });

    const assignBtn = screen.getByRole("button", { name: /assign doctor/i });
    await user.click(assignBtn);

    // Modal opens
    expect(screen.getByRole("heading", { name: "CREATE DOCTOR-PATIENT ASSIGNMENT" })).toBeInTheDocument();

    // Select the already assigned doctor
    const doctorSelectBtn = screen.getByRole("button", { name: /Select verified doctor/i });
    await user.click(doctorSelectBtn);

    const docOption = screen.getByRole("option", { name: /Dr\. Sarah Jenkins/i });
    await user.click(docOption);

    // Should detect conflict, display informative notice and disable submission
    await waitFor(() => {
      expect(
        screen.getByText(/This clinician is already assigned to this patient case/i)
      ).toBeInTheDocument();
    });

    const confirmBtn = screen.getByRole("button", { name: /Confirm Assignment/i });
    expect(confirmBtn).toBeDisabled();
  });
});
