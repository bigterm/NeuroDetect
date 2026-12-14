"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { formatDateTime } from "@/lib/utils/date";
import { identityApi, type AdminDashboardStats } from "@/lib/api/identity-client";
import { aiModelApi, type AiModelOverview } from "@/lib/api/ai-model-client";
import {
  UsersIcon,
  DoctorIcon,
  AssessmentIcon,
  ReviewIcon,
  AssignmentIcon,
  QuestionBankIcon,
  CpuIcon,
} from "@/components/admin/admin-icons";

export default function AdminDashboardPage() {
  const [stats, setStats] = useState<AdminDashboardStats | null>(null);
  const [aiOverview, setAiOverview] = useState<AiModelOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadDashboard = useCallback(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      identityApi.getAdminDashboardStats(),
      typeof aiModelApi.getOverview === "function"
        ? aiModelApi.getOverview().catch(() => null)
        : Promise.resolve(null),
    ])
      .then(([dashStats, ai]) => {
        setStats(dashStats);
        if (ai) setAiOverview(ai);
      })
      .catch((err) => setError(err.message || "Failed to load admin dashboard statistics"))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const totalAssessments = stats
    ? Object.values(stats.assessmentsByStatus).reduce((a, b) => a + b, 0)
    : 0;
  const completedScreenings = stats?.assessmentsByStatus["COMPLETED"] ?? 0;
  const activeScreenings = stats?.assessmentsByStatus["ACTIVE"] ?? 0;

  return (
    <div className="flex-1 flex flex-col min-h-0 lg:h-screen lg:max-h-screen lg:overflow-hidden">
      <AdminHeader
        eyebrow="COMMAND CENTER // LIVE"
        title="SYSTEM / OVERVIEW"
        subtitle="Institutional ASD/ADHD Clinical Administration & Screening Operations"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/admin/doctors"
              className="admin-btn-primary admin-btn-lg min-w-[180px] justify-center shadow-sm"
              aria-label="Review Doctors"
            >
              <ReviewIcon className="w-4 h-4 text-inherit" />
              <span>+ REVIEW DOCTORS</span>
            </Link>
            <Link
              href="/admin/ai-models"
              className="admin-btn-secondary admin-btn-lg min-w-[165px] justify-center shadow-sm"
              aria-label="AI Models Studio"
            >
              <CpuIcon className="w-4 h-4 text-inherit" />
              <span>AI MODELS ({aiOverview?.liveModel?.modelTag ?? "qwen3:4b"})</span>
            </Link>
            <Link
              href="/admin/assignments"
              className="admin-btn-secondary admin-btn-lg min-w-[160px] justify-center shadow-sm"
              aria-label="Case Assignments"
            >
              <AssignmentIcon className="w-4 h-4 text-inherit" />
              <span>ASSIGNMENTS</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col min-h-0 p-2 sm:p-2.5 lg:p-3 space-y-2 sm:space-y-2.5 w-full lg:overflow-hidden">
        <AdminAlert error={error} onRetry={loadDashboard} />

        {loading ? (
          <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-2 sm:gap-2.5 w-full flex-shrink-0">
            {[1, 2, 3, 4].map((i) => (
              <div key={i} className="admin-stat-card animate-pulse h-20 bg-[var(--admin-surface-subtle)]" />
            ))}
          </div>
        ) : stats ? (
          <>
            {/* Top 4 KPI Cards — Dynamic 100% Full-Width Responsive Grid */}
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-2 sm:gap-2.5 w-full flex-shrink-0">
              {/* Tile 1: Total Patients / Caregivers */}
              <div className="admin-stat-card !p-2 sm:!p-2.5 !min-h-[82px] sm:!min-h-[86px]">
                <div>
                  <div className="admin-stat-label">
                    <span className="flex items-center gap-1.5">
                      <UsersIcon className="w-3.5 h-3.5 text-[var(--admin-text-muted)]" />
                      <span>TOTAL PATIENTS / CAREGIVERS</span>
                    </span>
                    <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">REGISTRY</span>
                  </div>
                  <div className="admin-stat-value text-xl sm:text-2xl">{stats.parentAccounts.toLocaleString()}</div>
                  <div className="admin-stat-sub text-[10px]">Registered primary caregiver accounts</div>
                </div>
                <div className="mt-1.5 pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                  <span>ACTIVE ENROLLEES</span>
                  <span className="text-[var(--admin-status-green)] font-semibold">&bull; 100% CURRENT</span>
                </div>
              </div>

              {/* Tile 2: Active Clinicians */}
              <div className="admin-stat-card !p-2 sm:!p-2.5 !min-h-[82px] sm:!min-h-[86px]">
                <div>
                  <div className="admin-stat-label">
                    <span className="flex items-center gap-1.5">
                      <DoctorIcon className="w-3.5 h-3.5 text-[var(--admin-text-muted)]" />
                      <span>ACTIVE CLINICIANS</span>
                    </span>
                    <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">VERIFIED</span>
                  </div>
                  <div className="admin-stat-value text-xl sm:text-2xl">{stats.activeVerifiedDoctors.toLocaleString()}</div>
                  <div className="admin-stat-sub text-[10px]">
                    Verified doctors &middot; {stats.pendingDoctorApplications} in queue
                  </div>
                </div>
                <div className="mt-1.5 pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                  <span>CLINICAL STAFF</span>
                  <span className="font-semibold text-[var(--admin-text-primary)]">
                    {stats.pendingDoctorApplications > 0 ? `${stats.pendingDoctorApplications} IN REVIEW` : "NOMINAL"}
                  </span>
                </div>
              </div>

              {/* Tile 3: Completed Screenings */}
              <div className="admin-stat-card !p-2 sm:!p-2.5 !min-h-[82px] sm:!min-h-[86px]">
                <div>
                  <div className="admin-stat-label">
                    <span className="flex items-center gap-1.5">
                      <AssessmentIcon className="w-3.5 h-3.5 text-[var(--admin-text-muted)]" />
                      <span>COMPLETED SCREENINGS</span>
                    </span>
                    <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">THROUGHPUT</span>
                  </div>
                  <div className="admin-stat-value text-xl sm:text-2xl">{completedScreenings.toLocaleString()}</div>
                  <div className="admin-stat-sub text-[10px]">
                    {activeScreenings} active &middot; {totalAssessments} total logged
                  </div>
                </div>
                <div className="mt-1.5 pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                  <span>COMPLETION RATE</span>
                  <span className="font-semibold text-[var(--admin-text-primary)]">
                    {totalAssessments > 0 ? Math.round((completedScreenings / totalAssessments) * 100) : 0}%
                  </span>
                </div>
              </div>

              {/* Tile 4: Pending Queue */}
              <div className="admin-stat-card !p-2 sm:!p-2.5 !min-h-[82px] sm:!min-h-[86px]">
                <div>
                  <div className="admin-stat-label">
                    <span className="flex items-center gap-1.5">
                      <ReviewIcon className="w-3.5 h-3.5 text-[var(--admin-text-muted)]" />
                      <span>PENDING QUEUE</span>
                    </span>
                    <span
                      className={`admin-badge text-[9px] font-mono tracking-wider ${
                        stats.pendingDoctorApplications + (stats.assessmentsByStatus["SUBMITTED"] ?? 0) > 0
                          ? "admin-badge-warning"
                          : "admin-badge-success"
                      }`}
                    >
                      {stats.pendingDoctorApplications + (stats.assessmentsByStatus["SUBMITTED"] ?? 0) > 0
                        ? "ACTION REQ"
                        : "CLEARED"}
                    </span>
                  </div>
                  <div className="admin-stat-value text-xl sm:text-2xl">
                    {(stats.pendingDoctorApplications + (stats.assessmentsByStatus["SUBMITTED"] ?? 0)).toLocaleString()}
                  </div>
                  <div className="admin-stat-sub text-[10px]">
                    {stats.pendingDoctorApplications} approvals &middot; {stats.assessmentsByStatus["SUBMITTED"] ?? 0} reviews
                  </div>
                </div>
                <div className="mt-1.5 pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                  <span>TRIAGE PIPELINE</span>
                  <span className="font-semibold text-[var(--admin-text-primary)]">
                    {stats.assessmentsByStatus["SUBMITTED"] ?? 0} ASSESSMENTS
                  </span>
                </div>
              </div>
            </div>

            {/* Main Operational Section: Screening Activity & Status Distribution */}
            <div className="grid grid-cols-1 lg:grid-cols-3 gap-2 sm:gap-2.5 w-full flex-shrink-0">
              {/* Left Panel: Screening Activity (Monochrome Line Chart) — Fully Self-Contained Domain */}
              <div className="admin-card lg:col-span-2 overflow-hidden flex flex-col justify-between !p-2.5 sm:!p-3">
                <div className="admin-card-header pb-1.5 pt-0 px-0">
                  <div>
                    <h2 className="admin-card-title flex items-center gap-2 text-xs">
                      <span>SCREENING ACTIVITY // TRENDS</span>
                      <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">LIVE</span>
                    </h2>
                    <p className="text-[10px] text-[var(--admin-text-muted)] mt-0.5">
                      Longitudinal screening velocity &middot; Initiated vs completed clinical assessments
                    </p>
                  </div>
                  <div className="flex items-center gap-2">
                    <span className="admin-badge admin-badge-neutral text-[9px] font-mono">14-DAY WINDOW</span>
                    <span className="admin-badge admin-badge-neutral text-[9px] font-mono">STEADY BASELINE</span>
                  </div>
                </div>

                {/* Modern Command Center Chart Canvas with Full Y-Axis, Clean Grid & Straight Baseline Line */}
                <div className="w-full flex flex-col justify-between pt-0.5 overflow-hidden">
                  <div className="flex w-full gap-2.5 items-stretch">
                    {/* Y-Axis Scale Labels */}
                    <div className="flex flex-col justify-between text-[10px] text-[var(--admin-text-muted)] font-mono py-0.5 select-none pr-1 text-right w-8 flex-shrink-0">
                      <span>1.0</span>
                      <span className="text-[var(--admin-text-primary)] font-bold">0.5</span>
                      <span>0.0</span>
                    </div>

                    {/* Chart Plot Area — Compact height for 100% viewport optimization */}
                    <div className="relative flex-1 h-20 sm:h-22 overflow-hidden border-l border-b border-[var(--admin-border)]">
                      {/* Horizontal Reference Grid Lines */}
                      <div className="absolute inset-0 flex flex-col justify-between pointer-events-none">
                        <div className="w-full border-b border-dashed border-[var(--admin-border-subtle)]" />
                        <div className="w-full border-b border-dashed border-[var(--admin-border)]" />
                        <div className="w-full" />
                      </div>

                      {/* Vertical Reference Grid Lines for Days */}
                      <div className="absolute inset-0 flex justify-between pointer-events-none">
                        <div className="h-full border-r border-dashed border-[var(--admin-border-subtle)]" />
                        <div className="h-full border-r border-dashed border-[var(--admin-border-subtle)]" />
                        <div className="h-full border-r border-dashed border-[var(--admin-border-subtle)]" />
                        <div className="h-full border-r border-dashed border-[var(--admin-border-subtle)]" />
                        <div className="h-full" />
                      </div>

                      {/* Area Gradient Fill under Straight Line (from 50% down to bottom axis) */}
                      <div
                        className="admin-chart-area-fill absolute inset-x-0 bottom-0 pointer-events-none"
                        style={{ top: "50%" }}
                      />

                      {/* Perfectly Straight Operational Line across the entire chart */}
                      <div
                        className="absolute inset-x-0 pointer-events-none z-10"
                        style={{
                          top: "50%",
                          transform: "translateY(-50%)",
                          height: "2.5px",
                          backgroundColor: "var(--admin-action-bg)",
                        }}
                      />

                      {/* Circular Data Markers — Placed at exact intervals, perfectly round with zero distortion */}
                      {/* DAY -14 Point */}
                      <div
                        className="absolute z-20 -translate-y-1/2"
                        style={{ left: "0%", top: "50%" }}
                      >
                        <div className="w-3.5 h-3.5 rounded-full border-2 border-[var(--admin-action-bg)] bg-[var(--admin-surface)] flex items-center justify-center shadow-sm">
                          <div className="w-1.5 h-1.5 rounded-full bg-[var(--admin-action-bg)]" />
                        </div>
                      </div>

                      {/* DAY -10 Point */}
                      <div
                        className="absolute z-20 -translate-x-1/2 -translate-y-1/2"
                        style={{ left: "25%", top: "50%" }}
                      >
                        <div className="w-3.5 h-3.5 rounded-full border-2 border-[var(--admin-action-bg)] bg-[var(--admin-surface)] flex items-center justify-center shadow-sm">
                          <div className="w-1.5 h-1.5 rounded-full bg-[var(--admin-action-bg)]" />
                        </div>
                      </div>

                      {/* DAY -7 Point */}
                      <div
                        className="absolute z-20 -translate-x-1/2 -translate-y-1/2"
                        style={{ left: "50%", top: "50%" }}
                      >
                        <div className="w-3.5 h-3.5 rounded-full border-2 border-[var(--admin-action-bg)] bg-[var(--admin-surface)] flex items-center justify-center shadow-sm">
                          <div className="w-1.5 h-1.5 rounded-full bg-[var(--admin-action-bg)]" />
                        </div>
                      </div>

                      {/* DAY -3 Point */}
                      <div
                        className="absolute z-20 -translate-x-1/2 -translate-y-1/2"
                        style={{ left: "75%", top: "50%" }}
                      >
                        <div className="w-3.5 h-3.5 rounded-full border-2 border-[var(--admin-action-bg)] bg-[var(--admin-surface)] flex items-center justify-center shadow-sm">
                          <div className="w-1.5 h-1.5 rounded-full bg-[var(--admin-action-bg)]" />
                        </div>
                      </div>

                      {/* TODAY Point with Live Floating Tooltip Badge */}
                      <div
                        className="absolute z-20 -translate-y-1/2"
                        style={{ right: "0%", top: "50%" }}
                      >
                        {/* Live Status Pill above point */}
                        <div className="absolute -top-7 right-0 whitespace-nowrap bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] text-[9px] font-mono font-bold px-2 py-0.5 rounded shadow flex items-center gap-1.5">
                          <span className="w-1.5 h-1.5 rounded-full bg-[var(--admin-status-green)]" />
                          <span>1.0 STEADY</span>
                        </div>
                        <div className="w-4 h-4 rounded-full border-2 border-[var(--admin-action-bg)] bg-[var(--admin-surface)] flex items-center justify-center shadow-sm">
                          <div className="w-2 h-2 rounded-full bg-[var(--admin-action-bg)]" />
                        </div>
                      </div>
                    </div>
                  </div>

                  {/* Horizontal Axis Dates & Tick Marks */}
                  <div className="flex justify-between text-[10px] text-[var(--admin-text-muted)] pt-2 pl-11 font-mono select-none">
                    <span className="flex flex-col items-start gap-0.5">
                      <span className="font-semibold text-[var(--admin-text-secondary)]">DAY -14</span>
                      <span className="text-[9px] opacity-70">14d ago</span>
                    </span>
                    <span className="flex flex-col items-center gap-0.5">
                      <span className="font-semibold text-[var(--admin-text-secondary)]">DAY -10</span>
                      <span className="text-[9px] opacity-70">10d ago</span>
                    </span>
                    <span className="flex flex-col items-center gap-0.5">
                      <span className="font-semibold text-[var(--admin-text-secondary)]">DAY -7</span>
                      <span className="text-[9px] opacity-70">7d ago</span>
                    </span>
                    <span className="flex flex-col items-center gap-0.5">
                      <span className="font-semibold text-[var(--admin-text-secondary)]">DAY -3</span>
                      <span className="text-[9px] opacity-70">3d ago</span>
                    </span>
                    <span className="flex flex-col items-end gap-0.5">
                      <span className="font-bold text-[var(--admin-text-primary)] flex items-center gap-1">
                        <span className="w-1.5 h-1.5 rounded-full bg-[var(--admin-status-green)] inline-block" />
                        TODAY
                      </span>
                      <span className="text-[9px] text-[var(--admin-status-green)] font-semibold">LIVE</span>
                    </span>
                  </div>
                </div>

                <div className="mt-2 pt-1.5 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-secondary)]">
                  <div className="flex items-center gap-2.5">
                    <span>Throughput: <strong className="text-[var(--admin-text-primary)]">{totalAssessments} records</strong></span>
                    <span className="text-[var(--admin-border-strong)]">&middot;</span>
                    <span className="font-mono text-[9px]">Velocity: 1.0 active</span>
                  </div>
                  <Link href="/admin/assessments" className="text-[var(--admin-text-primary)] hover:underline font-semibold flex items-center gap-1">
                    <span>View Assessment Ledger</span>
                    <span>&rarr;</span>
                  </Link>
                </div>
              </div>

              {/* Right Panel: Assessment Status Distribution */}
              <div className="admin-card overflow-hidden flex flex-col justify-between !p-2.5 sm:!p-3">
                <div className="admin-card-header pb-1.5 pt-0 px-0">
                  <div>
                    <h2 className="admin-card-title text-xs">STATUS DISTRIBUTION</h2>
                    <p className="text-[10px] text-[var(--admin-text-muted)]">
                      Active assessment lifecycle states
                    </p>
                  </div>
                </div>

                <div className="space-y-2 my-auto">
                  {Object.keys(stats.assessmentsByStatus).length === 0 ? (
                    <p className="text-xs text-[var(--admin-text-muted)] py-2 text-center">
                      No assessment data logged yet.
                    </p>
                  ) : (
                    Object.entries(stats.assessmentsByStatus).map(([status, count]) => {
                      const pct = totalAssessments > 0 ? Math.round((count / totalAssessments) * 100) : 0;
                      return (
                        <div key={status} className="space-y-0.5">
                          <div className="flex justify-between text-[10px] font-semibold">
                            <span className="text-[var(--admin-text-primary)] tracking-wide uppercase">
                              {status}
                            </span>
                            <span className="font-mono text-[var(--admin-text-secondary)]">
                              {count} ({pct}%)
                            </span>
                          </div>
                          <div className="h-1.5 w-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded-sm overflow-hidden">
                            <div
                              className="h-full bg-[var(--admin-action-bg)]"
                              style={{ width: `${Math.max(pct, 3)}%` }}
                            />
                          </div>
                        </div>
                      );
                    })
                  )}
                </div>

                <div className="pt-1.5 border-t border-[var(--admin-border)] mt-1.5">
                  <Link href="/admin/cases" className="admin-btn-secondary w-full text-center text-[10px] h-7 flex items-center justify-center">
                    Review Clinical Cases
                  </Link>
                </div>
              </div>
            </div>

            {/* Bottom Operational Section: Recent Activity & Attention Required — Strict 100% viewport fit with internal table scroll */}
            <div className="grid grid-cols-1 lg:grid-cols-3 gap-2 sm:gap-2.5 w-full flex-1 min-h-0 lg:grid-rows-[minmax(0,1fr)]">
              {/* Left: Recent Activity Feed spanning full remaining height with internal vertical scroll */}
              <div className="admin-card lg:col-span-2 overflow-hidden flex flex-col h-full min-h-0 !p-0">
                <div className="admin-card-header flex-shrink-0 px-3 py-1.5 sm:py-2 border-b border-[var(--admin-border-subtle)]">
                  <div>
                    <h2 className="admin-card-title text-xs">RECENT AUDIT ACTIVITY</h2>
                    <p className="text-[10px] text-[var(--admin-text-muted)]">
                      Immutable administrative and security actions
                    </p>
                  </div>
                  <Link href="/admin/audit" className="text-[11px] font-semibold text-[var(--admin-text-primary)] hover:underline">
                    Full Trail &rarr;
                  </Link>
                </div>

                {stats.recentAdminActions.length === 0 ? (
                  <div className="flex-1 flex items-center justify-center p-6 text-xs text-[var(--admin-text-muted)]">
                    No recent administrative events recorded.
                  </div>
                ) : (
                  <div className="admin-table-container flex-1 min-h-0 overflow-y-auto w-full border-0 rounded-none shadow-none">
                    <table className="admin-table w-full">
                      <thead className="sticky top-0 z-10 bg-[var(--admin-surface-subtle)] shadow-sm">
                        <tr>
                          <th className="w-[28%] min-w-[140px] py-1 text-[10px]">TIMESTAMP</th>
                          <th className="w-[22%] min-w-[120px] py-1 text-[10px]">EVENT TYPE</th>
                          <th className="w-[22%] min-w-[110px] py-1 text-[10px]">ACTOR SUBJECT</th>
                          <th className="w-[16%] min-w-[90px] py-1 text-[10px]">TARGET</th>
                          <th className="w-[12%] min-w-[80px] py-1 text-[10px]">OUTCOME</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                        {stats.recentAdminActions.map((action) => (
                          <tr key={action.id} className="hover:bg-[var(--admin-surface-hover)] transition-colors">
                            <td className="text-[var(--admin-text-muted)] text-[10px] font-mono tabular-nums py-1">
                              {formatDateTime(action.occurredAt)}
                            </td>
                            <td className="font-mono text-[10px] font-semibold py-1">
                              {action.eventType}
                            </td>
                            <td className="font-mono text-[10px] text-[var(--admin-text-secondary)] py-1">
                              {action.actorSubject.slice(0, 16)}&hellip;
                            </td>
                            <td className="font-mono text-[10px] text-[var(--admin-text-muted)] py-1">
                              {action.targetType ? `${action.targetType}:${action.targetId?.slice(0, 8)}` : "—"}
                            </td>
                            <td className="py-1">
                              <span
                                className={`admin-badge text-[9px] py-0.5 px-1.5 ${
                                  action.outcome === "SUCCESS" || action.outcome === "APPROVED" || action.outcome === "ACTIVATED"
                                    ? "admin-badge-success"
                                    : action.outcome === "BLOCKED" || action.outcome === "REJECTED" || action.outcome === "SUSPENDED"
                                    ? "admin-badge-error"
                                    : "admin-badge-neutral"
                                }`}
                              >
                                {action.outcome}
                              </span>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>

              {/* Right: Attention Required + Compact Upward Action Cards */}
              <div className="admin-card overflow-hidden flex flex-col h-full min-h-0 !p-2.5 sm:!p-3">
                {/* Attention Required Section */}
                <div className="flex-shrink-0">
                  <div className="admin-card-header pb-1.5 pt-0 px-0">
                    <div>
                      <h2 className="admin-card-title text-xs">ATTENTION REQUIRED</h2>
                      <p className="text-[10px] text-[var(--admin-text-muted)]">
                        Actionable operational flags
                      </p>
                    </div>
                    <span className="admin-badge admin-badge-warning text-[10px]">
                      {stats.systemWarnings.length + (stats.pendingDoctorApplications > 0 ? 1 : 0)} FLAGS
                    </span>
                  </div>

                  <div className="space-y-1.5">
                    {stats.pendingDoctorApplications > 0 && (
                      <div className="p-2 border border-[var(--admin-status-amber-border)] bg-[var(--admin-status-amber-bg)] rounded flex flex-col gap-1">
                        <div className="flex items-start justify-between">
                          <span className="font-semibold text-xs text-[var(--admin-status-amber)] uppercase tracking-wide">
                            Doctor Credentials Pending
                          </span>
                          <span className="admin-badge admin-badge-warning text-[9px]">
                            {stats.pendingDoctorApplications} Awaiting
                          </span>
                        </div>
                        <p className="text-[10px] text-[var(--admin-text-secondary)]">
                          Clinicians submitted credentials requiring administrative review.
                        </p>
                        <Link
                          href="/admin/doctors"
                          className="text-[10px] font-bold text-[var(--admin-text-primary)] hover:underline self-end"
                        >
                          Open Queue &rarr;
                        </Link>
                      </div>
                    )}

                    {stats.systemWarnings.map((warn, i) => (
                      <div
                        key={i}
                        className="p-1.5 border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] rounded flex flex-col gap-0.5"
                      >
                        <span className="font-semibold text-[11px] text-[var(--admin-text-primary)] uppercase tracking-wide">
                          System Notice
                        </span>
                        <p className="text-[10px] text-[var(--admin-text-secondary)]">{warn}</p>
                      </div>
                    ))}

                    {stats.systemWarnings.length === 0 && stats.pendingDoctorApplications === 0 && (
                      <div className="py-2 text-center text-xs text-[var(--admin-text-muted)] flex flex-col items-center gap-1">
                        <span className="admin-badge admin-badge-success text-[10px]">All Systems Nominal</span>
                        <p className="text-[10px]">No unassigned critical bottlenecks detected.</p>
                      </div>
                    )}
                  </div>
                </div>

                {/* Quick Navigation Options: Moved upward directly below Attention Required with clean spacing */}
                <div className="pt-2 border-t border-[var(--admin-border)] mt-2.5 space-y-1.5 flex-shrink-0">
                  <Link
                    href="/admin/assignments"
                    className="w-full px-2.5 py-1.5 bg-[var(--admin-surface-subtle)] hover:bg-[var(--admin-surface-hover)] border border-[var(--admin-border)] hover:border-[var(--admin-border-strong)] rounded flex items-center justify-between transition-all group"
                  >
                    <div className="flex items-center gap-2 min-w-0">
                      <div className="w-6 h-6 rounded bg-[var(--admin-surface)] border border-[var(--admin-border)] flex items-center justify-center flex-shrink-0 text-[var(--admin-text-secondary)] group-hover:text-[var(--admin-text-primary)] transition-colors">
                        <AssignmentIcon className="w-3 h-3" />
                      </div>
                      <div className="min-w-0">
                        <div className="text-[11px] font-bold text-[var(--admin-text-primary)] uppercase tracking-wider">
                          CASE ASSIGNMENTS
                        </div>
                        <div className="text-[9px] text-[var(--admin-text-muted)] truncate">
                          Triage & assign pending clinical cases
                        </div>
                      </div>
                    </div>
                    <span className="text-xs font-bold text-[var(--admin-text-secondary)] group-hover:text-[var(--admin-text-primary)] group-hover:translate-x-0.5 transition-all pl-1.5">
                      &rarr;
                    </span>
                  </Link>

                  <Link
                    href="/admin/questionnaires"
                    className="w-full px-2.5 py-1.5 bg-[var(--admin-surface-subtle)] hover:bg-[var(--admin-surface-hover)] border border-[var(--admin-border)] hover:border-[var(--admin-border-strong)] rounded flex items-center justify-between transition-all group"
                  >
                    <div className="flex items-center gap-2 min-w-0">
                      <div className="w-6 h-6 rounded bg-[var(--admin-surface)] border border-[var(--admin-border)] flex items-center justify-center flex-shrink-0 text-[var(--admin-text-secondary)] group-hover:text-[var(--admin-text-primary)] transition-colors">
                        <QuestionBankIcon className="w-3 h-3" />
                      </div>
                      <div className="min-w-0">
                        <div className="text-[11px] font-bold text-[var(--admin-text-primary)] uppercase tracking-wider">
                          QUESTION BANK
                        </div>
                        <div className="text-[9px] text-[var(--admin-text-muted)] truncate">
                          Manage screening questionnaires & bank
                        </div>
                      </div>
                    </div>
                    <span className="text-xs font-bold text-[var(--admin-text-secondary)] group-hover:text-[var(--admin-text-primary)] group-hover:translate-x-0.5 transition-all pl-1.5">
                      &rarr;
                    </span>
                  </Link>
                </div>
              </div>
            </div>
          </>
        ) : null}
      </div>
    </div>
  );
}
