"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { identityApi, type UserProfile } from "@/lib/api/identity-client";
import { ShieldIcon, CheckIcon } from "@/components/admin/admin-icons";

export default function DoctorOnboardingPage() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  // Form fields
  const [displayName, setDisplayName] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("");
  const [medicalRegistrationNumber, setMedicalRegistrationNumber] = useState("");
  const [specialty, setSpecialty] = useState("");
  const [hospitalAffiliation, setHospitalAffiliation] = useState("");

  const loadOnboarding = useCallback(() => {
    setLoading(true);
    setError(null);
    identityApi
      .getDoctorProfile()
      .then((data) => {
        setProfile(data);
        setDisplayName(data.displayName ?? "");
        setPhoneNumber(data.phoneNumber ?? "");
        setMedicalRegistrationNumber(data.medicalRegistrationNumber ?? "");
        setSpecialty(data.specialty ?? "");
        setHospitalAffiliation(data.hospitalAffiliation ?? "");
      })
      .catch((err) => setError(err.message || "Failed to load doctor profile"))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    loadOnboarding();
  }, [loadOnboarding]);

  async function handleSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (!displayName.trim() || !medicalRegistrationNumber.trim() || !specialty.trim()) {
      setError("Please complete all required professional registration fields.");
      return;
    }

    setSaving(true);
    setError(null);
    setSuccess(null);

    try {
      const updated = await identityApi.submitDoctorOnboarding({
        displayName: displayName.trim(),
        phoneNumber: phoneNumber.trim() || null,
        medicalRegistrationNumber: medicalRegistrationNumber.trim(),
        specialty: specialty.trim(),
        hospitalAffiliation: hospitalAffiliation.trim() || null,
      });
      setProfile(updated);
      setSuccess("Professional details submitted. Your credentials are now queued for administrative verification.");
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Submission failed";
      setError(msg);
    } finally {
      setSaving(false);
    }
  }

  const status = profile?.doctorVerificationStatus ?? "PENDING";

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL CREDENTIALING // ONBOARDING"
        title="DOCTOR / VERIFICATION"
        subtitle="Only verified clinicians can access assigned patient assessment records and clinical summaries"
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadOnboarding} />

        {success && (
          <div className="p-3.5 rounded border border-emerald-500/30 bg-emerald-500/10 text-emerald-400 text-xs flex items-center justify-between shadow-sm">
            <span className="font-semibold">✓ {success}</span>
            <button
              type="button"
              onClick={() => setSuccess(null)}
              className="text-emerald-400 hover:text-emerald-300 ml-3"
            >
              ✕
            </button>
          </div>
        )}

        {loading ? (
          <div className="p-16 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading verification status…
          </div>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 flex-1">
            {/* Left 2 Columns: Credential Onboarding Form */}
            <div className="lg:col-span-2 admin-card space-y-4">
              <div className="pb-3 border-b border-[var(--admin-border)]">
                <h2 className="admin-card-title text-base font-bold">
                  MEDICAL CREDENTIAL SUBMISSION
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Institutional verification ensures only licensed practitioners access pediatric records
                </p>
              </div>

              <form onSubmit={handleSubmit} className="space-y-4">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="space-y-1">
                    <label htmlFor="onboardingName" className="admin-label block text-xs font-semibold">
                      CLINICIAN LEGAL NAME *
                    </label>
                    <input
                      id="onboardingName"
                      type="text"
                      value={displayName}
                      onChange={(e) => setDisplayName(e.target.value)}
                      placeholder="e.g. Dr. A. Sharma"
                      className="admin-input w-full h-10 px-3 text-xs"
                      required
                    />
                  </div>

                  <div className="space-y-1">
                    <label htmlFor="onboardingReg" className="admin-label block text-xs font-semibold">
                      MEDICAL REGISTRATION NUMBER *
                    </label>
                    <input
                      id="onboardingReg"
                      type="text"
                      value={medicalRegistrationNumber}
                      onChange={(e) => setMedicalRegistrationNumber(e.target.value)}
                      placeholder="e.g. MED-99482"
                      className="admin-input w-full h-10 px-3 text-xs font-mono"
                      required
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="space-y-1">
                    <label htmlFor="onboardingSpecialty" className="admin-label block text-xs font-semibold">
                      SPECIALTY *
                    </label>
                    <input
                      id="onboardingSpecialty"
                      type="text"
                      value={specialty}
                      onChange={(e) => setSpecialty(e.target.value)}
                      placeholder="e.g. Pediatric Neurology / Child Psychiatry"
                      className="admin-input w-full h-10 px-3 text-xs"
                      required
                    />
                  </div>

                  <div className="space-y-1">
                    <label htmlFor="onboardingHospital" className="admin-label block text-xs font-semibold">
                      HOSPITAL AFFILIATION
                    </label>
                    <input
                      id="onboardingHospital"
                      type="text"
                      value={hospitalAffiliation}
                      onChange={(e) => setHospitalAffiliation(e.target.value)}
                      placeholder="e.g. Metropolitan Children's Hospital"
                      className="admin-input w-full h-10 px-3 text-xs"
                    />
                  </div>
                </div>

                <div className="space-y-1">
                  <label htmlFor="onboardingPhone" className="admin-label block text-xs font-semibold">
                    CONTACT PHONE NUMBER
                  </label>
                  <input
                    id="onboardingPhone"
                    type="text"
                    value={phoneNumber}
                    onChange={(e) => setPhoneNumber(e.target.value)}
                    placeholder="+91 98765 43210"
                    className="admin-input w-full sm:max-w-xs h-10 px-3 text-xs"
                  />
                </div>

                <div className="pt-3 border-t border-[var(--admin-border)] flex items-center justify-between">
                  <span className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                    All credentials undergo administrative audit verification
                  </span>
                  <button
                    type="submit"
                    disabled={saving}
                    className="admin-btn-primary h-10 px-6 text-xs font-bold shadow-sm inline-flex items-center gap-2"
                  >
                    <CheckIcon className="w-4 h-4 text-inherit" />
                    <span>{saving ? "SUBMITTING CREDENTIALS…" : "SUBMIT FOR VERIFICATION"}</span>
                  </button>
                </div>
              </form>
            </div>

            {/* Right 1 Column: Verification State */}
            <div className="admin-card space-y-4">
              <div className="pb-3 border-b border-[var(--admin-border)]">
                <h3 className="admin-card-title text-base font-bold">VERIFICATION LIFECYCLE</h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Institutional credentialing milestone
                </p>
              </div>

              <div className="space-y-3 text-xs">
                <div>
                  <span className="text-[10px] text-[var(--admin-text-muted)] uppercase block font-mono">
                    CURRENT STATE
                  </span>
                  <span
                    className={`admin-badge mt-1 ${
                      status === "APPROVED"
                        ? "admin-badge-success"
                        : status === "PENDING"
                        ? "admin-badge-warning"
                        : "admin-badge-danger"
                    }`}
                  >
                    <span className="w-1.5 h-1.5 rounded-full bg-current" />
                    {status}
                  </span>
                </div>

                <div className="p-3 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[11px] text-[var(--admin-text-secondary)] leading-relaxed space-y-1.5">
                  <div className="font-bold uppercase text-[var(--admin-text-primary)]">
                    Audit Verification Rule
                  </div>
                  <p>
                    Administrative reviewers verify registration numbers against state and national medical licensing councils before unlocking patient clinical records.
                  </p>
                </div>

                {status === "APPROVED" && (
                  <div className="pt-2">
                    <Link
                      href="/doctor/dashboard"
                      className="admin-btn-primary w-full h-9 text-xs font-bold flex items-center justify-center gap-2"
                    >
                      <span>ENTER CLINICAL WORKSPACE →</span>
                    </Link>
                  </div>
                )}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
