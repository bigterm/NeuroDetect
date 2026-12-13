import { describe, it, expect } from "vitest";
import { formatDate, formatDateTime } from "./date";

describe("date utilities", () => {
  it("formats date to DD/MM/YYYY", () => {
    const d = new Date(2026, 10, 21); // November 21, 2026
    expect(formatDate(d)).toBe("21/11/2026");
  });

  it("pads single digit days and months", () => {
    const d = new Date(2026, 4, 3); // May 3, 2026
    expect(formatDate(d)).toBe("03/05/2026");
  });

  it("handles null and undefined gracefully", () => {
    expect(formatDate(null)).toBe("—");
    expect(formatDate(undefined)).toBe("—");
    expect(formatDate("")).toBe("—");
    expect(formatDate("invalid-date")).toBe("—");
  });

  it("formats date and time with DD/MM/YYYY and AM/PM", () => {
    const d = new Date(2026, 10, 21, 11, 53, 25);
    expect(formatDateTime(d)).toBe("21/11/2026, 11:53:25 AM");
  });

  it("formats PM times correctly", () => {
    const d = new Date(2026, 10, 21, 14, 30, 0);
    expect(formatDateTime(d)).toBe("21/11/2026, 02:30:00 PM");
  });
});
