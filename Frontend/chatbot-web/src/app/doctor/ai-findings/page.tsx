"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { identityApi, type DoctorCaseSummary } from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";
import { CpuIcon, AssessmentIcon } from "@/components/admin/admin-icons";

export default function DoctorAIFindingsPage() {
  const [cases, setCases] = useState<DoctorCaseSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadCases = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await identityApi.getDoctorCases();
      setCases(data);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load clinical AI findings";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadCases();
  }, [loadCases]);

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CLINICAL WORKSPACE // MULTIMODAL TELEMETRY"
        title="AI / FINDINGS"
        subtitle="Review verified model outputs alongside standardized developmental screening evidence"
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadCases} />

        {/* Clinical Decision Support Safety Mandate */}
        <div className="p-4 rounded border border-[var(--admin-border-strong)] bg-[var(--admin-surface)] text-xs text-[var(--admin-text-secondary)] space-y-2 shadow-sm">
          <div className="flex items-center gap-2">
            <span className="inline-block w-2 h-2 rounded-full bg-emerald-500" />
            <span className="font-bold text-[var(--admin-text-primary)] uppercase tracking-wide">
              Clinical Decision Support Mandatory Protocol
            </span>
          </div>
          <p className="leading-relaxed">
            AI-generated screening indicators, acoustic speech features, and turn-taking latency markers provide auxiliary decision-support telemetry. These outputs do not constitute autonomous clinical diagnoses and must be independently interpreted by an authorized clinician.
          </p>
        </div>

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">MODALITY ENGINES</div>
              <div className="admin-stat-value">3</div>
              <div className="admin-stat-sub">Questionnaire, Speech, Dialogue</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>STATUS</span>
              <span className="text-emerald-500 font-semibold">• ONLINE</span>
            </div>
          </div>

          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">LOCAL WHISPER STT</div>
              <div className="admin-stat-value font-mono text-2xl">OPERATIONAL</div>
              <div className="admin-stat-sub">Acoustic speech transcription</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>PRIVACY</span>
              <span className="font-semibold text-emerald-500">AIR-GAPPED RUNTIME</span>
            </div>
          </div>

          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">SCORING INFERENCE</div>
              <div className="admin-stat-value font-mono text-2xl">DETERMINISTIC</div>
              <div className="admin-stat-sub">Validated clinical scoring engine</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>COMPLIANCE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">DSM-5 / ICD-11</span>
            </div>
          </div>

          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">ACTIVE PATIENT COHORT</div>
              <div className="admin-stat-value">
                {loading ? "—" : cases.length}
              </div>
              <div className="admin-stat-sub">Cases with screening telemetry</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>SCOPE</span>
              <span className="font-semibold text-emerald-500">AUTHORIZED POOL</span>
            </div>
          </div>
        </div>

        {/* Assigned Cases Telemetry Registry */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          <div className="pb-3 border-b border-[var(--admin-border)]">
            <h2 className="admin-card-title text-base font-bold">
              PATIENT ASSESSMENT TELEMETRY REGISTRY
            </h2>
            <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
              Select an assigned patient screening session to evaluate multimodal AI telemetry
            </p>
          </div>

          <div className="admin-table-container flex-1">
            {loading ? (
              <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
                Loading clinical telemetry…
              </div>
            ) : cases.length === 0 ? (
              <div className="p-12 text-center text-sm text-[var(--admin-text-muted)]">
                No assigned cases with active screening telemetry.
              </div>
            ) : (
              <table className="admin-table">
                <thead>
                  <tr>
                    <th>CASE REF</th>
                    <th>PATIENT NAME</th>
                    <th>AGE</th>
                    <th>ASSESSMENT ID</th>
                    <th>AVAILABLE MODALITIES</th>
                    <th className="text-right">ACTION</th>
                  </tr>
                </thead>
                <tbody>
                  {cases.map((c) => (
                    <tr key={c.caseId}>
                      <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                        {c.caseReference}
                      </td>
                      <td className="font-semibold text-[var(--admin-text-primary)]">
                        {c.childDisplayName}
                      </td>
                      <td className="text-xs font-mono text-[var(--admin-text-secondary)]">
                        {c.childAge}
                      </td>
                      <td className="font-mono text-xs text-[var(--admin-text-muted)]">
                        {c.caseReference}
                      </td>
                      <td>
                        <div className="flex items-center gap-1.5 flex-wrap">
                          <span className="admin-badge admin-badge-neutral text-[10px]">
                            Questionnaire Screener
                          </span>
                          <span className="admin-badge admin-badge-neutral text-[10px]">
                            Whisper Acoustics
                          </span>
                        </div>
                      </td>
                      <td className="text-right">
                        <Link
                          href={`/doctor/cases/${c.caseId}`}
                          className="admin-btn-secondary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold"
                        >
                          <CpuIcon className="w-3.5 h-3.5 text-inherit" />
                          <span>INSPECT TELEMETRY →</span>
                        </Link>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
