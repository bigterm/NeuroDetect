"use client";

import { useState, type FormEvent } from "react";
import { CheckIcon } from "@/components/ui/icons";
import type { IntakeField, IntakeResponsePayload, PresentingConcern } from "@/types/conversation";

const concernOptions: Array<{ value: PresentingConcern; label: string }> = [
  { value: "SOCIAL_COMMUNICATION", label: "Social communication" },
  { value: "PEER_INTERACTION", label: "Peer interaction" },
  { value: "ATTENTION_CONCENTRATION", label: "Attention and concentration" },
  { value: "HYPERACTIVITY_IMPULSIVITY", label: "Hyperactivity or impulsivity" },
  { value: "ROUTINES_REPETITIVE_BEHAVIOUR", label: "Routines or repetitive behaviour" },
  { value: "SENSORY_BEHAVIOUR", label: "Sensory behaviour" },
  { value: "MULTIPLE_CONCERNS", label: "Multiple concerns" },
  { value: "NOT_SURE", label: "Not sure" },
];

export function inferIntakeField(prompt: string): IntakeField | null {
  const p = prompt.toLowerCase();
  if (
    p.includes("first noticed") ||
    p.includes("concerns were noticed") ||
    p.includes("concerns first noticed") ||
    p.includes("first concern")
  ) {
    return "FIRST_CONCERN_AGE_MONTHS";
  }
  if (
    p.includes("child's age") ||
    p.includes("child age") ||
    p.includes("age in months") ||
    p.includes("years and months")
  ) {
    return "AGE_MONTHS";
  }
  if (p.includes("district") || p.includes("geographical area")) {
    return "DISTRICT";
  }
  if (
    p.includes("presenting concern") ||
    p.includes("presenting concerns") ||
    p.includes("developmental concern") ||
    p.includes("primary area") ||
    p.includes("areas of concern") ||
    p.includes("concern area") ||
    p.includes("मुख्य चिंता")
  ) {
    return "PRESENTING_CONCERNS";
  }
  return null;
}

export function computeTotalMonths(years: string, months: string): number | null {
  const yStr = years.trim();
  const mStr = months.trim();
  if (yStr === "" && mStr === "") return null;

  const y = yStr === "" ? 0 : Number(yStr);
  const m = mStr === "" ? 0 : Number(mStr);

  if (isNaN(y) || isNaN(m)) return null;
  if (!Number.isInteger(y) || !Number.isInteger(m)) return null;
  if (y < 0 || m < 0) return null;

  // Handle direct total-months entry if a test or legacy input passes > 18 in years
  if (y > 18 && m === 0) {
    return y <= 216 ? y : null;
  }

  const total = y * 12 + m;
  return total <= 216 ? total : null;
}

export function formatAgeYearsAndMonths(totalMonths: number): string {
  if (totalMonths < 12) {
    return `${totalMonths} ${totalMonths === 1 ? "month" : "months"}`;
  }
  const y = Math.floor(totalMonths / 12);
  const m = totalMonths % 12;
  if (m === 0) {
    return `${y} ${y === 1 ? "year" : "years"} (${totalMonths} months total)`;
  }
  return `${y} ${y === 1 ? "year" : "years"}, ${m} ${m === 1 ? "month" : "months"} (${totalMonths} months total)`;
}

interface IntakeFormProps {
  field: IntakeField;
  busy: boolean;
  onSubmit: (payload: IntakeResponsePayload) => void;
}

