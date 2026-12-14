"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSelect, type SelectOption } from "@/components/admin/AdminSelect";
import { identityApi, type UserProfile } from "@/lib/api/identity-client";
import { ThemeToggle } from "@/components/auth/ThemeToggle";
import { CheckIcon, ProfileIcon, LogOutIcon } from "@/components/admin/admin-icons";

const PREFERRED_LANGUAGE_OPTIONS: SelectOption<"en" | "hi" | "hi-Latn">[] = [
  { value: "en", label: "English" },
  { value: "hi", label: "Hindi (हिंदी)" },
  { value: "hi-Latn", label: "Hinglish / Roman Hindi" },
];

export default function ParentProfilePage() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  // Form fields
  const [displayName, setDisplayName] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("");
  const [preferredLanguage, setPreferredLanguage] = useState<"en" | "hi" | "hi-Latn">("en");

  const loadProfile = useCallback(() => {
    setLoading(true);
    setError(null);
    identityApi.getProfile()
      .then((data) => {
        setProfile(data);
        setDisplayName(data.displayName ?? "");
        setPhoneNumber(data.phoneNumber ?? "");
        if (data.preferredLanguage === "hi" || data.preferredLanguage === "hi-Latn") {
          setPreferredLanguage(data.preferredLanguage);
        } else {
          setPreferredLanguage("en");
        }
      })
      .catch((err) => setError(err.message || "Failed to load profile"))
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
      const updated = await identityApi.updateProfile({
        displayName: displayName.trim(),
        phoneNumber: phoneNumber.trim() || null,
        preferredLanguage,
      });
      setProfile(updated);
      setSuccess("Profile settings updated successfully.");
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
      setPreferredLanguage(
        profile.preferredLanguage === "hi" || profile.preferredLanguage === "hi-Latn"
          ? profile.preferredLanguage
          : "en"
      );
      setError(null);
      setSuccess(null);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="ACCOUNT SETTINGS // CAREGIVER PROFILE"
        title="MY / PROFILE"
        subtitle="Manage your personal details, language preferences, and account security"
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full max-w-4xl mx-auto min-w-0">
        <AdminAlert error={error} onRetry={loadProfile} />

        {success && (
          <div className="p-4 bg-emerald-500/10 border border-emerald-500/20 text-emerald-600 rounded-[4px] text-xs font-semibold flex items-center gap-2">
            <CheckIcon className="w-4 h-4 text-emerald-500 flex-shrink-0" />
            <span>{success}</span>
          </div>
        )}

        {/* 3 Metric Cards */}
        {profile && (
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
            <div className="admin-stat-card !h-[128px] flex flex-col justify-between !p-5">
              <div>
                <div className="admin-stat-label">REGISTERED IDENTITY</div>
                <div className="admin-stat-value text-[var(--admin-text-primary)] text-base font-bold truncate">
                  {profile.email ?? "Caregiver Account"}
                </div>
                <div className="admin-stat-sub">Verified email on record</div>
              </div>
              <div className="pt-2 border-t border-[var(--admin-border-subtle)] text-[10px] text-[var(--admin-text-muted)] font-mono">
                Keycloak ID: Verified
              </div>
            </div>

            <div className="admin-stat-card !h-[128px] flex flex-col justify-between !p-5">
              <div>
                <div className="admin-stat-label">PREFERRED LANGUAGE</div>
                <div className="admin-stat-value text-emerald-500 text-xl font-bold uppercase truncate">
                  {preferredLanguage === "hi"
                    ? "HINDI (हिंदी)"
                    : preferredLanguage === "hi-Latn"
                    ? "HINGLISH"
                    : "ENGLISH"}
                </div>
                <div className="admin-stat-sub">Screening dialogue calibration</div>
              </div>
              <div className="pt-2 border-t border-[var(--admin-border-subtle)] text-[10px] text-[var(--admin-text-muted)] font-mono">
                Questionnaire Localization
              </div>
            </div>

            <div className="admin-stat-card !h-[128px] flex flex-col justify-between !p-5">
              <div>
                <div className="admin-stat-label">ACCOUNT ROLE</div>
                <div className="admin-stat-value text-[var(--admin-text-primary)] text-xl font-bold">
                  CAREGIVER
                </div>
                <div className="admin-stat-sub">Parent / Legal Guardian Access</div>
              </div>
              <div className="pt-2 border-t border-[var(--admin-border-subtle)] text-[10px] text-[var(--admin-text-muted)] font-mono">
                Scope: Authorized Children Only
              </div>
            </div>
          </div>
        )}

        {loading ? (
          <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading profile information…
          </div>
        ) : profile && (
          <div className="space-y-4">
            {/* Profile Form Card */}
            <form onSubmit={handleSave} className="admin-card space-y-4">
              <h2 className="admin-card-title text-base font-bold uppercase border-b border-[var(--admin-border)] pb-2">
                CAREGIVER DETAILS
              </h2>

              <div className="space-y-4 pt-1">
                {/* Read-Only Verified Email */}
                <div>
                  <label className="admin-stat-label block text-xs mb-1">
                    VERIFIED EMAIL ADDRESS
                  </label>
                  <input
                    type="text"
                    disabled
                    value={profile.email ?? "No email provided"}
                    className="admin-input w-full h-[40px] px-3 text-xs bg-[var(--admin-surface-subtle)] text-[var(--admin-text-muted)] cursor-not-allowed"
                  />
                  <p className="mt-1 text-[11px] text-[var(--admin-text-muted)]">
                    Managed by Keycloak institutional authentication.
                  </p>
                </div>

                {/* Full Name */}
                <div>
                  <label htmlFor="display-name" className="admin-stat-label block text-xs mb-1">
                    FULL NAME *
                  </label>
                  <input
                    id="display-name"
                    type="text"
                    required
                    maxLength={160}
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    placeholder="Enter your full legal name"
                    className="admin-input w-full h-[40px] px-3 text-xs"
                  />
                </div>

                {/* Optional Phone Number */}
                <div>
                  <label htmlFor="phone-number" className="admin-stat-label block text-xs mb-1">
                    CONTACT PHONE NUMBER (OPTIONAL)
                  </label>
                  <input
                    id="phone-number"
                    type="tel"
                    maxLength={40}
                    value={phoneNumber}
                    onChange={(e) => setPhoneNumber(e.target.value)}
                    placeholder="+91 XXXXX XXXXX"
                    className="admin-input w-full h-[40px] px-3 text-xs"
                  />
                </div>

                {/* Language Preference */}
                <div>
                  <label htmlFor="preferred-language" className="admin-stat-label block text-xs mb-1">
                    PREFERRED INTAKE LANGUAGE
                  </label>
                  <AdminSelect<"en" | "hi" | "hi-Latn">
                    id="preferred-language"
                    value={preferredLanguage}
                    onChange={(val) => setPreferredLanguage(val)}
                    options={PREFERRED_LANGUAGE_OPTIONS}
                    aria-label="Preferred intake language"
                    className="w-full"
                  />
                </div>
              </div>

              <div className="flex items-center justify-end gap-2.5 pt-4 border-t border-[var(--admin-border-subtle)]">
                <button
                  type="button"
                  onClick={handleCancel}
                  className="admin-btn-secondary h-[40px] px-5 text-xs font-semibold uppercase"
                >
                  RESET
                </button>
                <button
                  type="submit"
                  disabled={saving}
                  className="admin-btn-primary h-[40px] px-6 text-xs font-bold uppercase tracking-wider disabled:opacity-50"
                >
                  {saving ? "SAVING…" : "SAVE CHANGES"}
                </button>
              </div>
            </form>

            {/* Theme & Session Security Card */}
            <div className="admin-card space-y-4">
              <h2 className="admin-card-title text-base font-bold uppercase border-b border-[var(--admin-border)] pb-2">
                THEME & SESSION SECURITY
              </h2>

              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 pt-1">
                <div>
                  <div className="text-xs font-bold text-[var(--admin-text-primary)] uppercase">
                    COLOR THEME MODE
                  </div>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Toggle between Light Mode (default) and High-Contrast Dark Mode
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <ThemeToggle className="admin-btn-secondary h-9 px-4 text-xs font-semibold uppercase" />
                </div>
              </div>

              <div className="pt-3 border-t border-[var(--admin-border-subtle)] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                <div>
                  <div className="text-xs font-bold text-[var(--admin-text-primary)] uppercase">
                    AUTHENTICATED SESSION
                  </div>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Sign out to invalidate your active session token and clear cached health records
                  </p>
                </div>
                <a
                  href="/auth/logout"
                  className="admin-btn-secondary !text-red-500 !border-red-500/30 hover:!bg-red-500/10 h-9 px-4 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-1.5"
                >
                  <LogOutIcon className="w-3.5 h-3.5" />
                  <span>SIGN OUT</span>
                </a>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
