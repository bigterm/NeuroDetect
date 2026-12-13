"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  identityApi,
  type DoctorDashboardStats,
} from "@/lib/api/identity-client";
import { reviewApi, type ClinicalReviewSummary } from "@/lib/api/review-client";
import { formatDate } from "@/lib/utils/date";
import {
  ReviewIcon,
  UsersIcon,
  AssessmentIcon,
  ShieldIcon,
} from "@/components/admin/admin-icons";

export default function DoctorDashboardPage() {
  const [stats, setStats] = useState<DoctorDashboardStats | null>(null);
  const [reviews, setReviews] = useState<ClinicalReviewSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [st, revs] = await Promise.all([
        identityApi.getDoctorDashboardStats(),
        reviewApi.getMyReviews().catch(() => []),
      ]);
      setStats(st);
      setReviews(revs);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load clinical dashboard";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const isVerified = stats?.verificationStatus === "APPROVED" && stats?.active;
  const inProgressCount = reviews.filter(
    (r) => r.reviewStatus !== "RELEASED" && r.reviewStatus !== "APPROVED"
  ).length;
  const completedCount = reviews.filter(
    (r) => r.reviewStatus === "APPROVED" || r.reviewStatus === "RELEASED"
  ).length;

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL WORKSPACE // AUTHORIZED REVIEWER"
        title="DOCTOR / OVERVIEW"
        subtitle="Your assigned patients, screening assessments, and clinical review workload"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/doctor/cases?status=AWAITING_REVIEW"
              className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
            >
              <ReviewIcon className="w-4 h-4 text-inherit" />
              <span>REVIEW QUEUE →</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadDashboard} />

        {/* Doctor Verification Alert Banner if unapproved */}
        {!loading && stats && !isVerified && (
          <div className="p-4 rounded border border-amber-500/30 bg-amber-500/10 text-amber-500 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 shadow-sm">
            <div className="flex items-center gap-3">
              <span className="p-2 rounded bg-amber-500/20 text-amber-400">
                <ShieldIcon className="w-5 h-5" />
              </span>
              <div>
                <div className="font-bold uppercase tracking-wider text-xs">
                  Credential Verification: {stats.verificationStatus}
                </div>
                <p className="text-xs text-[var(--admin-text-secondary)] mt-0.5">
                  Your medical registration credentials are currently {stats.verificationStatus.toLowerCase()}. Case assessments will become fully accessible once verified.
                </p>
              </div>
            </div>
            <Link
              href="/doctor/onboarding"
              className="admin-btn-secondary h-8 px-3 text-xs font-semibold self-start sm:self-auto shrink-0"
            >
              CHECK STATUS →
            </Link>
          </div>
        )}

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: My Patients */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">MY PATIENTS</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  stats?.assignedCaseCount ?? 0
                )}
              </div>
              <div className="admin-stat-sub">Consented cases in clinical pool</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ASSIGNMENT SCOPE</span>
              <span className="font-semibold text-emerald-500">• ACTIVE GRANTS</span>
            </div>
          </div>

          {/* Card 2: Pending Reviews */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">PENDING REVIEWS</div>
              <div className="admin-stat-value text-amber-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  stats?.casesAwaitingReview ?? 0
                )}
              </div>
              <div className="admin-stat-sub">Screenings awaiting clinician signoff</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>TRIAGE PRIORITY</span>
              <span className="font-semibold text-amber-500">
                {(stats?.casesAwaitingReview ?? 0) > 0 ? "ACTION REQUIRED" : "QUEUE CLEAR"}
              </span>
            </div>
          </div>

          {/* Card 3: Reviews in Progress */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">REVIEWS IN PROGRESS</div>
              <div className="admin-stat-value text-blue-400">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  inProgressCount
                )}
              </div>
              <div className="admin-stat-sub">Draft observations saved</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>WORKFLOW PIPELINE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">IN PROGRESS</span>
            </div>
          </div>

          {/* Card 4: Completed Reviews */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">COMPLETED REVIEWS</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  completedCount
                )}
              </div>
              <div className="admin-stat-sub">Final clinical opinions signed</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>DIAGNOSTIC ARCHIVE</span>
              <span className="font-semibold text-emerald-500">FINALIZED</span>
            </div>
          </div>
        </div>

        {/* Priority Review Queue & Workspace Panels */}
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-4 flex-1">
          {/* Priority Review Queue (2 Columns) */}
          <div className="lg:col-span-2 admin-card flex flex-col space-y-4">
            <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
              <div>
                <h2 className="admin-card-title text-base font-bold">PRIORITY CLINICAL WORKLIST</h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Screening cases assigned to your account requiring clinical review
                </p>
              </div>
              <Link
                href="/doctor/cases"
                className="text-xs font-bold text-[var(--admin-text-primary)] hover:underline"
              >
                VIEW ALL CASES →
              </Link>
            </div>

            <div className="admin-table-container flex-1">
              {loading ? (
                <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                  Loading clinical worklist…
                </div>
              ) : !stats || !stats.recentCases || stats.recentCases.length === 0 ? (
                <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-1">
                  <div className="font-bold text-[var(--admin-text-primary)] uppercase">
                    NO CASES CURRENTLY ASSIGNED
                  </div>
                  <p className="text-xs">
                    Your assigned patients will appear here once clinical administration links consented cases to your workspace.
                  </p>
                </div>
              ) : (
                <table className="admin-table">
                  <thead>
                    <tr>
                      <th>CASE REF</th>
                      <th>PATIENT</th>
                      <th>ASSIGNED DATE</th>
                      <th>REVIEW STATUS</th>
                      <th className="text-right">ACTION</th>
                    </tr>
                  </thead>
                  <tbody>
                    {stats.recentCases.map((c) => (
                      <tr key={c.caseId}>
                        <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                          {c.caseReference}
                        </td>
                        <td>
                          <div className="font-semibold text-[var(--admin-text-primary)]">
                            {c.childDisplayName}
                          </div>
                          <div className="text-[11px] text-[var(--admin-text-muted)]">
                            Age: {c.childAge}
                          </div>
                        </td>
                        <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                          {formatDate(c.assignedAt)}
                        </td>
                        <td>
                          <span
                            className={`admin-badge ${
                              c.reviewStatus === "AWAITING_REVIEW"
                                ? "admin-badge-warning"
                                : c.reviewStatus === "COMPLETED"
                                ? "admin-badge-success"
                                : "admin-badge-neutral"
                            }`}
                          >
                            <span className="w-1.5 h-1.5 rounded-full bg-current" />
                            {c.reviewStatus}
                          </span>
                        </td>
                        <td className="text-right">
                          <Link
                            href={`/doctor/cases/${c.caseId}`}
                            className="admin-btn-secondary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold"
                          >
                            <span>REVIEW</span>
                            <span>→</span>
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </div>

          {/* Clinician Profile & Guidelines (1 Column) */}
          <div className="admin-card flex flex-col space-y-4">
            <div className="pb-3 border-b border-[var(--admin-border)]">
              <h2 className="admin-card-title text-base font-bold">CLINICIAN WORKSPACE</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Authorized reviewer status and clinical compliance
              </p>
            </div>

            <div className="space-y-3 flex-1 text-xs text-[var(--admin-text-secondary)]">
              <div className="p-3.5 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-1.5">
                <div className="font-bold uppercase tracking-wider text-[var(--admin-text-primary)] flex items-center justify-between">
                  <span>{stats?.doctorName ?? "Clinician"}</span>
                  <span
                    className={`admin-badge ${
                      isVerified ? "admin-badge-success" : "admin-badge-warning"
                    }`}
                  >
                    {stats?.verificationStatus ?? "UNKNOWN"}
                  </span>
                </div>
                <div className="text-[11px] text-[var(--admin-text-muted)]">
                  Clinical reviewer account authorized under institutional governance.
                </div>
              </div>

              <div className="p-3.5 rounded border border-[var(--admin-border)] bg-[var(--admin-surface)] space-y-2">
                <div className="font-bold text-[var(--admin-text-primary)] uppercase tracking-wider">
                  CLINICAL PROTOCOL MANDATE
                </div>
                <p className="leading-relaxed">
                  Screening questionnaires and AI-assisted conversational markers serve strictly as standardized decision-support evidence. Clinical reviewers are required to perform independent evaluations before signing off diagnostic reports.
                </p>
              </div>

              <div className="pt-2">
                <Link
                  href="/doctor/profile"
                  className="admin-btn-secondary w-full h-9 text-xs font-semibold flex items-center justify-center gap-2"
                >
                  <UsersIcon className="w-3.5 h-3.5 text-inherit" />
                  <span>MANAGE CLINICIAN PROFILE</span>
                </Link>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
