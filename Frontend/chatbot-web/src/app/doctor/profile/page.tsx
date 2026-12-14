"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { ThemeToggle } from "@/components/auth/ThemeToggle";
import { identityApi, type UserProfile } from "@/lib/api/identity-client";
import {
  ProfileIcon,
  ShieldIcon,
  CheckIcon,
} from "@/components/admin/admin-icons";

export default function DoctorProfilePage() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  // Form fields
  const [displayName, setDisplayName] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("");
  const [preferredLanguage, setPreferredLanguage] = useState<"en" | "hi" | "hi-Latn">("en");
  const [medicalRegistrationNumber, setMedicalRegistrationNumber] = useState("");
  const [specialty, setSpecialty] = useState("");
  const [hospitalAffiliation, setHospitalAffiliation] = useState("");

  const loadProfile = useCallback(() => {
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
        if (data.preferredLanguage === "hi" || data.preferredLanguage === "hi-Latn") {
          setPreferredLanguage(data.preferredLanguage);
        } else {
          setPreferredLanguage("en");
        }
      })
      .catch((err) => setError(err.message || "Failed to load doctor profile"))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  async function handleSave(event: React.FormEvent) {
    event.preventDefault();
    if (!displayName.trim()) {
      setError("Full name is required.");
      return;
    }

    setSaving(true);
    setError(null);
    setSuccess(null);

    try {
      const updated = await identityApi.updateDoctorProfile({
        displayName: displayName.trim(),
        phoneNumber: phoneNumber.trim() || null,
        preferredLanguage,
        medicalRegistrationNumber: medicalRegistrationNumber.trim() || null,
        specialty: specialty.trim() || null,
        hospitalAffiliation: hospitalAffiliation.trim() || null,
      });
      setProfile(updated);
      setSuccess(
        updated.doctorVerificationStatus === "PENDING"
          ? "Profile updated. Because professional credentials were changed, your status has been set to PENDING for re-verification."
          : "Doctor profile updated successfully."
      );
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to update profile";
      setError(msg);
    } finally {
      setSaving(false);
    }
  }

  function handleCancel() {
    if (profile) {
      setDisplayName(profile.displayName ?? "");
      setPhoneNumber(profile.phoneNumber ?? "");
      setMedicalRegistrationNumber(profile.medicalRegistrationNumber ?? "");
      setSpecialty(profile.specialty ?? "");
      setHospitalAffiliation(profile.hospitalAffiliation ?? "");
      setPreferredLanguage(
        profile.preferredLanguage === "hi" || profile.preferredLanguage === "hi-Latn"
          ? profile.preferredLanguage
          : "en"
      );
      setError(null);
      setSuccess(null);
    }
  }

  const status = profile?.doctorVerificationStatus ?? "PENDING";

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL WORKSPACE // ACCOUNT SETTINGS"
        title="DOCTOR / PROFILE"
        subtitle="Professional credentials, verification status, and institutional affiliation"
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadProfile} />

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
            Loading professional profile…
          </div>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 flex-1">
            {/* Left 2 Columns: Profile Edit Form */}
            <div className="lg:col-span-2 admin-card space-y-4">
              <div className="pb-3 border-b border-[var(--admin-border)]">
                <h2 className="admin-card-title text-base font-bold">
                  PROFESSIONAL CREDENTIALS
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Update verified clinical registry information and contact preferences
                </p>
              </div>

              <form onSubmit={handleSave} className="space-y-4">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="space-y-1">
                    <label htmlFor="displayName" className="admin-label block text-xs font-semibold">
                      FULL CLINICIAN NAME *
                    </label>
                    <input
                      id="displayName"
                      type="text"
                      value={displayName}
                      onChange={(e) => setDisplayName(e.target.value)}
                      placeholder="e.g. Dr. A. Sharma, MD"
                      className="admin-input w-full h-10 px-3 text-xs"
                      required
                    />
                  </div>

                  <div className="space-y-1">
                    <label htmlFor="emailAddress" className="admin-label block text-xs font-semibold">
                      INSTITUTIONAL EMAIL
                    </label>
                    <input
                      id="emailAddress"
                      type="text"
                      value={profile?.email ?? ""}
                      disabled
                      className="admin-input w-full h-10 px-3 text-xs opacity-60 cursor-not-allowed bg-[var(--admin-surface-subtle)]"
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="space-y-1">
                    <label htmlFor="regNumber" className="admin-label block text-xs font-semibold">
                      MEDICAL REGISTRATION NUMBER
                    </label>
                    <input
                      id="regNumber"
                      type="text"
                      value={medicalRegistrationNumber}
                      onChange={(e) => setMedicalRegistrationNumber(e.target.value)}
                      placeholder="e.g. MED-99482"
                      className="admin-input w-full h-10 px-3 text-xs font-mono"
                    />
                  </div>

                  <div className="space-y-1">
                    <label htmlFor="phoneNumber" className="admin-label block text-xs font-semibold">
                      PHONE NUMBER
                    </label>
                    <input
                      id="phoneNumber"
                      type="text"
                      value={phoneNumber}
                      onChange={(e) => setPhoneNumber(e.target.value)}
                      placeholder="+91 98765 43210"
                      className="admin-input w-full h-10 px-3 text-xs"
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div className="space-y-1">
                    <label htmlFor="specialtyField" className="admin-label block text-xs font-semibold">
                      CLINICAL SPECIALTY
                    </label>
                    <input
                      id="specialtyField"
                      type="text"
                      value={specialty}
                      onChange={(e) => setSpecialty(e.target.value)}
                      placeholder="e.g. Pediatric Neurology"
                      className="admin-input w-full h-10 px-3 text-xs"
                    />
                  </div>

                  <div className="space-y-1">
                    <label htmlFor="hospitalField" className="admin-label block text-xs font-semibold">
                      HOSPITAL AFFILIATION
                    </label>
                    <input
                      id="hospitalField"
                      type="text"
                      value={hospitalAffiliation}
                      onChange={(e) => setHospitalAffiliation(e.target.value)}
                      placeholder="e.g. Metropolitan Children's Hospital"
                      className="admin-input w-full h-10 px-3 text-xs"
                    />
                  </div>
                </div>

                <div className="space-y-1">
                  <label className="admin-label block text-xs font-semibold">
                    INTERFACE LANGUAGE PREFERENCE
                  </label>
                  <AdminSelect
                    value={preferredLanguage}
                    onChange={(val) => setPreferredLanguage(val as "en" | "hi" | "hi-Latn")}
                    options={[
                      { value: "en", label: "English (Default)" },
                      { value: "hi", label: "Hindi (हिन्दी)" },
                      { value: "hi-Latn", label: "Hinglish (Hindi in Latin script)" },
                    ]}
                    className="w-full sm:max-w-xs"
                    aria-label="Language preference"
                  />
                </div>

                <div className="pt-3 border-t border-[var(--admin-border)] flex items-center justify-between">
                  <button
                    type="button"
                    onClick={handleCancel}
                    className="admin-btn-secondary h-10 px-4 text-xs font-semibold"
                  >
                    RESET
                  </button>
                  <button
                    type="submit"
                    disabled={saving}
                    className="admin-btn-primary h-10 px-6 text-xs font-bold shadow-sm inline-flex items-center gap-2"
                  >
                    <CheckIcon className="w-4 h-4 text-inherit" />
                    <span>{saving ? "SAVING CHANGES…" : "SAVE PROFILE CHANGES"}</span>
                  </button>
                </div>
              </form>
            </div>

            {/* Right 1 Column: Credential Verification Status */}
            <div className="space-y-4">
              <div className="admin-card space-y-3">
                <div className="pb-3 border-b border-[var(--admin-border)]">
                  <h3 className="admin-card-title text-base font-bold">VERIFICATION STATUS</h3>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Institutional credentials review state
                  </p>
                </div>

                <div className="space-y-2 text-xs">
                  <div>
                    <span className="text-[10px] text-[var(--admin-text-muted)] uppercase block font-mono">
                      CURRENT CREDENTIAL STATE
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

                  <div>
                    <span className="text-[10px] text-[var(--admin-text-muted)] uppercase block font-mono">
                      IDENTITY ID (KEYCLOAK)
                    </span>
                    <span className="font-mono text-[var(--admin-text-secondary)] text-[11px] break-all">
                      {profile?.id ?? "—"}
                    </span>
                  </div>
                </div>

                <div className="pt-3 border-t border-[var(--admin-border)]">
                  <Link
                    href="/doctor/onboarding"
                    className="admin-btn-secondary w-full h-8 text-xs font-semibold flex items-center justify-center gap-1.5"
                  >
                    <ShieldIcon className="w-3.5 h-3.5 text-inherit" />
                    <span>CREDENTIAL ONBOARDING VIEW</span>
                  </Link>
                </div>
              </div>

              {/* Theme & Session Station */}
              <div className="admin-card space-y-3">
                <div className="pb-3 border-b border-[var(--admin-border)]">
                  <h3 className="admin-card-title text-base font-bold">WORKSPACE THEME</h3>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Toggle high-contrast monochrome display mode
                  </p>
                </div>

                <div className="flex items-center justify-between text-xs">
                  <span className="text-[var(--admin-text-secondary)]">Switch Light / Dark Theme</span>
                  <ThemeToggle className="admin-btn-secondary h-8 w-8 !p-0 inline-flex items-center justify-center" />
                </div>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
