import { cleanup, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import AdminUsersPage from "./page";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getAdminUsers: vi.fn(),
    updateAdminUserStatus: vi.fn(),
  },
}));

vi.mock("next/link", () => ({
  default: ({ children, href, ...props }: any) => (
    <a href={href} {...props}>
      {children}
    </a>
  ),
}));

describe("AdminUsersPage UI Refinement", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders the refined header, 4 KPI cards, filters, and users table", async () => {
    vi.mocked(identityApi.getAdminUsers).mockResolvedValueOnce({
      items: [
        {
          id: "u-1",
          keycloakSubject: "8549c2a5-7a54-4321-9999-abcdef123456",
          email: "patient@gmail.com",
          displayName: "Caregiver User",
          accountType: "PARENT",
          doctorVerificationStatus: "NOT_APPLICABLE",
          active: true,
          createdAt: "2026-11-21T09:00:00Z",
        },
        {
          id: "u-2",
          keycloakSubject: "8beb3ad1-a3d0-4987-8888-fedcba654321",
          email: "doctor@gmail.com",
          displayName: "Doctor User",
          accountType: "DOCTOR",
          doctorVerificationStatus: "APPROVED",
          active: true,
          createdAt: "2026-11-21T09:00:00Z",
        },
        {
          id: "u-3",
          keycloakSubject: "3121f8fe-53ce-4ba8-7777-111122223333",
          email: "admin@gmail.com",
          displayName: "Admin User",
          accountType: "ADMIN",
          doctorVerificationStatus: "NOT_APPLICABLE",
          active: true,
          createdAt: "2026-11-21T09:00:00Z",
        },
      ],
      page: 0,
      size: 20,
      totalElements: 3,
      totalPages: 1,
    });

    render(<AdminUsersPage />);

    // Header
    expect(screen.getByRole("heading", { name: "USER / DIRECTORY" })).toBeInTheDocument();
    expect(screen.getByText("SYSTEM // ACCESS CONTROL")).toBeInTheDocument();

    // 4 KPI cards
    await waitFor(() => {
      expect(screen.getByText("TOTAL IDENTITIES")).toBeInTheDocument();
      expect(screen.getByText("ADMINISTRATORS")).toBeInTheDocument();
      expect(screen.getByText("CLINICIANS")).toBeInTheDocument();
      expect(screen.getByText("CAREGIVERS")).toBeInTheDocument();
    });

    // Users in table
    expect(screen.getByText("Caregiver User")).toBeInTheDocument();
    expect(screen.getByText("Doctor User")).toBeInTheDocument();
    expect(screen.getByText("Admin User")).toBeInTheDocument();

    // Admin self-suspension disabled
    const suspendButtons = screen.getAllByRole("button", { name: "SUSPEND" });
    expect(suspendButtons).toHaveLength(3);
    // The admin suspend button is disabled
    const adminSuspendBtn = suspendButtons[2];
    expect(adminSuspendBtn).toBeDisabled();

    // Non-admin suspend buttons are enabled
    expect(suspendButtons[0]).not.toBeDisabled();
    expect(suspendButtons[1]).not.toBeDisabled();

    // Footer
    expect(screen.getByText(/registered user/i)).toBeInTheDocument();
  });

  it("opens modal when clicking Suspend on eligible user", async () => {
    const user = userEvent.setup();

    vi.mocked(identityApi.getAdminUsers).mockResolvedValueOnce({
      items: [
        {
          id: "u-1",
          keycloakSubject: "8549c2a5-7a54-4321-9999-abcdef123456",
          email: "patient@gmail.com",
          displayName: "Caregiver User",
          accountType: "PARENT",
          doctorVerificationStatus: "NOT_APPLICABLE",
          active: true,
          createdAt: "2026-11-21T09:00:00Z",
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
    });

    render(<AdminUsersPage />);

    await waitFor(() => {
      expect(screen.getByText("Caregiver User")).toBeInTheDocument();
    });

    const suspendBtn = screen.getByRole("button", { name: "SUSPEND" });
    await user.click(suspendBtn);

    expect(screen.getByRole("heading", { name: "SUSPEND USER ACCOUNT" })).toBeInTheDocument();
    expect(screen.getByText(/Administrative Justification/i)).toBeInTheDocument();
  });
});
