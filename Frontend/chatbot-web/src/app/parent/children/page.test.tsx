import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import MyChildrenPage from "./page";
import { identityApi } from "@/lib/api/identity-client";

vi.mock("next/navigation", () => ({
  useRouter: () => ({
    push: vi.fn(),
  }),
}));

vi.mock("@/lib/api/identity-client", () => ({
  identityApi: {
    getChildren: vi.fn(),
    getChildConsent: vi.fn(),
    deleteChild: vi.fn(),
  },
}));

describe("MyChildrenPage (P02)", () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  afterEach(() => cleanup());

  it("renders header, 4 KPI cards, register button, and children roster", async () => {
    vi.mocked(identityApi.getChildren).mockResolvedValueOnce([
      {
        id: "child-1",
        displayName: "Leo Miller",
        birthDate: "2020-05-15",
        relationshipType: "Mother",
      },
    ]);

    render(<MyChildrenPage />);

    expect(screen.getByRole("heading", { name: "MY / CHILDREN" })).toBeInTheDocument();
    expect(screen.getByText("CAREGIVER DIRECTORY // LINKED CHILDREN")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "+ REGISTER CHILD" })).toBeInTheDocument();

    await waitFor(() => {
      expect(screen.getByText("LINKED CHILDREN")).toBeInTheDocument();
      expect(screen.getByText("LEGAL GUARDIANSHIP")).toBeInTheDocument();
      expect(screen.getByText("SCREENING INTAKE")).toBeInTheDocument();
      expect(screen.getByText("GOVERNANCE")).toBeInTheDocument();
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
      expect(screen.getByText("ACTIVE")).toBeInTheDocument();
    });
  });

  it("opens modal and removes child profile on confirmation", async () => {
    vi.mocked(identityApi.getChildren).mockResolvedValueOnce([
      {
        id: "child-1",
        displayName: "Leo Miller",
        birthDate: "2020-05-15",
        relationshipType: "Mother",
      },
    ]);
    vi.mocked(identityApi.deleteChild).mockResolvedValueOnce(undefined);

    render(<MyChildrenPage />);

    await waitFor(() => {
      expect(screen.getByText("Leo Miller")).toBeInTheDocument();
    });

    const removeBtn = screen.getByRole("button", { name: /remove profile for leo miller/i });
    fireEvent.click(removeBtn);

    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(screen.getByText("Remove Child Profile?")).toBeInTheDocument();

    const confirmBtn = screen.getByRole("button", { name: /confirm remove/i });
    fireEvent.click(confirmBtn);

    await waitFor(() => {
      expect(identityApi.deleteChild).toHaveBeenCalledWith("child-1");
      expect(screen.getByText(/Child profile for Leo Miller was removed successfully/i)).toBeInTheDocument();
    });
  });
});
