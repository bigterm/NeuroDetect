"use client";

import { useCallback, useEffect, useState, use } from "react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  identityApi,
  type ChildDetail,
  type ConsentVersion,
  type ConsentStatus,
} from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";
import { ShieldIcon, CheckIcon, AlertCircleIcon } from "@/components/admin/admin-icons";

export default function ConsentPage({
  params,
}: {
  params: Promise<{ childId: string }>;
}) {
  const { childId } = use(params);
  const router = useRouter();
  const searchParams = useSearchParams();
  const wasRequired = searchParams.get("required") === "true";
  const wasNewChild = searchParams.get("newChild") === "true";

  const [child, setChild] = useState<ChildDetail | null>(null);
  const [consentVersion, setConsentVersion] = useState<ConsentVersion | null>(null);
  const [consentStatus, setConsentStatus] = useState<ConsentStatus | null>(null);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [withdrawing, setWithdrawing] = useState(false);
  const [confirmWithdrawOpen, setConfirmWithdrawOpen] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  // Explicit checkbox must NEVER be prechecked
  const [agreed, setAgreed] = useState(false);

  const loadConsent = useCallback(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      identityApi.getChild(childId),
      identityApi.getActiveConsentVersion(),
      identityApi.getChildConsent(childId),
    ])
      .then(([childData, versionData, statusData]) => {
        setChild(childData);
        setConsentVersion(versionData);
        setConsentStatus(statusData);
      })
      .catch((err) => setError(err.message || "Failed to load consent details"))
      .finally(() => setLoading(false));
  }, [childId]);

  useEffect(() => {
    loadConsent();
  }, [loadConsent]);

  async function handleGrantConsent() {
    if (!agreed) {
      setError("You must explicitly review and check the agreement box to provide consent.");
      return;
    }
    if (!consentVersion) return;

    setSubmitting(true);
    setError(null);
    setSuccess(null);

    try {
      await identityApi.recordConsent(childId, consentVersion.id);
      const updatedStatus = await identityApi.getChildConsent(childId);
      setConsentStatus(updatedStatus);
      setSuccess("Consent agreement has been successfully recorded in the audit ledger.");
      setAgreed(false);

      if (wasRequired || wasNewChild) {
        setTimeout(() => {
          router.push(`/parent/children/${childId}`);
        }, 1200);
      }
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to record consent";
      setError(msg);
    } finally {
      setSubmitting(false);
    }
  }

  function handleWithdrawConsent() {
    setConfirmWithdrawOpen(true);
  }

  async function executeWithdrawConsent() {
    setConfirmWithdrawOpen(false);
    setWithdrawing(true);
    setError(null);
    setSuccess(null);

    try {
      await identityApi.withdrawConsent(childId);
      const updatedStatus = await identityApi.getChildConsent(childId);
      setConsentStatus(updatedStatus);
      setSuccess("Consent has been successfully withdrawn. New data collection is blocked.");
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to withdraw consent";
      setError(msg);
    } finally {
      setWithdrawing(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="LEGAL GOVERNANCE // CAREGIVER CONSENT"
        title="PARENTAL / CONSENT"
        subtitle={
          child
            ? `Data collection, privacy authorization, and clinical screening consent for ${child.displayName}`
            : "Data collection, privacy authorization, and clinical screening consent"
        }
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href={`/parent/children/${childId}`}
              className="admin-btn-secondary h-[44px] min-w-[150px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs"
            >
              <span>← BACK TO PROFILE</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full max-w-4xl mx-auto min-w-0">
        <AdminAlert error={error} onRetry={loadConsent} />

        {success && (
          <div className="p-4 bg-emerald-500/10 border border-emerald-500/20 text-emerald-600 rounded-[4px] text-xs font-semibold flex items-center gap-2">
            <CheckIcon className="w-4 h-4 text-emerald-500 flex-shrink-0" />
            <span>{success}</span>
          </div>
        )}

        {wasRequired && !consentStatus?.hasActiveConsent && (
          <div className="p-4 bg-amber-500/10 border border-amber-500/20 text-amber-600 rounded-[4px] text-xs font-semibold flex items-center gap-2">
            <AlertCircleIcon className="w-4 h-4 text-amber-500 flex-shrink-0" />
            <span>Consent is legally required before any screening questions can be administered.</span>
          </div>
        )}

        {loading ? (
          <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
            Loading institutional consent agreement…
          </div>
        ) : consentVersion && consentStatus && (
          <div className="space-y-4">
            {/* Status Strip */}
            <div className="admin-card !p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div className="flex items-center gap-3">
                <div
                  className={`w-9 h-9 rounded-[4px] border flex items-center justify-center ${
                    consentStatus.hasActiveConsent
                      ? "bg-emerald-500/10 border-emerald-500/30 text-emerald-500"
                      : "bg-amber-500/10 border-amber-500/30 text-amber-500"
                  }`}
                >
                  <ShieldIcon className="w-4 h-4" />
                </div>
                <div>
                  <div className="text-xs font-bold text-[var(--admin-text-primary)] uppercase">
                    {consentStatus.hasActiveConsent ? "ACTIVE CONSENT ON FILE" : "NO ACTIVE CONSENT ON RECORD"}
                  </div>
                  <div className="text-[11px] text-[var(--admin-text-muted)] font-mono">
                    {consentStatus.hasActiveConsent
                      ? `Recorded: ${consentStatus.grantedAt ? formatDate(consentStatus.grantedAt) : "On Record"}`
                      : "Signature required prior to clinical screening intake"}
                  </div>
                </div>
              </div>

              {consentStatus.hasActiveConsent && (
                <button
                  type="button"
                  disabled={withdrawing}
                  onClick={handleWithdrawConsent}
                  className="admin-btn-secondary !text-red-500 !border-red-500/30 hover:!bg-red-500/10 h-8 px-3 text-xs font-semibold uppercase self-start sm:self-auto disabled:opacity-50"
                >
                  {withdrawing ? "WITHDRAWING…" : "WITHDRAW CONSENT"}
                </button>
              )}
            </div>

            {/* Agreement Document Card */}
            <div className="admin-card space-y-4">
              <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                <div>
                  <h2 className="admin-card-title text-base font-bold uppercase">
                    {consentVersion.title}
                  </h2>
                  <p className="text-xs text-[var(--admin-text-muted)] font-mono mt-0.5">
                    Version Code: {consentVersion.code || `v${consentVersion.version}`} • Effective: {formatDate(consentVersion.effectiveAt)}
                  </p>
                </div>
              </div>

              {/* Scrollable Document Text */}
              <div className="max-h-72 overflow-y-auto border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] p-4 rounded-[4px] text-xs leading-relaxed text-[var(--admin-text-secondary)] space-y-3 font-mono">
                <p className="font-bold text-[var(--admin-text-primary)]">
                  1. PURPOSE OF DEVELOPMENTAL SCREENING
                </p>
                <p>
                  NeuroAI provides digital adaptive screening tools to identify early developmental patterns associated with Autism Spectrum Disorder (ASD) and Attention-Deficit/Hyperactivity Disorder (ADHD). This questionnaire is an assistive screening instrument designed to support—not replace—formal pediatric medical evaluation.
                </p>
                <p className="font-bold text-[var(--admin-text-primary)]">
                  2. PRIVACY & HEALTH DATA PROTECTION
                </p>
                <p>
                  All responses, audio samples, and behavioral observations are encrypted in transit and at rest. Access is strictly limited to authorized caregivers and licensed clinical reviewers assigned to your child&apos;s case. Your data will never be sold or used for commercial marketing.
                </p>
                <p className="font-bold text-[var(--admin-text-primary)]">
                  3. CLINICAL REVIEW & REPORT RELEASE
                </p>
                <p>
                  Upon questionnaire submission, screening responses are reviewed by assigned clinicians. Official screening reports will be made available directly in this portal once approved by the clinical team.
                </p>
                <p className="font-bold text-[var(--admin-text-primary)]">
                  4. VOLUNTARY PARTICIPATION & WITHDRAWAL
                </p>
                <p>
                  Your participation is completely voluntary. You may withdraw this consent at any time through this portal, which will immediately cease new screening collection.
                </p>
              </div>

              {/* Explicit Consent Confirmation (button click only — never auto-submits on checkbox toggle) */}
              <div className="space-y-4 pt-2">
                <label
                  className={`flex items-start gap-3 p-3 border rounded-[4px] cursor-pointer transition-colors ${
                    agreed
                      ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)]"
                      : "border-[var(--admin-border)] bg-[var(--admin-surface)] hover:border-[var(--admin-text-muted)]"
                  }`}
                >
                  <input
                    type="checkbox"
                    checked={agreed}
                    onChange={(e) => setAgreed(e.target.checked)}
                    className="mt-0.5 w-4 h-4 rounded border-[var(--admin-border)] accent-[var(--admin-action-bg)] focus:ring-0 cursor-pointer"
                  />
                  <span className="text-xs text-[var(--admin-text-primary)] font-medium leading-relaxed">
                    I confirm that I am the authorized parent or legal guardian of this child, and I explicitly grant consent for developmental screening data collection, question answering, and clinician review.
                  </span>
                </label>

                <div className="flex items-center justify-end gap-2.5 pt-3 border-t border-[var(--admin-border-subtle)]">
                  <Link
                    href={`/parent/children/${childId}`}
                    className="admin-btn-secondary h-[40px] px-5 text-xs font-semibold uppercase"
                  >
                    CANCEL
                  </Link>
                  <button
                    type="button"
                    disabled={submitting || !agreed}
                    onClick={handleGrantConsent}
                    className="admin-btn-primary h-[40px] px-6 text-xs font-bold uppercase tracking-wider disabled:opacity-40 disabled:cursor-not-allowed"
                  >
                    {submitting ? "RECORDING CONSENT…" : "RECORD & GRANT CONSENT →"}
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}
      </div>

      {confirmWithdrawOpen && (
        <div
          role="dialog"
          aria-modal="true"
          className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4"
        >
          <div className="admin-card w-full max-w-md space-y-4 p-5 border border-[var(--admin-border-strong)]">
            <div className="space-y-1">
              <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                Withdraw Parental Consent?
              </h3>
              <p className="text-xs text-[var(--admin-text-secondary)] leading-relaxed">
                Withdrawing consent will immediately prevent starting any new screening assessments for{" "}
                <strong className="text-[var(--admin-text-primary)]">{child?.displayName || "this child"}</strong>{" "}
                until consent is granted again.
              </p>
            </div>
            <div className="flex items-center justify-end gap-2 pt-3 border-t border-[var(--admin-border)]">
              <button
                type="button"
                onClick={() => setConfirmWithdrawOpen(false)}
                className="admin-btn-secondary h-9 px-4 text-xs font-semibold"
              >
                CANCEL
              </button>
              <button
                type="button"
                onClick={executeWithdrawConsent}
                disabled={withdrawing}
                className="h-9 px-4 text-xs font-bold uppercase rounded-[4px] bg-red-600 hover:bg-red-700 text-white"
              >
                CONFIRM WITHDRAWAL
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
