"use client";

import { use, useEffect, useState } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  identityApi,
  type AdminDoctorQueueItem,
} from "@/lib/api/identity-client";
import { formatDate, formatDateTime } from "@/lib/utils/date";

export default function AdminDoctorDetailPage({
  params,
}: {
  params: Promise<{ doctorId: string }>;
}) {
  const { doctorId } = use(params);

  const [doctor, setDoctor] = useState<AdminDoctorQueueItem | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Decision form state (empty by default to avoid accidental re-approval)
  const [decisionStatus, setDecisionStatus] = useState<string>("");
  const [notes, setNotes] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [decisionSuccess, setDecisionSuccess] = useState<string | null>(null);
  const [decisionError, setDecisionError] = useState<string | null>(null);

  // Copy feedback state
  const [copiedId, setCopiedId] = useState(false);
  const [copiedEmail, setCopiedEmail] = useState(false);

  const loadDoctor = () => {
    setLoading(true);
    identityApi
      .getAdminDoctorDetail(doctorId)
      .then((data) => {
        setDoctor(data);
        setError(null);
      })
      .catch((err) => setError(err.message || "Failed to load doctor verification record"))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadDoctor();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [doctorId]);

  const handleCopyId = () => {
    const fullId = doctor?.id || doctorId;
    if (!fullId) return;
    navigator.clipboard.writeText(fullId);
    setCopiedId(true);
    setTimeout(() => setCopiedId(false), 2000);
  };

  const handleCopyEmail = () => {
    if (!doctor?.email) return;
    navigator.clipboard.writeText(doctor.email);
    setCopiedEmail(true);
    setTimeout(() => setCopiedEmail(false), 2000);
  };

  const handleDecision = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!doctor) return;
    if (!decisionStatus) {
      setDecisionError("Please select a new verification decision.");
      return;
    }
    if (!notes.trim()) {
      setDecisionError("Administrative review notes are required.");
      return;
    }

    setSubmitting(true);
    setDecisionError(null);
    setDecisionSuccess(null);

    try {
      await identityApi.reviewAdminDoctorVerification(doctorId, {
        status: decisionStatus as "APPROVED" | "REJECTED" | "SUSPENDED" | "PENDING",
        notes: notes.trim(),
      });
      setDecisionSuccess(`Clinician verification status successfully updated to ${decisionStatus}.`);
      setNotes("");
      setDecisionStatus("");
      loadDoctor();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to record doctor verification decision";
      setDecisionError(msg);
    } finally {
      setSubmitting(false);
    }
  };

  // Format doctor display name without duplicating "Dr."
  const rawDisplayName = doctor?.displayName?.trim() || "";
  const displayDoctorName = rawDisplayName
    ? /^dr\.?\s+/i.test(rawDisplayName)
      ? rawDisplayName
      : `Dr. ${rawDisplayName}`
    : "Clinician Profile";

  const DECISION_SELECT_OPTIONS = [
    { value: "", label: "Select an action..." },
    { value: "APPROVED", label: "Approve (Grant Clinical Review Rights)" },
    { value: "SUSPENDED", label: "Suspend (Temporarily Revoke Access)" },
    { value: "REJECTED", label: "Reject (Deny Application)" },
    { value: "PENDING", label: "Pending (Keep in Verification Queue)" },
  ];

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="DOCTOR REGISTRY // CREDENTIAL AUDIT"
        title={displayDoctorName}
        subtitle={
          doctor
            ? `${doctor.specialty || "General Pediatrics"} · ${doctor.hospitalAffiliation || "Independent Practice"}`
            : `Provider ID: ${doctorId}`
        }
        actions={
          <Link
            href="/admin/doctors"
            className="admin-btn-secondary h-8 px-3.5 text-xs font-semibold inline-flex items-center gap-1.5 cursor-pointer"
          >
            <span>&larr;</span>
            <span>Back to Queue</span>
          </Link>
        }
      />

      <div className="p-4 sm:p-6 space-y-5 max-w-[1600px] w-full mx-auto">
        {loading ? (
          <div className="admin-card p-12 text-center text-xs text-[var(--admin-text-muted)] font-mono uppercase tracking-wider">
            Loading clinician dossier&hellip;
          </div>
        ) : error || !doctor ? (
          <AdminAlert error={error || "Doctor profile not found."} onRetry={loadDoctor} />
        ) : (
          <>
            {/* Header Identity & Quick Metadata Banner */}
            <div className="admin-card !p-4 sm:!p-5 border-l-4 border-l-[var(--admin-text-primary)]">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                  <h1 className="text-2xl sm:text-[28px] font-extrabold tracking-tight text-[var(--admin-text-primary)] leading-tight">
                    {displayDoctorName}
                  </h1>
                  <p className="text-[13px] sm:text-sm text-[var(--admin-text-secondary)] font-medium mt-1">
                    {doctor.specialty || "General Pediatrics"} &middot; {doctor.hospitalAffiliation || "Independent Practice"}
                  </p>
                </div>

                {/* Technical Identifier (Provider ID) with Copy button */}
                <div className="flex items-center gap-2 self-start sm:self-center font-mono text-xs text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] px-3 py-1.5 rounded">
                  <span className="uppercase text-[10px] font-bold tracking-wider">Provider ID:</span>
                  <span className="text-[var(--admin-text-primary)] font-medium" title={doctor.id || doctorId}>
                    {(doctor.id || doctorId).length > 20
                      ? `${(doctor.id || doctorId).slice(0, 8)}…${(doctor.id || doctorId).slice(-6)}`
                      : doctor.id || doctorId}
                  </span>
                  <button
                    type="button"
                    onClick={handleCopyId}
                    className="ml-1 px-2 py-0.5 rounded border border-[var(--admin-border-strong)] hover:bg-[var(--admin-surface-hover)] text-[10px] uppercase font-mono tracking-wider text-[var(--admin-text-primary)] transition-colors cursor-pointer"
                    aria-label="Copy full provider UUID"
                  >
                    {copiedId ? "Copied!" : "Copy ID"}
                  </button>
                </div>
              </div>
            </div>

            {/* Asymmetrical 2-Column Institutional Grid (Left ~65%, Right ~35%) */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
              {/* Left Column (Col-span 8 ≈ 65%): Read-Only Credential Dossier & Verification History */}
              <div className="lg:col-span-8 space-y-5">
                {/* Read-Only Credential Audit */}
                <div className="admin-card !p-5 shadow-[var(--admin-shadow)]">
                  <div className="admin-card-header pb-3 border-b border-[var(--admin-border)] flex flex-wrap items-center justify-between gap-2">
                    <h2 className="admin-card-title text-sm">CLINICAL CREDENTIALS</h2>
                    <div className="flex items-center gap-2">
                      <span className="text-[10px] uppercase font-mono text-[var(--admin-text-muted)] tracking-wider">
                        VERIFICATION:
                      </span>
                      <span
                        className={`h-[24px] px-2.5 text-[11px] font-semibold tracking-wider uppercase inline-flex items-center gap-1.5 rounded admin-badge ${
                          doctor.doctorVerificationStatus === "APPROVED"
                            ? "admin-badge-success"
                            : doctor.doctorVerificationStatus === "PENDING"
                            ? "admin-badge-warning"
                            : "admin-badge-error"
                        }`}
                      >
                        <span className="admin-badge-dot" />
                        {doctor.doctorVerificationStatus}
                      </span>

                      <span className="text-[10px] uppercase font-mono text-[var(--admin-text-muted)] tracking-wider ml-1">
                        ACCOUNT:
                      </span>
                      <span
                        className={`h-[24px] px-2.5 text-[11px] font-semibold tracking-wider uppercase inline-flex items-center gap-1.5 rounded admin-badge ${
                          doctor.active ? "admin-badge-success" : "admin-badge-neutral"
                        }`}
                      >
                        <span className="admin-badge-dot" />
                        {doctor.active ? "ACTIVE" : "INACTIVE"}
                      </span>
                    </div>
                  </div>

                  {/* Clean Read-Only Sections (Not disabled inputs) */}
                  <div className="space-y-4 pt-4">
                    {/* Professional Registration */}
                    <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                      <span className="text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block mb-1">
                        PROFESSIONAL REGISTRATION
                      </span>
                      <div className="text-[18px] sm:text-[19px] font-semibold font-mono text-[var(--admin-text-primary)] tabular-nums tracking-tight">
                        {doctor.medicalRegistrationNumber || "Not recorded"}
                      </div>
                    </div>

                    {/* Clinical Specialty & Hospital Affiliation */}
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                      <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                        <span className="text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block mb-1">
                          CLINICAL SPECIALTY
                        </span>
                        <div className="text-[14px] sm:text-[15px] font-medium text-[var(--admin-text-primary)] leading-normal">
                          {doctor.specialty || "General Pediatrics"}
                        </div>
                      </div>

                      <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                        <span className="text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block mb-1">
                          HOSPITAL / AFFILIATION
                        </span>
                        <div className="text-[14px] sm:text-[15px] font-medium text-[var(--admin-text-primary)] leading-normal">
                          {doctor.hospitalAffiliation || "Independent Practice"}
                        </div>
                      </div>
                    </div>

                    {/* Contact Information (Detailed Profile Only) */}
                    <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                      <span className="text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] block mb-1">
                        CONTACT INFORMATION
                      </span>
                      <div className="flex flex-wrap items-center justify-between gap-2 pt-0.5">
                        <a
                          href={`mailto:${doctor.email || ""}`}
                          className="text-sm font-mono text-[var(--admin-text-primary)] hover:underline"
                        >
                          {doctor.email || "No email on record"}
                        </a>
                        {doctor.email && (
                          <button
                            type="button"
                            onClick={handleCopyEmail}
                            className="px-2.5 py-1 rounded border border-[var(--admin-border)] hover:bg-[var(--admin-surface-hover)] text-[11px] font-mono uppercase tracking-wider text-[var(--admin-text-secondary)] transition-colors cursor-pointer"
                          >
                            {copiedEmail ? "Copied!" : "Copy Email"}
                          </button>
                        )}
                      </div>
                    </div>
                  </div>

                  {/* Audit & Submission Metadata Footer */}
                  <div className="mt-5 pt-3.5 border-t border-[var(--admin-border)] flex flex-wrap items-center justify-between gap-2 text-xs text-[var(--admin-text-muted)] font-mono">
                    <span>
                      Submitted: {doctor.verificationSubmittedAt ? formatDateTime(doctor.verificationSubmittedAt) : "—"}
                    </span>
                    <span>
                      Last Reviewed: {doctor.verificationReviewedAt ? formatDateTime(doctor.verificationReviewedAt) : "Never"}
                    </span>
                  </div>
                </div>

                {/* Verification History / Notes Archive */}
                <div className="admin-card !p-5 shadow-[var(--admin-shadow)]">
                  <div className="admin-card-header pb-2.5 border-b border-[var(--admin-border)]">
                    <h2 className="admin-card-title text-sm">VERIFICATION HISTORY</h2>
                  </div>

                  {doctor.verificationNotes ? (
                    <div className="pt-3 space-y-2">
                      <div className="flex items-center justify-between text-xs font-mono text-[var(--admin-text-muted)]">
                        <span>LATEST AUDIT RECORD</span>
                        <span>{doctor.verificationReviewedAt ? formatDate(doctor.verificationReviewedAt) : "Historical"}</span>
                      </div>
                      <div className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded font-mono text-xs text-[var(--admin-text-secondary)] whitespace-pre-wrap leading-relaxed">
                        {doctor.verificationNotes}
                      </div>
                    </div>
                  ) : (
                    <div className="py-8 text-center text-xs text-[var(--admin-text-muted)] font-mono">
                      No previous verification decisions recorded.
                    </div>
                  )}
                </div>
              </div>

              {/* Right Column (Col-span 4 ≈ 35%): Action Center & Case Assignments */}
              <div className="lg:col-span-4 space-y-5">
                {/* Decision Action Center */}
                <div className="admin-card !p-5 shadow-[var(--admin-shadow)]">
                  <div className="admin-card-header pb-2.5 border-b border-[var(--admin-border)]">
                    <h2 className="admin-card-title text-sm">ACTION CENTER</h2>
                  </div>

                  {/* Current Verification Status Display */}
                  <div className="pt-3 pb-3 border-b border-[var(--admin-border-subtle)]">
                    <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider block mb-1">
                      CURRENT VERIFICATION
                    </span>
                    <span
                      className={`h-[25px] px-2.5 text-[11px] font-semibold tracking-wider uppercase inline-flex items-center gap-1.5 rounded admin-badge ${
                        doctor.doctorVerificationStatus === "APPROVED"
                          ? "admin-badge-success"
                          : doctor.doctorVerificationStatus === "PENDING"
                          ? "admin-badge-warning"
                          : "admin-badge-error"
                      }`}
                    >
                      <span className="admin-badge-dot" />
                      {doctor.doctorVerificationStatus}
                    </span>
                  </div>

                  {decisionSuccess && (
                    <div className="mt-3 p-3 rounded border border-emerald-500/30 bg-emerald-500/10 text-emerald-400 text-xs font-mono">
                      {decisionSuccess}
                    </div>
                  )}
                  <AdminAlert error={decisionError} className="mt-3" />

                  <form onSubmit={handleDecision} className="space-y-4 pt-3">
                    <div className="space-y-1.5">
                      <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider">
                        NEW DECISION
                      </label>
                      <AdminSelect
                        value={decisionStatus}
                        onChange={(val) => setDecisionStatus(val)}
                        options={DECISION_SELECT_OPTIONS}
                        className="w-full"
                        size="md"
                        aria-label="Select new clinician verification decision"
                      />
                    </div>

                    {/* Cautionary Explanations for Destructive Transitions */}
                    {decisionStatus === "SUSPENDED" && (
                      <div className="p-3 bg-[var(--admin-status-amber-bg)] border border-[var(--admin-status-amber-border)] rounded text-xs text-[var(--admin-status-amber)] leading-relaxed font-mono">
                        Caution: Suspending will temporarily revoke this clinician&apos;s ability to review and sign off on screening sessions.
                      </div>
                    )}
                    {decisionStatus === "REJECTED" && (
                      <div className="p-3 bg-[var(--admin-status-red-bg)] border border-[var(--admin-status-red-border)] rounded text-xs text-[var(--admin-status-red)] leading-relaxed font-mono">
                        Warning: Rejecting will deny this clinician&apos;s credentials and prevent access to clinical reviews.
                      </div>
                    )}

                    <div className="space-y-1.5">
                      <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider">
                        AUDIT NOTES (REQUIRED)
                      </label>
                      <textarea
                        rows={3}
                        value={notes}
                        onChange={(e) => setNotes(e.target.value)}
                        placeholder="Enter clinical credential audit findings, board verification notes, or decision rationale..."
                        className="admin-input w-full h-24 py-2 px-3 text-xs font-mono leading-relaxed resize-none"
                        required
                      />
                    </div>

                    <button
                      type="submit"
                      className="admin-btn-primary w-full h-9 text-xs font-bold uppercase tracking-wider cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed"
                      disabled={submitting || !decisionStatus || !notes.trim()}
                    >
                      {submitting ? "Recording Decision..." : "Record Status Decision"}
                    </button>
                  </form>
                </div>

                {/* Case Assignments Panel */}
                <div className="admin-card !p-5 shadow-[var(--admin-shadow)]">
                  <h3 className="admin-card-title text-sm mb-1">CASE ASSIGNMENTS</h3>
                  <p className="text-xs text-[var(--admin-text-secondary)] mb-4 leading-relaxed">
                    Manage eligible child ASD/ADHD screening cases assigned to this clinician.
                  </p>
                  <Link
                    href={`/admin/assignments?doctor=${encodeURIComponent(doctor.displayName || "")}`}
                    className="admin-btn-secondary w-full text-center h-8 px-3 text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <span>Manage Assignments</span>
                    <span aria-hidden="true">&rarr;</span>
                  </Link>
                </div>
              </div>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