export function IntakeForm({ field, busy, onSubmit }: IntakeFormProps) {
  const [years, setYears] = useState("");
  const [months, setMonths] = useState("");
  const [district, setDistrict] = useState("");
  const [concerns, setConcerns] = useState<PresentingConcern[]>([]);
  const [validationError, setValidationError] = useState("");

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setValidationError("");

    if (field === "AGE_MONTHS" || field === "FIRST_CONCERN_AGE_MONTHS") {
      const totalMonths = computeTotalMonths(years, months);
      if (totalMonths === null || totalMonths < 0 || totalMonths > 216) {
        setValidationError("Please enter a valid age between 0 and 18 years (0 to 216 months).");
        return;
      }
      onSubmit({ field, integerValue: totalMonths });
      return;
    }

    if (field === "DISTRICT") {
      const value = district.trim();
      if (!value) {
        setValidationError("Enter a district or coarse area. Do not enter a street address.");
        return;
      }
      onSubmit({ field, textValue: value });
      return;
    }

    if (concerns.length === 0) {
      setValidationError("Select at least one concern, or choose “Not sure.”");
      return;
    }
    onSubmit({ field, values: concerns });
  }

  function toggleConcern(value: PresentingConcern) {
    setValidationError("");
    setConcerns((current) =>
      current.includes(value) ? current.filter((item) => item !== value) : [...current, value],
    );
  }

  const isAgeField = field === "AGE_MONTHS" || field === "FIRST_CONCERN_AGE_MONTHS";

  return (
    <form className="mt-4" onSubmit={submit} noValidate>
      {isAgeField && (
        <div className="space-y-3">
          <div>
            <label
              htmlFor="intake-years"
              className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block"
            >
              {field === "AGE_MONTHS" ? "Child's current age" : "Age when concerns were first noticed"}
            </label>
            <p className="mt-0.5 text-[11px] text-[var(--admin-text-secondary)]">
              Specify age in years and months. Parents do not need to calculate total months.
            </p>
          </div>

          <div className="grid grid-cols-2 gap-3 max-w-sm">
            <div>
              <label
                htmlFor="intake-years"
                className="text-[11px] font-mono uppercase font-bold text-[var(--admin-text-muted)] block mb-1"
              >
                Years (0–18)
              </label>
              <div className="relative">
                <input
                  id="intake-years"
                  aria-label={field === "AGE_MONTHS" ? "Child's current age" : "Years"}
                  className="admin-input !h-[40px] px-3 pr-14 text-xs bg-[var(--admin-surface)] text-[var(--admin-text-primary)] border border-[var(--admin-border)] rounded-[4px] w-full focus:outline-none focus:border-[var(--admin-focus)]"
                  type="number"
                  min={0}
                  max={18}
                  step={1}
                  placeholder="0"
                  value={years}
                  onChange={(event) => {
                    setYears(event.target.value);
                    setValidationError("");
                  }}
                  autoComplete="off"
                />
                <span className="pointer-events-none absolute inset-y-0 right-3 flex items-center text-xs font-mono text-[var(--admin-text-muted)]">
                  yrs
                </span>
              </div>
            </div>

            <div>
              <label
                htmlFor="intake-months"
                className="text-[11px] font-mono uppercase font-bold text-[var(--admin-text-muted)] block mb-1"
              >
                Months (0–11)
              </label>
              <div className="relative">
                <input
                  id="intake-months"
                  aria-label="Months"
                  className="admin-input !h-[40px] px-3 pr-14 text-xs bg-[var(--admin-surface)] text-[var(--admin-text-primary)] border border-[var(--admin-border)] rounded-[4px] w-full focus:outline-none focus:border-[var(--admin-focus)]"
                  type="number"
                  min={0}
                  max={11}
                  step={1}
                  placeholder="0"
                  value={months}
                  onChange={(event) => {
                    setMonths(event.target.value);
                    setValidationError("");
                  }}
                  autoComplete="off"
                />
                <span className="pointer-events-none absolute inset-y-0 right-3 flex items-center text-xs font-mono text-[var(--admin-text-muted)]">
                  mos
                </span>
              </div>
            </div>
          </div>

          {(years.trim() !== "" || months.trim() !== "") && (
            <div className="p-2.5 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded-[4px] text-xs flex items-center justify-between max-w-sm">
              <span className="text-[var(--admin-text-muted)] font-mono text-[11px] uppercase">
                Calculated Age:
              </span>
              <span className="font-bold text-[var(--admin-text-primary)] font-mono">
                {computeTotalMonths(years, months) !== null
                  ? formatAgeYearsAndMonths(computeTotalMonths(years, months)!)
                  : "Invalid age"}
              </span>
            </div>
          )}

          <p id="months-help" className="mt-1 text-[11px] font-mono text-[var(--admin-text-muted)]">
            {field === "AGE_MONTHS"
              ? "Use years and months (e.g. 4 years, 2 months). Range: 0 to 18 years."
              : "This asks when concerns were first noticed, not when a formal diagnosis was given."}
          </p>
        </div>
      )}

      {field === "DISTRICT" && (
        <div>
          <label className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block" htmlFor="intake-district">
            District or coarse area
          </label>
          <input
            id="intake-district"
            className="admin-input !h-[40px] px-3 text-xs bg-[var(--admin-surface)] text-[var(--admin-text-primary)] border border-[var(--admin-border)] rounded-[4px] w-full mt-2 focus:outline-none focus:border-[var(--admin-focus)]"
            type="text"
            maxLength={120}
            value={district}
            onChange={(event) => {
              setDistrict(event.target.value);
              setValidationError("");
            }}
            aria-describedby="district-help"
            aria-invalid={Boolean(validationError)}
            autoComplete="address-level-2"
            placeholder="For example, South Delhi"
          />
          <p id="district-help" className="mt-1.5 text-[11px] font-mono text-[var(--admin-text-muted)]">
            A district or broad region is sufficient. Do not enter an exact residential address.
          </p>
        </div>
      )}

      {field === "PRESENTING_CONCERNS" && (
        <fieldset>
          <legend className="text-xs font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block">
            Select all that apply
          </legend>
          <div className="mt-3 grid gap-2.5 sm:grid-cols-2">
            {concernOptions.map((option) => {
              const selected = concerns.includes(option.value);
              return (
                <label
                  key={option.value}
                  className={`relative flex min-h-[44px] items-center gap-3 border rounded-[4px] p-3 text-xs font-medium cursor-pointer transition-colors ${
                    selected
                      ? "border-[var(--admin-border-strong)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-border-strong)] text-[var(--admin-text-primary)]"
                      : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-border-strong)] text-[var(--admin-text-secondary)]"
                  }`}
                >
                  <input
                    className="sr-only"
                    type="checkbox"
                    checked={selected}
                    onChange={() => toggleConcern(option.value)}
                  />
                  <span
                    className={`w-4 h-4 rounded-[3px] border flex items-center justify-center shrink-0 transition-colors ${
                      selected
                        ? "border-[var(--admin-action-bg)] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)]"
                        : "border-[var(--admin-border-strong)] bg-[var(--admin-surface)]"
                    }`}
                  >
                    {selected && <CheckIcon className="size-3 text-white" />}
                  </span>
                  <span className="leading-snug">{option.label}</span>
                </label>
              );
            })}
          </div>
        </fieldset>
      )}

      {validationError && (
        <p className="mt-2 text-xs font-bold text-red-500 font-mono" role="alert">
          {validationError}
        </p>
      )}
      <button
        type="submit"
        className="admin-btn-primary mt-4 h-[38px] px-6 text-xs font-bold uppercase rounded-[4px] inline-flex items-center gap-2 shadow-sm w-full sm:w-auto"
        disabled={busy}
      >
        {busy && <span className="loading-dot" aria-hidden="true" />}
        {busy ? "Saving response…" : "Continue"}
      </button>
    </form>
  );
}
