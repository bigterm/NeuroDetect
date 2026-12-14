"use client";

import { useEffect, useState } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminPagination } from "@/components/admin/AdminPagination";
import { AdminSelect } from "@/components/admin/AdminSelect";
import { AdminAlert } from "@/components/admin/AdminAlert";
import {
  AssignmentIcon,
  CheckIcon,
  AlertCircleIcon,
  SearchIcon,
} from "@/components/admin/admin-icons";
import {
  identityApi,
  type AdminCaseAssignmentSummary,
  type AdminEligibleCase,
  type AdminEligibleDoctor,
  type PagedResult,
} from "@/lib/api/identity-client";
import { caseApi, type CaseSummary } from "@/lib/api/case-client";
import { formatDate } from "@/lib/utils/date";

const STATUS_OPTIONS = [
  { value: "ALL", label: "ALL ASSIGNMENTS" },
  { value: "ACTIVE", label: "ACTIVE ONLY" },
  { value: "REVOKED", label: "REVOKED" },
  { value: "EXPIRED", label: "EXPIRED" },
];

const PERMISSION_OPTIONS = [
  { value: "VIEW_CASE", label: "VIEW_CASE (Observation)" },
  { value: "REVIEW_ASSESSMENT", label: "REVIEW_ASSESSMENT (Full Review)" },
];

const EXPIRY_OPTIONS = [
  { value: "7", label: "7 Days" },
  { value: "30", label: "30 Days (Standard)" },
  { value: "90", label: "90 Days" },
  { value: "never", label: "No Automatic Expiry" },
];

