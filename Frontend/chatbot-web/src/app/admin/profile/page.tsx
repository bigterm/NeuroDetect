"use client";

import { useEffect, useState } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { identityApi, type UserProfile } from "@/lib/api/identity-client";

export default function AdminProfilePage() {
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    identityApi
      .getProfile()
      .then(setProfile)
      .catch((err) => setError(err.message || "Failed to load administrator profile"))
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="SYSTEM // ADMINISTRATOR PROFILE"
        title="ADMIN / PROFILE"
        subtitle="Active institutional administrator credentials, security clearance, and session info"
      />

      <div className="p-3 sm:p-4 space-y-3 max-w-[1200px] w-full">
        {loading ? (
          <div className="p-8 text-center text-xs text-[var(--admin-text-muted)] font-mono uppercase tracking-wider">
            Loading administrator profile&hellip;
          </div>
        ) : error || !profile ? (
          <div className="p-3 rounded border border-red-500/30 bg-red-500/10 text-red-400 text-sm">
            {error || "Profile could not be loaded."}
          </div>
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-3">
            {/* Left 2 Cols: Identity & Security Clearance */}
            <div className="lg:col-span-2 space-y-3">
              <div className="admin-card">
                <div className="admin-card-header pb-2 border-b border-[var(--admin-border)]">
                  <div>
                    <h2 className="admin-card-title">CREDENTIAL IDENTITY</h2>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                      Verified institutional system administrator
                    </p>
                  </div>
                  <span className="admin-badge admin-badge-success">ROLE_ADMIN</span>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs font-mono mt-4">
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">DISPLAY NAME</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {profile.displayName || "Administrator"}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">INSTITUTIONAL EMAIL</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {profile.email || "—"}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">ACCOUNT TYPE</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {profile.accountType}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">ACCOUNT STATUS</span>
                    <span className="text-sm font-bold text-emerald-400">
                      {profile.active ? "ACTIVE & AUTHORIZED" : "RESTRICTED"}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded sm:col-span-2">
                    <span className="text-[var(--admin-text-muted)] block mb-1">KEYCLOAK IDENTITY SUBJECT</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)] break-all">
                      {profile.subject}
                    </span>
                  </div>
                </div>
              </div>

              {/* Security Privileges */}
              <div className="admin-card">
                <div className="admin-card-header pb-2 border-b border-[var(--admin-border)]">
                  <h2 className="admin-card-title">ADMINISTRATIVE PRIVILEGES</h2>
                </div>

                <div className="space-y-2 mt-4 text-xs text-[var(--admin-text-secondary)]">
                  <div className="flex items-center gap-2">
                    <span className="text-emerald-400 font-bold font-mono">✓</span>
                    <span>Full operational control over clinician verification & onboarding queue</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="text-emerald-400 font-bold font-mono">✓</span>
                    <span>Doctor-patient case assignment and access revocation rights</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="text-emerald-400 font-bold font-mono">✓</span>
                    <span>Questionnaire instrument drafting, question authoring & version publishing</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="text-emerald-400 font-bold font-mono">✓</span>
                    <span>Platform user directory management & account suspension execution</span>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="text-emerald-400 font-bold font-mono">✓</span>
                    <span>Cryptographic security audit trail and research cohort data export</span>
                  </div>
                </div>
              </div>
            </div>

            {/* Right Col: Session Actions */}
            <div className="space-y-3">
              <div className="admin-card">
                <h3 className="admin-card-title mb-2">SESSION CONTROL</h3>
                <p className="text-xs text-[var(--admin-text-secondary)] mb-4 leading-relaxed">
                  Conclude your current administrative session. Session cookies and BFF authentication tokens will be securely revoked.
                </p>
                <a
                  href="/auth/logout"
                  className="admin-btn-secondary text-red-500 border-red-500/30 hover:bg-red-500/10 w-full text-center"
                >
                  Sign Out Securely
                </a>
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
