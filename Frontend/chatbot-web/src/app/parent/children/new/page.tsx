"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { identityApi } from "@/lib/api/identity-client";
import { ShieldIcon } from "@/components/admin/admin-icons";

const RELATIONSHIP_OPTIONS = [
  "Mother",
  "Father",
  "Legal Guardian",
  "Grandparent",
  "Foster Parent",
  "Primary Caregiver",
];

export default function AddChildPage() {
  const router = useRouter();
  const [displayName, setDisplayName] = useState("");
  const [birthDate, setBirthDate] = useState("");
  const [relationshipType, setRelationshipType] = useState("Mother");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Maximum date is today (must be in past)
  const today = new Date().toISOString().split("T")[0];

  async function handleSubmit(event: React.FormEvent) {
    event.preventDefault();

    const trimmedName = displayName.trim();
    if (!trimmedName) {
      setError("Child name or display identifier is required.");
      return;
    }

    if (!birthDate) {
      setError("Date of birth is required to calibrate age-appropriate questions.");
      return;
    }

    const birth = new Date(birthDate);
    if (birth >= new Date()) {
      setError("Date of birth must be in the past.");
      return;
    }

    setSubmitting(true);
    setError(null);

    try {
      const child = await identityApi.createChild({
        displayName: trimmedName,
        birthDate,
        relationshipType,
      });
      // Navigate to the consent page for this new child so parent can grant screening consent
      router.push(`/parent/children/${child.id}/consent?newChild=true`);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to register child profile";
      setError(msg);
      setSubmitting(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="LEGAL ENROLLMENT // CHILD REGISTRATION"
        title="REGISTER / CHILD"
        subtitle="Record authorized pediatric ward information to calibrate developmental screening questionnaires"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/parent/children"
              className="admin-btn-secondary h-[44px] min-w-[150px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs"
            >
              <span>← ALL CHILDREN</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full max-w-2xl mx-auto min-w-0">
        <AdminAlert error={error} onRetry={() => setError(null)} />

        <div className="admin-card space-y-4">
          <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold uppercase">
                PEDIATRIC PATIENT INFORMATION
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Minimal required information collected to route age-calibrated developmental questionnaire items
              </p>
            </div>
          </div>

          <form onSubmit={handleSubmit} className="space-y-4 pt-1">
            {/* Child Identifier */}
            <div>
              <label htmlFor="child-name" className="admin-stat-label block text-xs mb-1">
                CHILD NAME OR PSEUDONYM *
              </label>
              <input
                id="child-name"
                type="text"
                required
                maxLength={160}
                placeholder="e.g. Leo Miller, Child A, etc."
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                className="admin-input w-full h-[40px] px-3 text-xs"
              />
              <p className="mt-1 text-[11px] text-[var(--admin-text-muted)]">
                A pseudonym or initials can be used if you prefer not to disclose the child&apos;s legal name.
              </p>
            </div>

            {/* Date of Birth */}
            <div>
              <label htmlFor="birth-date" className="admin-stat-label block text-xs mb-1">
                DATE OF BIRTH *
              </label>
              <input
                id="birth-date"
                type="date"
                required
                max={today}
                value={birthDate}
                onChange={(e) => setBirthDate(e.target.value)}
                className="admin-input w-full h-[40px] px-3 text-xs"
              />
              <p className="mt-1 text-[11px] text-[var(--admin-text-muted)]">
                Required to calibrate the screening instrument to your child&apos;s developmental age in months.
              </p>
            </div>

            {/* Relationship */}
            <div>
              <label htmlFor="relationship-type" className="admin-stat-label block text-xs mb-1">
                LEGAL GUARDIAN RELATIONSHIP *
              </label>
              <AdminSelect
                id="relationship-type"
                value={relationshipType}
                onChange={(val) => setRelationshipType(val)}
                options={RELATIONSHIP_OPTIONS}
                aria-label="Legal guardian relationship"
                className="w-full"
              />
            </div>

            {/* Data Privacy Notice */}
            <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded-[4px] text-xs text-[var(--admin-text-secondary)] leading-relaxed flex items-start gap-2.5">
              <ShieldIcon className="w-4 h-4 text-[var(--admin-text-primary)] flex-shrink-0 mt-0.5" />
              <div>
                <strong className="text-[var(--admin-text-primary)]">Institutional Privacy Assurance:</strong> This record is linked strictly to your authenticated caregiver profile. Access is restricted by institutional role-based access controls and requires verified parental consent.
              </div>
            </div>

            {/* Form Actions */}
            <div className="flex items-center justify-end gap-2.5 pt-4 border-t border-[var(--admin-border-subtle)]">
              <Link
                href="/parent/children"
                className="admin-btn-secondary h-[40px] px-5 text-xs font-semibold uppercase"
              >
                CANCEL
              </Link>
              <button
                type="submit"
                disabled={submitting}
                className="admin-btn-primary h-[40px] px-6 text-xs font-bold uppercase tracking-wider disabled:opacity-50"
              >
                {submitting ? "REGISTERING…" : "CONTINUE TO CONSENT →"}
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  );
}