export default function AdminAssignmentsPage() {
  const [assignments, setAssignments] = useState<PagedResult<AdminCaseAssignmentSummary>>({
    items: [],
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
  });
  const [eligibleCases, setEligibleCases] = useState<AdminEligibleCase[]>([]);
  const [eligibleDoctors, setEligibleDoctors] = useState<AdminEligibleDoctor[]>([]);
  const [registryCases, setRegistryCases] = useState<CaseSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Filters
  const [status, setStatus] = useState("ALL");
  const [page, setPage] = useState(0);

  // New Assignment Modal / Drawer
  const [showCreateModal, setShowCreateModal] = useState(false);
  const [selectedChildId, setSelectedChildId] = useState("");
  const [selectedDoctorId, setSelectedDoctorId] = useState("");
  const [permission, setPermission] = useState<"VIEW_CASE" | "REVIEW_ASSESSMENT">("VIEW_CASE");
  const [expiresInDays, setExpiresInDays] = useState("30");
  const [submittingCreate, setSubmittingCreate] = useState(false);
  const [createError, setCreateError] = useState<string | null>(null);

  // Revoke state
  const [revokingGrant, setRevokingGrant] = useState<AdminCaseAssignmentSummary | null>(null);
  const [revokeReason, setRevokeReason] = useState("");
  const [submittingRevoke, setSubmittingRevoke] = useState(false);
  const [revokeError, setRevokeError] = useState<string | null>(null);

  useEffect(() => {
    if (typeof window === "undefined") return;
    const params = new URLSearchParams(window.location.search);
    const doctorIdParam = params.get("doctorId");
    if (doctorIdParam) {
      setSelectedDoctorId(doctorIdParam);
      setShowCreateModal(true);
    }
  }, []);

  const loadAssignments = (targetPage = page) => {
    setLoading(true);
    identityApi
      .getAdminAssignments({
        status: status === "ALL" ? undefined : status,
        page: targetPage,
        size: 20,
      })
      .then((res: PagedResult<AdminCaseAssignmentSummary>) => {
        setAssignments(res);
        setError(null);
      })
      .catch((err: unknown) => {
        const msg = err instanceof Error ? err.message : "Failed to load case assignments ledger";
        setError(msg);
      })
      .finally(() => setLoading(false));
  };

  const loadEligibleOptions = () => {
    Promise.all([
      identityApi.getAdminEligibleCases().catch(() => []),
      identityApi.getAdminEligibleDoctors().catch(() => []),
      typeof caseApi.getAdminCases === "function"
        ? caseApi.getAdminCases({ size: 100 }).catch(() => null)
        : Promise.resolve(null),
    ]).then(([cases, doctors, casePage]) => {
      const regCases = casePage?.items ?? [];
      setRegistryCases(regCases);
      const seenChildIds = new Set(cases.map((c) => c.childId));
      const merged = [...cases];
      for (const rc of regCases) {
        if (rc.childReference && !seenChildIds.has(rc.childReference)) {
          seenChildIds.add(rc.childReference);
          merged.push({
            childId: rc.childReference,
            childDisplayName: rc.childDisplayName || `Child ${rc.caseReference}`,
            childAge: "—",
            assessmentStatus: rc.status,
            assessmentStartedAt: rc.createdAt,
            consentActive: true,
          });
        }
      }
      setEligibleCases(merged);
      setEligibleDoctors(doctors);
    });
  };

  useEffect(() => {
    loadAssignments(page);
    loadEligibleOptions();
  }, [status, page]);

  const handleCreateAssignment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedChildId || !selectedDoctorId) {
      setCreateError("Please select both a consented case and an authorized clinician.");
      return;
    }

    if (isAlreadyAssigned) {
      setCreateError("An active clinical assignment grant already exists for this patient and clinician.");
      return;
    }

    setSubmittingCreate(true);
    setCreateError(null);

    try {
      let expiresAt: string | undefined = undefined;
      if (expiresInDays !== "never") {
        const days = parseInt(expiresInDays, 10);
        const d = new Date();
        d.setDate(d.getDate() + days);
        expiresAt = d.toISOString();
      }

      await identityApi.createAdminAssignment({
        childId: selectedChildId,
        doctorProfileId: selectedDoctorId,
        permission,
        expiresAt,
      });

      // Sync matching SUBMITTED/AWAITING_ASSIGNMENT case records in case-management-service -> ASSIGNED
      const matchingCases = registryCases.filter(
        (rc) =>
          rc.childReference === selectedChildId &&
          (rc.status === "SUBMITTED" || rc.status === "AWAITING_ASSIGNMENT"),
      );
      if (matchingCases.length > 0 && typeof caseApi.updateCaseStatus === "function") {
        await Promise.all(
          matchingCases.map(async (rc) => {
            try {
              const detail = await caseApi.getCaseDetail(rc.id);
              await caseApi.updateCaseStatus(rc.id, {
                targetStatus: "ASSIGNED",
                reason: "Clinician assigned via Admin Assignments",
                expectedVersion: detail.version,
              });
            } catch {
              // Non-blocking status sync
            }
          }),
        );
      }

      setShowCreateModal(false);
      setSelectedChildId("");
      setSelectedDoctorId("");
      loadAssignments(0);
      loadEligibleOptions();
    } catch (err: unknown) {
      let message =
        err instanceof Error
          ? err.message
          : "Failed to establish clinician-patient assignment.";
      if (
        message.includes("already exists") ||
        message.includes("already assigned") ||
        message.includes("409") ||
        (err as any)?.status === 409
      ) {
        message = "An active clinical assignment grant already exists for this child and clinician. To reassign or modify permissions, revoke the existing grant first.";
      } else if (
        message.includes("500") ||
        message.includes("IDENTITY_REQUEST_FAILED") ||
        (err as any)?.status === 500
      ) {
        message = "Unable to establish assignment grant: please verify that the clinician is verified and active, and the patient has active caregiver consent.";
      }
      setCreateError(message);
    } finally {
      setSubmittingCreate(false);
    }
  };

  const handleRevokeAssignment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!revokingGrant) return;
    if (!revokeReason.trim()) {
      setRevokeError("A revocation reason is required for immutable audit logging.");
      return;
    }

    setSubmittingRevoke(true);
    setRevokeError(null);

    try {
      await identityApi.revokeAdminAssignment(revokingGrant.grantId, revokeReason.trim());
      setRevokingGrant(null);
      setRevokeReason("");
      loadAssignments(page);
      loadEligibleOptions();
    } catch (err: any) {
      setRevokeError(err.message || "Failed to revoke clinician assignment.");
    } finally {
      setSubmittingRevoke(false);
    }
  };

  const selectedChild = eligibleCases.find((c) => c.childId === selectedChildId);
  const selectedDoctor = eligibleDoctors.find((d) => d.doctorProfileId === selectedDoctorId);

  const isAlreadyAssigned = Boolean(
    selectedChildId &&
      selectedDoctorId &&
      assignments.items.some(
        (a) =>
          a.childId === selectedChildId &&
          a.doctorProfileId === selectedDoctorId &&
          a.assignmentStatus === "ACTIVE"
      )
  );

  const caseSelectOptions = [
    { value: "", label: "-- Select Consented Patient Case --" },
    ...eligibleCases.map((c) => ({
      value: c.childId,
      label: `${c.childDisplayName} (${c.childAge || "Age Unspecified"} • ${c.assessmentStatus})`,
    })),
  ];

  const doctorSelectOptions = [
    { value: "", label: "-- Select Board-Certified Clinician --" },
    ...eligibleDoctors.map((d) => ({
      value: d.doctorProfileId,
      label: `Dr. ${d.displayName} (${d.specialty || "Pediatrics"}, Reg: ${d.medicalRegistrationNumber || "—"})`,
    })),
  ];

  return (
    <div className="flex-1 flex flex-col min-h-0">
      {/* Institutional Page Header */}
      <AdminHeader
        eyebrow="CORE MANAGEMENT // ASSIGNMENTS"
        title="DOCTOR-PATIENT / ASSIGNMENTS"
        subtitle="Operational directory of consented pediatric patients linked to verified clinical reviewers."
        actions={
          <button
            type="button"
            onClick={() => {
              setSelectedChildId("");
              setSelectedDoctorId("");
              setShowCreateModal(true);
              setCreateError(null);
            }}
            className="h-[44px] min-w-[185px] px-5 sm:px-6 text-[13px] font-bold rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-2 transition-colors cursor-pointer shadow-sm tracking-wide"
            aria-label="Create clinical assignment"
          >
            <AssignmentIcon className="w-4 h-4 text-inherit" />
            <span>+ CREATE ASSIGNMENT</span>
          </button>
        }
      />

      <div className="flex-1 flex flex-col p-4 sm:p-5 lg:p-6 space-y-4 max-w-[1600px] w-full mx-auto min-h-0">
        {/* Top 3 KPI Summary Cards — Equal Height & Width Grid */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3.5 sm:gap-4 flex-shrink-0">
          {/* Card 1: Active Assignments */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>ACTIVE ASSIGNMENTS</span>
                <span className="admin-badge admin-badge-neutral text-[9px] font-mono tracking-wider">
                  LEDGER
                </span>
              </div>
              {loading && assignments.totalElements === 0 ? (
                <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : (
                <div className="admin-stat-value">{assignments.totalElements}</div>
              )}
              <div className="admin-stat-sub">Assigned doctor-patient relationships</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>CLINICAL GRANTS</span>
              <span className="text-[var(--admin-status-green)] font-semibold">
                &bull; 100% AUTHORIZED
              </span>
            </div>
          </div>

          {/* Card 2: Eligible Cases */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>ELIGIBLE CASES</span>
                <span
                  className={`admin-badge text-[9px] font-mono tracking-wider ${
                    eligibleCases.length > 0 ? "admin-badge-warning" : "admin-badge-success"
                  }`}
                >
                  {eligibleCases.length > 0 ? "QUEUE OPEN" : "CLEARED"}
                </span>
              </div>
              {loading && eligibleCases.length === 0 ? (
                <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : (
                <div className="admin-stat-value text-amber-500 dark:text-amber-400">
                  {eligibleCases.length}
                </div>
              )}
              <div className="admin-stat-sub">Consented files ready for clinical routing</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ROUTING PIPELINE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {eligibleCases.length > 0 ? `${eligibleCases.length} AWAITING` : "ALL ASSIGNED"}
              </span>
            </div>
          </div>

          {/* Card 3: Verified Doctors */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label flex items-center justify-between">
                <span>VERIFIED DOCTORS</span>
                <span className="admin-badge admin-badge-success text-[9px] font-mono tracking-wider">
                  VERIFIED
                </span>
              </div>
              {loading && eligibleDoctors.length === 0 ? (
                <div className="h-9 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded my-1" />
              ) : (
                <div className="admin-stat-value text-emerald-600 dark:text-emerald-400">
                  {eligibleDoctors.length}
                </div>
              )}
              <div className="admin-stat-sub">Clinicians authorized for case assignment</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>REVIEW CAPACITY</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {eligibleDoctors.length} ACTIVE REVIEWERS
              </span>
            </div>
          </div>
        </div>

        {/* Master Workspace: 40% Unassigned Cases | 60% Active Assignment Ledger */}
        <div className="flex-1 flex flex-col lg:flex-row gap-4 items-stretch min-h-[520px] pb-6">
          {/* Left Panel: Unassigned Cases (40% Width on Desktop) */}
          <div className="w-full lg:w-[40%] xl:w-[38%] flex flex-col min-h-0 admin-card !p-0 overflow-hidden shadow-[var(--admin-shadow)] border border-[var(--admin-border)] bg-[var(--admin-surface)]">
            <div className="p-4 sm:p-5 border-b border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] flex items-center justify-between">
              <div>
                <div className="flex items-center gap-2">
                  <h2 className="admin-card-title text-sm sm:text-base font-bold uppercase tracking-wider">
                    UNASSIGNED CASES
                  </h2>
                  <span className="px-2 py-0.5 text-xs font-mono font-bold rounded bg-[var(--admin-surface)] border border-[var(--admin-border)] text-[var(--admin-text-primary)]">
                    {eligibleCases.length}
                  </span>
                </div>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Consented patients awaiting clinician assignment.
                </p>
              </div>
            </div>

            <div className="flex-1 overflow-y-auto p-4 sm:p-5 space-y-3 min-h-[360px]">
              {loading && eligibleCases.length === 0 ? (
                /* Loading Skeleton Cards */
                [1, 2, 3].map((i) => (
                  <div
                    key={i}
                    className="p-4 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded animate-pulse space-y-3"
                  >
                    <div className="flex justify-between items-center">
                      <div className="h-5 w-32 bg-[var(--admin-border-subtle)] rounded" />
                      <div className="h-4 w-20 bg-[var(--admin-border-subtle)] rounded" />
                    </div>
                    <div className="space-y-1.5">
                      <div className="h-3.5 w-48 bg-[var(--admin-border-subtle)] rounded" />
                      <div className="h-3.5 w-36 bg-[var(--admin-border-subtle)] rounded" />
                    </div>
                    <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex justify-end">
                      <div className="h-9 w-28 bg-[var(--admin-border-subtle)] rounded" />
                    </div>
                  </div>
                ))
              ) : eligibleCases.length === 0 ? (
                /* Clean Empty State */
                <div className="flex-1 flex flex-col items-center justify-center p-8 text-center min-h-[280px]">
                  <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                    <CheckIcon className="w-6 h-6 text-emerald-600 dark:text-emerald-400" />
                  </div>
                  <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                    All Cases Assigned
                  </h3>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-xs">
                    No consented pediatric patient records are currently awaiting clinical assignment.
                  </p>
                </div>
              ) : (
                /* Patient Cards Following Explicit Visual Hierarchy */
                eligibleCases.map((c) => (
                  <div
                    key={c.childId}
                    className="p-4 sm:p-4.5 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] hover:border-[var(--admin-border-strong)] rounded transition-all flex flex-col justify-between gap-3 shadow-xs"
                  >
                    <div>
                      {/* Name & Consent OK Restrained Green Indicator */}
                      <div className="flex items-start justify-between gap-2">
                        <h3 className="font-semibold text-[15px] sm:text-base text-[var(--admin-text-primary)] leading-snug">
                          {c.childDisplayName}
                        </h3>
                        <span
                          className={`h-[24px] px-2 text-[10px] font-mono font-bold tracking-wider uppercase inline-flex items-center gap-1.5 rounded admin-badge ${
                            c.consentActive ? "admin-badge-success" : "admin-badge-error"
                          }`}
                        >
                          <span className="admin-badge-dot" />
                          {c.consentActive ? "CONSENT OK" : "CONSENT PENDING"}
                        </span>
                      </div>

                      {/* Secondary Details: Age & Status */}
                      <div className="mt-2.5 space-y-1 text-xs text-[var(--admin-text-secondary)] font-mono">
                        <div className="flex items-center justify-between">
                          <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">
                            Age:
                          </span>
                          <span className="font-semibold text-[var(--admin-text-primary)]">
                            {c.childAge || "—"}
                          </span>
                        </div>
                        <div className="flex items-center justify-between">
                          <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">
                            Case Status:
                          </span>
                          <span className="font-semibold text-[var(--admin-text-primary)]">
                            {c.assessmentStatus}
                          </span>
                        </div>
                      </div>
                    </div>

                    {/* Card Divider & Primary Action: ASSIGN DOCTOR -> */}
                    <div className="pt-3 border-t border-[var(--admin-border-subtle)] flex items-center justify-end">
                      <button
                        type="button"
                        onClick={() => {
                          setSelectedChildId(c.childId);
                          setSelectedDoctorId("");
                          setShowCreateModal(true);
                          setCreateError(null);
                        }}
                        className="h-[36px] px-4 text-xs font-semibold rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center gap-1.5 transition-colors cursor-pointer shadow-sm tracking-wide"
                      >
                        <span>ASSIGN DOCTOR</span>
                        <span aria-hidden="true">&rarr;</span>
                      </button>
                    </div>
                  </div>
                ))
              )}
            </div>
          </div>

          {/* Right Panel: Active Clinical Assignment Ledger (60% Width on Desktop) */}
          <div className="w-full lg:w-[60%] xl:w-[62%] flex flex-col min-h-0 admin-card !p-0 overflow-hidden shadow-[var(--admin-shadow)] border border-[var(--admin-border)] bg-[var(--admin-surface)]">
            <div className="p-4 sm:p-5 border-b border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div>
                <h2 className="admin-card-title text-sm sm:text-base font-bold uppercase tracking-wider">
                  ACTIVE ASSIGNMENTS
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Authorized clinician-patient relationships and review access.
                </p>
              </div>
              <div className="flex items-center gap-2">
                <span className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] tracking-wider shrink-0 font-mono">
                  STATUS:
                </span>
                <AdminSelect
                  value={status}
                  onChange={(val) => {
                    setStatus(val);
                    setPage(0);
                  }}
                  options={STATUS_OPTIONS}
                  size="md"
                  align="right"
                  className="w-48 sm:w-52"
                  aria-label="Filter assignments by status"
                />
              </div>
            </div>

            <AdminAlert error={error} onRetry={() => loadAssignments(page)} />

            <div className="flex-1 flex flex-col justify-between overflow-hidden">
              {loading && assignments.items.length === 0 ? (
                /* Loading Table Skeleton */
                <div className="overflow-x-auto p-4">
                  <table className="admin-table w-full">
                    <thead>
                      <tr className="h-11">
                        <th className="w-[24%] min-w-[160px] text-left">CHILD / PATIENT</th>
                        <th className="w-[24%] min-w-[160px] text-left">ASSIGNED DOCTOR</th>
                        <th className="w-[18%] min-w-[130px] text-left">PERMISSION</th>
                        <th className="w-[14%] min-w-[110px] text-left">GRANTED DATE</th>
                        <th className="w-[10%] min-w-[90px] text-left">STATUS</th>
                        <th className="w-[10%] min-w-[90px] text-right">ACTION</th>
                      </tr>
                    </thead>
                    <tbody>
                      {[1, 2, 3, 4].map((i) => (
                        <tr key={i} className="h-16 border-b border-[var(--admin-border-subtle)]">
                          <td className="px-4 py-3.5">
                            <div className="h-4 w-28 bg-[var(--admin-border-subtle)] animate-pulse rounded mb-1" />
                            <div className="h-3 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                          </td>
                          <td className="px-4 py-3.5">
                            <div className="h-4 w-32 bg-[var(--admin-border-subtle)] animate-pulse rounded mb-1" />
                            <div className="h-3 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                          </td>
                          <td className="px-4 py-3.5">
                            <div className="h-5 w-24 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                          </td>
                          <td className="px-4 py-3.5">
                            <div className="h-4 w-20 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                          </td>
                          <td className="px-4 py-3.5">
                            <div className="h-5 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded" />
                          </td>
                          <td className="px-4 py-3.5 text-right">
                            <div className="h-7 w-16 bg-[var(--admin-border-subtle)] animate-pulse rounded ml-auto" />
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : error && assignments.items.length === 0 ? (
                /* Purposeful Error State with Actionable Retry */
                <div className="flex-1 flex flex-col items-center justify-center p-8 text-center min-h-[320px]">
                  <div className="w-12 h-12 rounded-full bg-red-500/10 border border-red-500/30 flex items-center justify-center text-red-500 mb-3">
                    <AlertCircleIcon className="w-6 h-6" />
                  </div>
                  <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                    UNABLE TO LOAD ASSIGNMENTS
                  </h3>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                    {error}
                  </p>
                  <button
                    type="button"
                    onClick={() => loadAssignments(page)}
                    className="admin-btn-secondary mt-4 h-9 px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
                  >
                    RETRY
                  </button>
                </div>
              ) : assignments.items.length === 0 ? (
                /* Distinct Empty States */
                status !== "ALL" ? (
                  /* Condition A: Filter Returns Zero Matches */
                  <div className="flex-1 flex flex-col items-center justify-center p-8 text-center min-h-[320px]">
                    <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                      <SearchIcon className="w-6 h-6" />
                    </div>
                    <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                      NO MATCHING ASSIGNMENTS
                    </h3>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                      No clinical assignments match the selected &ldquo;{status}&rdquo; filter.
                    </p>
                    <button
                      type="button"
                      onClick={() => {
                        setStatus("ALL");
                        setPage(0);
                      }}
                      className="admin-btn-secondary mt-4 h-9 px-4 text-xs font-bold uppercase tracking-wider cursor-pointer"
                    >
                      CLEAR FILTER
                    </button>
                  </div>
                ) : (
                  /* Condition B: Database Empty (Zero Assignments Total) */
                  <div className="flex-1 flex flex-col items-center justify-center p-8 text-center min-h-[320px]">
                    <div className="w-12 h-12 rounded-full bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center text-[var(--admin-text-muted)] mb-3">
                      <AssignmentIcon className="w-6 h-6" />
                    </div>
                    <h3 className="text-sm font-bold uppercase tracking-wider text-[var(--admin-text-primary)]">
                      NO ACTIVE ASSIGNMENTS YET
                    </h3>
                    <p className="text-xs text-[var(--admin-text-muted)] mt-1.5 max-w-sm">
                      Eligible patient cases can be assigned to verified clinicians from this workspace.
                    </p>
                    {eligibleCases.length > 0 && (
                      <div className="mt-2.5 px-3 py-1 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded text-xs font-mono text-[var(--admin-text-secondary)]">
                        {eligibleCases.length} eligible patient
                        {eligibleCases.length === 1 ? " is" : "s are"} awaiting clinician assignment.
                      </div>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedChildId("");
                        setSelectedDoctorId("");
                        setShowCreateModal(true);
                        setCreateError(null);
                      }}
                      className="mt-4 h-[38px] px-5 text-xs font-bold uppercase tracking-wider rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center gap-1.5 cursor-pointer shadow-sm transition-colors tracking-wide"
                    >
                      <span>+ CREATE ASSIGNMENT</span>
                    </button>
                  </div>
                )
              ) : (
                /* Populated Table with Proportional Space Utilization */
                <div className="overflow-x-auto flex-1">
                  <table className="admin-table w-full">
                    <thead>
                      <tr className="h-11">
                        <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[24%] min-w-[160px]">
                          CHILD / PATIENT
                        </th>
                        <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[24%] min-w-[160px]">
                          ASSIGNED DOCTOR
                        </th>
                        <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[18%] min-w-[130px]">
                          PERMISSION
                        </th>
                        <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[14%] min-w-[110px]">
                          GRANTED DATE
                        </th>
                        <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-left w-[10%] min-w-[90px]">
                          STATUS
                        </th>
                        <th className="px-4 py-3 text-[11px] font-bold uppercase tracking-wider text-[var(--admin-text-muted)] bg-[var(--admin-surface-subtle)] border-b border-[var(--admin-border)] text-right w-[10%] min-w-[90px]">
                          ACTION
                        </th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                      {assignments.items.map((grant) => (
                        <tr
                          key={grant.grantId}
                          className="h-16 hover:bg-[var(--admin-surface-hover)] transition-colors"
                        >
                          <td className="px-4 py-3.5 align-middle">
                            <div className="font-semibold text-sm text-[var(--admin-text-primary)]">
                              {grant.childDisplayName}
                            </div>
                            <div className="text-[11px] text-[var(--admin-text-muted)] font-mono mt-0.5">
                              Age: {grant.childAge || "—"}
                            </div>
                          </td>
                          <td className="px-4 py-3.5 align-middle">
                            <div className="font-semibold text-sm text-[var(--admin-text-primary)]">
                              Dr. {grant.doctorDisplayName}
                            </div>
                            <div className="text-[11px] text-[var(--admin-text-muted)] font-mono mt-0.5">
                              Reg: {grant.doctorRegistrationNumber || "—"}
                            </div>
                          </td>
                          <td className="px-4 py-3.5 align-middle">
                            <span className="admin-badge admin-badge-neutral text-[10px] font-mono">
                              <span className="admin-badge-dot" />
                              {grant.permission}
                            </span>
                          </td>
                          <td className="px-4 py-3.5 align-middle text-xs text-[var(--admin-text-muted)] font-mono tabular-nums">
                            {formatDate(grant.grantedAt)}
                          </td>
                          <td className="px-4 py-3.5 align-middle">
                            <span
                              className={`admin-badge text-[10px] ${
                                grant.assignmentStatus === "ACTIVE"
                                  ? "admin-badge-success"
                                  : "admin-badge-error"
                              }`}
                            >
                              <span className="admin-badge-dot" />
                              {grant.assignmentStatus}
                            </span>
                          </td>
                          <td className="px-4 py-3.5 align-middle text-right">
                            {grant.assignmentStatus === "ACTIVE" ? (
                              <button
                                type="button"
                                onClick={() => {
                                  setRevokingGrant(grant);
                                  setRevokeReason("");
                                  setRevokeError(null);
                                }}
                                className="h-[32px] px-3 text-xs font-semibold rounded border border-red-500/30 text-red-600 dark:text-red-400 hover:bg-red-500/10 transition-colors cursor-pointer shadow-sm"
                              >
                                Revoke
                              </button>
                            ) : (
                              <span className="text-xs text-[var(--admin-text-muted)] font-mono">
                                —
                              </span>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}

              {/* Table Pagination Workspace Footer */}
              <AdminPagination
                page={assignments.page}
                totalPages={assignments.totalPages}
                totalElements={assignments.totalElements}
                size={assignments.size}
                onPageChange={setPage}
              />
            </div>
          </div>
        </div>
      </div>

      {/* Structured Create Assignment Modal */}
      {showCreateModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fade-in">
          <div className="admin-card max-w-lg w-full space-y-4 !p-5 shadow-2xl border border-[var(--admin-border)]">
            <div className="admin-card-header pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h3 className="admin-card-title text-sm sm:text-base font-bold uppercase tracking-wider">
                  CREATE DOCTOR-PATIENT ASSIGNMENT
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Link an authorized clinical reviewer to a consented pediatric case
                </p>
              </div>
              <button
                type="button"
                onClick={() => setShowCreateModal(false)}
                className="text-xs text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] cursor-pointer p-1"
                aria-label="Close dialog"
              >
                ✕
              </button>
            </div>

            {/* Selected Case Summary Context Pill */}
            {selectedChild && (
              <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded flex items-center justify-between text-xs font-mono">
                <div className="flex items-center gap-2">
                  <span className="font-bold text-[var(--admin-text-primary)]">
                    {selectedChild.childDisplayName}
                  </span>
                  <span className="text-[var(--admin-text-muted)]">&middot;</span>
                  <span className="text-[var(--admin-text-secondary)]">
                    {selectedChild.childAge || "Age Unspecified"}
                  </span>
                </div>
                <span
                  className={`admin-badge ${
                    selectedChild.consentActive ? "admin-badge-success" : "admin-badge-error"
                  } text-[10px]`}
                >
                  <span className="admin-badge-dot" />
                  {selectedChild.consentActive ? "CONSENT OK" : "CONSENT PENDING"}
                </span>
              </div>
            )}

            {/* Selected Doctor Summary Context Pill */}
            {selectedDoctor && (
              <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded flex items-center justify-between text-xs font-mono">
                <div className="flex items-center gap-2">
                  <span className="font-bold text-[var(--admin-text-primary)]">
                    Dr. {selectedDoctor.displayName}
                  </span>
                  <span className="text-[var(--admin-text-muted)]">&middot;</span>
                  <span className="text-[var(--admin-text-secondary)]">
                    {selectedDoctor.specialty || "Pediatrics"}
                  </span>
                </div>
                <span className="admin-badge admin-badge-success text-[10px]">
                  <span className="admin-badge-dot" />
                  VERIFIED
                </span>
              </div>
            )}

            {/* Active Assignment Conflict Notice */}
            {isAlreadyAssigned && (
              <div className="p-3 rounded border border-amber-500/30 bg-amber-500/10 text-amber-600 dark:text-amber-400 text-xs font-mono flex items-center gap-2">
                <AlertCircleIcon className="w-4 h-4 flex-shrink-0" />
                <span>
                  This clinician is already assigned to this patient case. To reassign or modify permissions, revoke the active grant first.
                </span>
              </div>
            )}

            {eligibleCases.length === 0 && (
              <div className="p-3 rounded border border-blue-500/30 bg-blue-500/10 text-blue-600 dark:text-blue-400 text-xs font-mono flex items-center gap-2">
                <AlertCircleIcon className="w-4 h-4 flex-shrink-0" />
                <span>
                  All consented pediatric cases currently have active clinician assignments. To assign a new clinician, revoke an existing grant first.
                </span>
              </div>
            )}

            <AdminAlert error={createError} />

            <form onSubmit={handleCreateAssignment} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                  Eligible Child / Patient Case <span className="text-red-500">*</span>
                </label>
                <AdminSelect
                  value={selectedChildId}
                  onChange={setSelectedChildId}
                  options={caseSelectOptions}
                  className="w-full"
                  size="md"
                  aria-label="Select eligible child case"
                />
              </div>

              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                  Verified Doctor <span className="text-red-500">*</span>
                </label>
                <AdminSelect
                  value={selectedDoctorId}
                  onChange={setSelectedDoctorId}
                  options={doctorSelectOptions}
                  className="w-full"
                  size="md"
                  aria-label="Select verified doctor"
                />
              </div>

              <div className="grid grid-cols-2 gap-3">
                <div className="space-y-1.5">
                  <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                    Access Permission
                  </label>
                  <AdminSelect
                    value={permission}
                    onChange={(val) => setPermission(val as any)}
                    options={PERMISSION_OPTIONS}
                    className="w-full"
                    size="md"
                    aria-label="Select access permission"
                  />
                </div>

                <div className="space-y-1.5">
                  <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                    Grant Expiration
                  </label>
                  <AdminSelect
                    value={expiresInDays}
                    onChange={setExpiresInDays}
                    options={EXPIRY_OPTIONS}
                    className="w-full"
                    size="md"
                    aria-label="Select grant expiration"
                  />
                </div>
              </div>

              <div className="flex justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
                <button
                  type="button"
                  onClick={() => setShowCreateModal(false)}
                  className="admin-btn-secondary h-[40px] px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
                  disabled={submittingCreate}
                >
                  CANCEL
                </button>
                <button
                  type="submit"
                  className="h-[40px] px-6 text-xs font-bold uppercase tracking-wider rounded bg-[var(--admin-action-bg)] text-[var(--admin-action-text)] hover:bg-[var(--admin-action-hover)] inline-flex items-center justify-center cursor-pointer transition-colors shadow-sm disabled:opacity-50"
                  disabled={submittingCreate || !selectedChildId || !selectedDoctorId || isAlreadyAssigned}
                >
                  {submittingCreate ? "ASSIGNING…" : "CONFIRM ASSIGNMENT"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Revoke Clinician Grant Modal */}
      {revokingGrant && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fade-in">
          <div className="admin-card max-w-md w-full space-y-4 !p-5 shadow-2xl border border-[var(--admin-border)]">
            <div className="admin-card-header pb-3 border-b border-[var(--admin-border)] flex items-center justify-between">
              <div>
                <h3 className="admin-card-title text-red-600 dark:text-red-400 text-sm font-bold uppercase tracking-wider">
                  REVOKE CLINICAL ACCESS GRANT
                </h3>
                <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                  Terminates clinician case review permission
                </p>
              </div>
              <button
                type="button"
                onClick={() => setRevokingGrant(null)}
                className="text-xs text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] cursor-pointer p-1"
                aria-label="Close revocation dialog"
              >
                ✕
              </button>
            </div>

            <div className="p-3.5 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded text-xs space-y-1.5 font-mono">
              <div className="flex justify-between">
                <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">
                  Patient Case:
                </span>
                <span className="font-bold text-[var(--admin-text-primary)]">
                  {revokingGrant.childDisplayName}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">
                  Assigned Doctor:
                </span>
                <span className="font-bold text-[var(--admin-text-primary)]">
                  Dr. {revokingGrant.doctorDisplayName}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-[var(--admin-text-muted)] uppercase text-[11px]">
                  Current Permission:
                </span>
                <span className="text-[var(--admin-text-secondary)]">
                  {revokingGrant.permission}
                </span>
              </div>
            </div>

            <p className="text-xs text-[var(--admin-text-secondary)] leading-relaxed">
              Revoking access immediately blocks the clinician from accessing this case. Existing
              historical clinical notes and sign-offs remain preserved in the audit log.
            </p>

            <AdminAlert error={revokeError} />

            <form onSubmit={handleRevokeAssignment} className="space-y-4">
              <div className="space-y-1.5">
                <label className="text-[11px] uppercase font-bold text-[var(--admin-text-muted)] font-mono">
                  Revocation Reason <span className="text-red-500">*</span>
                </label>
                <textarea
                  rows={2}
                  value={revokeReason}
                  onChange={(e) => setRevokeReason(e.target.value)}
                  placeholder="Record re-assignment context or case completion rationale..."
                  className="admin-input w-full h-auto py-2 px-3 text-xs font-mono"
                  required
                />
              </div>

              <div className="flex justify-end gap-2.5 pt-3 border-t border-[var(--admin-border)]">
                <button
                  type="button"
                  onClick={() => setRevokingGrant(null)}
                  className="admin-btn-secondary h-[40px] px-5 text-xs font-bold uppercase tracking-wider cursor-pointer"
                  disabled={submittingRevoke}
                >
                  CANCEL
                </button>
                <button
                  type="submit"
                  className="h-[40px] px-6 text-xs font-bold uppercase tracking-wider rounded border border-red-500/40 bg-red-500/10 hover:bg-red-500/20 text-red-600 dark:text-red-400 inline-flex items-center justify-center transition-colors cursor-pointer disabled:opacity-50 shadow-sm"
                  disabled={submittingRevoke}
                >
                  {submittingRevoke ? "REVOKING…" : "CONFIRM REVOCATION"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
