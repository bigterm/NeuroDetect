"use client";

import { useEffect, useState } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminSwitch } from "@/components/admin/AdminSwitch";
import { AdminSelect } from "@/components/admin/AdminSelect";
import {
  SettingsIcon,
  ShieldIcon,
  CheckIcon,
  AlertCircleIcon,
} from "@/components/admin/admin-icons";
import { identityApi, type ConsentVersion } from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";

export default function AdminSettingsPage() {
  const [activeConsent, setActiveConsent] = useState<ConsentVersion | null>(null);
  const [loading, setLoading] = useState(true);
  const [savedNotice, setSavedNotice] = useState<string | null>(null);

  // Settings form states
  const [orgName, setOrgName] = useState("NeuroAI Institutional Health Center");
  const [contactEmail, setContactEmail] = useState("admin@neuroai.institution.org");
  const [sessionTimeoutMins, setSessionTimeoutMins] = useState("60");
  const [auditRetentionDays, setAuditRetentionDays] = useState("365");

  // System Toggles
  const [mfaEnforced, setMfaEnforced] = useState(true);
  const [autoAssignmentRouting, setAutoAssignmentRouting] = useState(true);
  const [aiDecisionSupport, setAiDecisionSupport] = useState(true);
  const [hipaaAuditStreaming, setHipaaAuditStreaming] = useState(true);
  const [maintenanceMode, setMaintenanceMode] = useState(false);

  useEffect(() => {
    try {
      const saved = window.localStorage.getItem("nd_admin_institutional_settings_v1");
      if (saved) {
        const parsed = JSON.parse(saved);
        if (typeof parsed.orgName === "string") setOrgName(parsed.orgName);
        if (typeof parsed.contactEmail === "string") setContactEmail(parsed.contactEmail);
        if (typeof parsed.sessionTimeoutMins === "string") setSessionTimeoutMins(parsed.sessionTimeoutMins);
        if (typeof parsed.auditRetentionDays === "string") setAuditRetentionDays(parsed.auditRetentionDays);
        if (typeof parsed.mfaEnforced === "boolean") setMfaEnforced(parsed.mfaEnforced);
        if (typeof parsed.autoAssignmentRouting === "boolean") setAutoAssignmentRouting(parsed.autoAssignmentRouting);
        if (typeof parsed.aiDecisionSupport === "boolean") setAiDecisionSupport(parsed.aiDecisionSupport);
        if (typeof parsed.hipaaAuditStreaming === "boolean") setHipaaAuditStreaming(parsed.hipaaAuditStreaming);
        if (typeof parsed.maintenanceMode === "boolean") setMaintenanceMode(parsed.maintenanceMode);
      }
    } catch {
      // ignore corrupted storage
    }

    identityApi
      .getActiveConsentVersion()
      .then(setActiveConsent)
      .catch(() => {})
      .finally(() => setLoading(false));
  }, []);

  const handleSave = (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    try {
      window.localStorage.setItem(
        "nd_admin_institutional_settings_v1",
        JSON.stringify({
          orgName,
          contactEmail,
          sessionTimeoutMins,
          auditRetentionDays,
          mfaEnforced,
          autoAssignmentRouting,
          aiDecisionSupport,
          hipaaAuditStreaming,
          maintenanceMode,
        }),
      );
    } catch {
      // ignore storage quota errors
    }
    setSavedNotice("Institutional configuration preferences updated successfully and persisted across reloads.");
    setTimeout(() => setSavedNotice(null), 4000);
  };

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="SYSTEM // CONFIGURATION"
        title="SYSTEM / SETTINGS"
        subtitle="Platform policies, preclinical regulatory notices, session lifetimes, and audit retention"
        actions={
          <button
            type="button"
            onClick={() => handleSave()}
            className="h-[44px] min-w-[185px] px-5 sm:px-6 text-[13px] font-bold rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-2 transition-colors cursor-pointer shadow-sm tracking-wide"
            aria-label="Save system configuration settings"
          >
            <CheckIcon className="w-4 h-4 text-inherit" />
            <span>SAVE SETTINGS</span>
          </button>
        }
      />

      <div className="flex-1 flex flex-col p-4 sm:p-5 lg:p-6 space-y-4 max-w-[1600px] w-full mx-auto min-h-0">
        {/* Top Summary Metrics: 4 Equal-Height Institutional KPI Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3.5 sm:gap-4 flex-shrink-0">
          {/* Card 1: Security Tier */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>SECURITY TIER</span>
                <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">
                  STRICT
                </span>
              </div>
              <div className="admin-stat-value text-emerald-600 dark:text-emerald-400">
                LEVEL 3
              </div>
              <div className="admin-stat-sub">MFA + cryptographic session telemetry</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ZERO-TRUST</span>
              <span className="text-[var(--admin-status-green)] font-semibold">
                &bull; ENFORCED
              </span>
            </div>
          </div>

          {/* Card 2: Regulatory Protocol */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>REGULATORY PROTOCOL</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  STATUTORY
                </span>
              </div>
              <div className="admin-stat-value">
                {activeConsent ? `v${activeConsent.version}` : "v1.0"}
              </div>
              <div className="admin-stat-sub">Active preclinical consent protocol</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>DECISION BOUNDARY</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                CLINICIAN REQUIRED
              </span>
            </div>
          </div>

          {/* Card 3: Inactivity Timeout */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>SESSION TIMEOUT</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  IDLE LOCK
                </span>
              </div>
              <div className="admin-stat-value font-mono">
                {sessionTimeoutMins}m
              </div>
              <div className="admin-stat-sub">Automated session expiry threshold</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ADMIN ACCESS</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                RE-AUTH PROTECTED
              </span>
            </div>
          </div>

          {/* Card 4: Audit Retention */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>AUDIT RETENTION</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  IMMUTABLE
                </span>
              </div>
              <div className="admin-stat-value font-mono">
                {auditRetentionDays}d
              </div>
              <div className="admin-stat-sub">Minimum event log preservation</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>COMPLIANCE</span>
              <span className="text-[var(--admin-status-green)] font-semibold">
                &bull; STATUTORY LEDGER
              </span>
            </div>
          </div>
        </div>

        {savedNotice && (
          <div className="p-3.5 rounded border border-emerald-500/30 bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 text-xs font-mono flex items-center gap-2">
            <CheckIcon className="w-4 h-4 flex-shrink-0" />
            <span>{savedNotice}</span>
          </div>
        )}

        <form onSubmit={handleSave} className="space-y-4 pb-6">
          {/* Section 1: Institutional Profile */}
          <div className="admin-card !p-5 space-y-4 border border-[var(--admin-border)] shadow-[var(--admin-shadow)] bg-[var(--admin-surface)]">
            <div className="pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h2 className="admin-card-title text-sm font-bold uppercase tracking-wider">
                  INSTITUTIONAL PROFILE
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Governing clinical organization identity and administrative contact details
                </p>
              </div>
              <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                ORG-NEUROAI-2026
              </span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label
                  htmlFor="orgName"
                  className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono"
                >
                  Healthcare Institution Name <span className="text-red-500">*</span>
                </label>
                <input
                  id="orgName"
                  type="text"
                  value={orgName}
                  onChange={(e) => setOrgName(e.target.value)}
                  className="admin-input w-full h-[40px] px-3.5 text-xs font-mono"
                  required
                />
              </div>

              <div className="space-y-1.5">
                <label
                  htmlFor="contactEmail"
                  className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono"
                >
                  Administrative IT Contact Email <span className="text-red-500">*</span>
                </label>
                <input
                  id="contactEmail"
                  type="email"
                  value={contactEmail}
                  onChange={(e) => setContactEmail(e.target.value)}
                  className="admin-input w-full h-[40px] px-3.5 text-xs font-mono"
                  required
                />
              </div>
            </div>
          </div>

          {/* Section 2: Operational Controls & Security Toggles */}
          <div className="admin-card !p-5 space-y-4 border border-[var(--admin-border)] shadow-[var(--admin-shadow)] bg-[var(--admin-surface)]">
            <div className="pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h2 className="admin-card-title text-sm font-bold uppercase tracking-wider">
                  OPERATIONAL CONTROLS &amp; TOGGLES
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Platform-wide clinical routing, security barriers, and telemetry switches
                </p>
              </div>
              <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">
                LIVE SWITCHES
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-4 pt-1">
              {/* Toggle 1 */}
              <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded transition-all hover:border-[var(--admin-border-strong)] flex flex-col justify-between gap-3 shadow-xs">
                <AdminSwitch
                  checked={autoAssignmentRouting}
                  onChange={setAutoAssignmentRouting}
                  label="AUTOMATED CLINICAL ASSIGNMENT"
                  description="Automatically match newly consented cases to eligible board-certified doctors based on current clinical caseload."
                />
                <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] font-mono">
                  <span className="text-[var(--admin-text-muted)]">STATUS:</span>
                  <span className={autoAssignmentRouting ? "text-emerald-600 dark:text-emerald-400 font-bold" : "text-[var(--admin-text-muted)]"}>
                    {autoAssignmentRouting ? "ENABLED" : "DISABLED"}
                  </span>
                </div>
              </div>

              {/* Toggle 2 */}
              <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded transition-all hover:border-[var(--admin-border-strong)] flex flex-col justify-between gap-3 shadow-xs">
                <AdminSwitch
                  checked={aiDecisionSupport}
                  onChange={setAiDecisionSupport}
                  label="PRECLINICAL AI DECISION SUPPORT"
                  description="Enable LLM and multimodal candidate suggestions for preliminary developmental screening sessions."
                />
                <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] font-mono">
                  <span className="text-[var(--admin-text-muted)]">STATUS:</span>
                  <span className={aiDecisionSupport ? "text-emerald-600 dark:text-emerald-400 font-bold" : "text-[var(--admin-text-muted)]"}>
                    {aiDecisionSupport ? "ENABLED" : "DISABLED"}
                  </span>
                </div>
              </div>

              {/* Toggle 3 */}
              <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded transition-all hover:border-[var(--admin-border-strong)] flex flex-col justify-between gap-3 shadow-xs">
                <AdminSwitch
                  checked={mfaEnforced}
                  onChange={setMfaEnforced}
                  label="STRICT TWO-FACTOR (MFA) ENFORCEMENT"
                  description="Require cryptographic TOTP / WebAuthn validation for all administrative and physician logins."
                />
                <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] font-mono">
                  <span className="text-[var(--admin-text-muted)]">STATUS:</span>
                  <span className={mfaEnforced ? "text-emerald-600 dark:text-emerald-400 font-bold" : "text-[var(--admin-text-muted)]"}>
                    {mfaEnforced ? "ENABLED" : "DISABLED"}
                  </span>
                </div>
              </div>

              {/* Toggle 4 */}
              <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded transition-all hover:border-[var(--admin-border-strong)] flex flex-col justify-between gap-3 shadow-xs">
                <AdminSwitch
                  checked={hipaaAuditStreaming}
                  onChange={setHipaaAuditStreaming}
                  label="REAL-TIME AUDIT TELEMETRY"
                  description="Cryptographically stream all immutable security events to institutional security monitoring endpoints."
                />
                <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] font-mono">
                  <span className="text-[var(--admin-text-muted)]">STATUS:</span>
                  <span className={hipaaAuditStreaming ? "text-emerald-600 dark:text-emerald-400 font-bold" : "text-[var(--admin-text-muted)]"}>
                    {hipaaAuditStreaming ? "ENABLED" : "DISABLED"}
                  </span>
                </div>
              </div>

              {/* Toggle 5 */}
              <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded transition-all hover:border-[var(--admin-border-strong)] flex flex-col justify-between gap-3 shadow-xs md:col-span-2">
                <AdminSwitch
                  checked={maintenanceMode}
                  onChange={setMaintenanceMode}
                  label="MAINTENANCE / READ-ONLY GUARD"
                  description="Lock screening inputs and case transitions during scheduled institutional database maintenance."
                />
                <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] font-mono">
                  <span className="text-[var(--admin-text-muted)]">MAINTENANCE STATUS:</span>
                  <span className={maintenanceMode ? "text-red-500 font-bold" : "text-emerald-600 dark:text-emerald-400 font-bold"}>
                    {maintenanceMode ? "ACTIVE (MAINTENANCE LOCK)" : "NORMAL OPERATION"}
                  </span>
                </div>
              </div>
            </div>
          </div>

          {/* Section 3: Preclinical Regulatory Compliance */}
          <div className="admin-card !p-5 space-y-4 border border-[var(--admin-border)] shadow-[var(--admin-shadow)] bg-[var(--admin-surface)]">
            <div className="pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h2 className="admin-card-title text-sm font-bold uppercase tracking-wider">
                  PRECLINICAL REGULATORY COMPLIANCE
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Algorithmic decision-support boundaries and active parental consent protocol
                </p>
              </div>
              {activeConsent && (
                <span className="admin-badge admin-badge-success text-[10px] font-mono">
                  <span className="admin-badge-dot" />
                  CONSENT v{activeConsent.version} ACTIVE
                </span>
              )}
            </div>

            <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded text-xs text-[var(--admin-text-secondary)] space-y-2 font-mono">
              <div className="flex items-center gap-2">
                <ShieldIcon className="w-4 h-4 text-emerald-600 dark:text-emerald-400 flex-shrink-0" />
                <span className="font-bold text-[var(--admin-text-primary)] uppercase text-[11px]">
                  Active Preclinical Statutory Notice:
                </span>
              </div>
              <p className="leading-relaxed text-[12px] text-[var(--admin-text-primary)] pl-6">
                &ldquo;NeuroDetect / NeuroAI is an experimental clinical decision-support and developmental screening platform undergoing pre-clinical algorithmic validation. It does NOT provide a final medical diagnosis. All questionnaire interpretations and AI candidate suggestions must be reviewed and confirmed by an authorized, board-certified healthcare clinician.&rdquo;
              </p>
            </div>

            {activeConsent && (
              <div className="font-mono text-xs text-[var(--admin-text-muted)] flex flex-col sm:flex-row justify-between gap-2 pt-2 border-t border-[var(--admin-border-subtle)]">
                <span>Consent Protocol Code: <strong className="text-[var(--admin-text-primary)]">{activeConsent.code}</strong></span>
                <span>Effective Date: <strong className="text-[var(--admin-text-primary)]">{formatDate(activeConsent.effectiveAt)}</strong></span>
              </div>
            )}
          </div>

          {/* Section 4: Authentication & Data Retention */}
          <div className="admin-card !p-5 space-y-4 border border-[var(--admin-border)] shadow-[var(--admin-shadow)] bg-[var(--admin-surface)]">
            <div className="pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h2 className="admin-card-title text-sm font-bold uppercase tracking-wider">
                  AUTHENTICATION &amp; DATA RETENTION
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Session lifetimes, idle termination barriers, and immutable ledger retention
                </p>
              </div>
              <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                AUDIT POLICY
              </span>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                  Session Inactivity Timeout
                </label>
                <AdminSelect
                  value={sessionTimeoutMins}
                  onChange={(val) => setSessionTimeoutMins(val)}
                  options={[
                    { value: "15", label: "15 Minutes (Strict Medical Security)" },
                    { value: "30", label: "30 Minutes" },
                    { value: "60", label: "60 Minutes (Standard Institutional)" },
                    { value: "120", label: "120 Minutes" },
                  ]}
                  className="w-full"
                  size="md"
                  aria-label="Select session inactivity timeout"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                  Audit Log Minimum Retention Policy
                </label>
                <AdminSelect
                  value={auditRetentionDays}
                  onChange={(val) => setAuditRetentionDays(val)}
                  options={[
                    { value: "90", label: "90 Days" },
                    { value: "180", label: "180 Days" },
                    { value: "365", label: "365 Days (1 Calendar Year - Standard)" },
                    { value: "1095", label: "3 Years (Statutory Clinical Trial Protocol)" },
                  ]}
                  className="w-full"
                  size="md"
                  aria-label="Select audit log minimum retention policy"
                />
              </div>
            </div>
          </div>
        </form>
      </div>
    </div>
  );
}
