"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { identityApi, type Child } from "@/lib/api/identity-client";
import { AssessmentIcon } from "@/components/admin/admin-icons";
import { TrashIcon } from "@/components/ui/icons";

function calculateAge(birthDateStr: string | null): string {
  if (!birthDateStr) return "Age not specified";
  const birth = new Date(birthDateStr);
  if (isNaN(birth.getTime())) return "Age not specified";
  const now = new Date();
  const months = (now.getFullYear() - birth.getFullYear()) * 12 + (now.getMonth() - birth.getMonth());
  if (months < 12) return `${months} month${months === 1 ? "" : "s"}`;
  const years = Math.floor(months / 12);
  const remainingMonths = months % 12;
  return `${years} yr${years === 1 ? "" : "s"} ${remainingMonths > 0 ? `${remainingMonths} mo` : ""}`;
}

export default function MyChildrenPage() {
  const router = useRouter();
  const [children, setChildren] = useState<Child[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [startingChildId, setStartingChildId] = useState<string | null>(null);
  const [deleteTarget, setDeleteTarget] = useState<Child | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [actionSuccess, setActionSuccess] = useState<string | null>(null);

  const loadChildren = useCallback(async () => {
    try {
      const data = await identityApi.getChildren();
      setChildren(data);
      setError(null);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load linked children";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    let active = true;
    identityApi
      .getChildren()
      .then((data) => {
        if (active) setChildren(data);
      })
      .catch((err: unknown) => {
        if (active) {
          setError(err instanceof Error ? err.message : "Failed to load linked children");
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });

    return () => {
      active = false;
    };
  }, []);

  async function handleDeleteChild() {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await identityApi.deleteChild(deleteTarget.id);
      setChildren((prev) => prev.filter((c) => c.id !== deleteTarget.id));
      setActionSuccess(`Child profile for ${deleteTarget.displayName} was removed successfully.`);
      setDeleteTarget(null);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to remove child profile");
      setDeleteTarget(null);
    } finally {
      setDeleting(false);
    }
  }

  async function handleStartAssessment(childId: string) {
    setStartingChildId(childId);
    setError(null);
    try {
      // First check if active consent exists for this child
      const consent = await identityApi.getChildConsent(childId);
      if (!consent.hasActiveConsent) {
        // Redirect to consent form with explanation
        router.push(`/parent/children/${childId}/consent?required=true`);
        return;
      }
      router.push(`/parent/screenings?childId=${encodeURIComponent(childId)}`);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to start screening assessment";
      setError(msg);
      setStartingChildId(null);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CAREGIVER DIRECTORY // LINKED CHILDREN"
        title="MY / CHILDREN"
        subtitle="Pediatric patient profiles authorized under your caregiver account"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/parent/children/new"
              className="admin-btn-primary h-[44px] min-w-[170px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2 text-xs uppercase"
            >
              <span>+ REGISTER CHILD</span>
            </Link>
            <Link
              href="/parent/screenings"
              className="admin-btn-secondary h-[44px] min-w-[170px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2 text-xs uppercase"
            >
              <AssessmentIcon className="w-4 h-4 text-inherit" />
              <span>START SCREENING →</span>
            </Link>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert
          error={error}
          onRetry={() => {
            setLoading(true);
            setError(null);
            void loadChildren();
          }}
        />

        {/* Action Success Alert */}
        {actionSuccess && (
          <div className="p-3.5 bg-emerald-500/10 border border-emerald-500/30 rounded-[4px] flex items-center justify-between text-xs font-mono text-emerald-600">
            <span>✓ {actionSuccess}</span>
            <button
              type="button"
              onClick={() => setActionSuccess(null)}
              className="text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] font-bold uppercase ml-3 text-[11px]"
            >
              DISMISS
            </button>
          </div>
        )}

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Linked Children */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">LINKED CHILDREN</div>
              <div className="admin-stat-value">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  children.length
                )}
              </div>
              <div className="admin-stat-sub">Registered pediatric profiles</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>AUTHORIZED ROSTER</span>
              <span className="font-semibold text-emerald-500">• ACTIVE</span>
            </div>
          </div>

          {/* Card 2: Legal Guardianship */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">LEGAL GUARDIANSHIP</div>
              <div className="admin-stat-value text-emerald-500">
                {loading ? (
                  <span className="inline-block w-8 h-8 rounded bg-[var(--admin-surface-hover)] animate-pulse" />
                ) : error ? (
                  <span className="text-[var(--admin-text-muted)]">—</span>
                ) : (
                  children.length
                )}
              </div>
              <div className="admin-stat-sub">Verified legal caregiver linkage</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>LEGAL STATUS</span>
              <span className="font-semibold text-emerald-500">• VERIFIED</span>
            </div>
          </div>

          {/* Card 3: Screening Intake */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">SCREENING INTAKE</div>
              <div className="admin-stat-value text-[var(--admin-text-primary)]">
                ELIGIBLE
              </div>
              <div className="admin-stat-sub">Validated instruments available</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>INTAKE STATUS</span>
              <span className="font-semibold text-emerald-500">READY</span>
            </div>
          </div>

          {/* Card 4: Clinical Protection */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">GOVERNANCE</div>
              <div className="admin-stat-value text-[var(--admin-text-primary)]">
                SECURE
              </div>
              <div className="admin-stat-sub">Protected by institutional RBAC</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ACCESS POLICY</span>
              <span className="font-semibold text-emerald-500">• RESTRICTED</span>
            </div>
          </div>
        </div>

        {/* Main Workspace Card: Children Roster */}
        <div className="admin-card space-y-4 flex-1 flex flex-col">
          <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
            <div>
              <h2 className="admin-card-title text-base font-bold">LINKED PEDIATRIC PATIENTS</h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Authorized children under your guardianship linked by clinical administration
              </p>
            </div>
          </div>

          {loading ? (
            <div className="p-12 text-center text-xs text-[var(--admin-text-muted)] uppercase tracking-wider font-mono">
              Loading linked children…
            </div>
          ) : children.length === 0 ? (
            <div className="p-12 text-center text-sm text-[var(--admin-text-muted)] space-y-3">
              <div className="font-bold text-[var(--admin-text-primary)] uppercase text-base">
                NO CHILD PROFILES LINKED
              </div>
              <p className="text-xs max-w-md mx-auto">
                No child profiles are currently linked to your caregiver account. Register your child to calibrate age-appropriate questions and begin developmental screening.
              </p>
              <div className="pt-2">
                <Link
                  href="/parent/children/new"
                  className="admin-btn-primary h-[40px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2 text-xs uppercase"
                >
                  <span>+ REGISTER FIRST CHILD →</span>
                </Link>
              </div>
            </div>
          ) : (
            <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
              {children.map((child) => (
                <div
                  key={child.id}
                  className="border border-[var(--admin-border)] bg-[var(--admin-surface)] p-5 rounded-[4px] flex flex-col justify-between space-y-4 hover:border-[var(--admin-text-muted)] transition-colors"
                >
                  <div className="space-y-3">
                    <div className="flex items-start justify-between gap-3">
                      <div className="flex items-center gap-3">
                        <div className="w-10 h-10 rounded-[4px] bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] flex items-center justify-center font-bold text-sm text-[var(--admin-text-primary)]">
                          {child.displayName.slice(0, 2).toUpperCase()}
                        </div>
                        <div>
                          <h3 className="font-bold text-base text-[var(--admin-text-primary)] leading-tight">
                            {child.displayName}
                          </h3>
                          <p className="text-xs text-[var(--admin-text-muted)] font-mono">
                            ID: {child.id.slice(0, 8)}…
                          </p>
                        </div>
                      </div>
                      <span className="admin-badge admin-badge-success">
                        <span className="w-1.5 h-1.5 rounded-full bg-current" />
                        ACTIVE
                      </span>
                    </div>

                    <div className="grid grid-cols-2 gap-2 pt-2 border-t border-[var(--admin-border-subtle)] text-xs">
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px] uppercase font-mono">
                          AGE
                        </span>
                        <span className="font-semibold text-[var(--admin-text-primary)]">
                          {calculateAge(child.birthDate)}
                        </span>
                      </div>
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px] uppercase font-mono">
                          RELATIONSHIP
                        </span>
                        <span className="font-semibold text-[var(--admin-text-primary)]">
                          {child.relationshipType || "Guardian"}
                        </span>
                      </div>
                    </div>
                  </div>

                  <div className="pt-3 border-t border-[var(--admin-border-subtle)] flex items-center gap-2">
                    <Link
                      href={`/parent/children/${child.id}`}
                      className="admin-btn-secondary h-9 px-3 text-xs flex-1 inline-flex items-center justify-center gap-1 font-semibold uppercase"
                    >
                      <span>PROFILE</span>
                      <span>→</span>
                    </Link>
                    <button
                      type="button"
                      disabled={startingChildId === child.id}
                      onClick={() => handleStartAssessment(child.id)}
                      className="admin-btn-primary h-9 px-3 text-xs flex-1 inline-flex items-center justify-center gap-1 font-semibold uppercase disabled:opacity-50"
                    >
                      <span>{startingChildId === child.id ? "STARTING…" : "SCREENING"}</span>
                      <span>→</span>
                    </button>
                    <button
                      type="button"
                      onClick={() => setDeleteTarget(child)}
                      className="admin-btn-secondary !text-red-500 hover:!bg-red-500/10 hover:!border-red-500/40 h-9 px-2.5 text-xs inline-flex items-center justify-center gap-1 font-semibold rounded-[4px] cursor-pointer"
                      title={`Remove profile for ${child.displayName}`}
                      aria-label={`Remove profile for ${child.displayName}`}
                    >
                      <TrashIcon className="w-3.5 h-3.5" />
                      <span className="hidden sm:inline">REMOVE</span>
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Delete Child Confirmation Modal */}
      {deleteTarget && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4 backdrop-blur-xs"
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-dialog-title"
        >
          <div className="admin-card !p-6 max-w-md w-full rounded-[4px] border border-[var(--admin-border-strong)] bg-[var(--admin-surface)] space-y-4 shadow-xl">
            <div className="flex items-center gap-2">
              <span className="w-2 h-2 rounded-full bg-red-500" />
              <p className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                Caregiver Action // Confirm Removal
              </p>
            </div>
            <h3 id="delete-dialog-title" className="text-base font-bold uppercase tracking-tight text-[var(--admin-text-primary)]">
              Remove Child Profile?
            </h3>
            <p className="text-xs text-[var(--admin-text-secondary)] leading-relaxed">
              Are you sure you want to permanently remove the pediatric profile for{" "}
              <strong className="text-[var(--admin-text-primary)] font-bold">{deleteTarget.displayName}</strong>?
              All associated screening consent agreements and case relationships will be revoked. This action cannot be undone.
            </p>
            <div className="pt-2 flex items-center justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setDeleteTarget(null)}
                disabled={deleting}
                className="admin-btn-secondary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px]"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleDeleteChild}
                disabled={deleting}
                className="h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] bg-red-600 hover:bg-red-700 text-white inline-flex items-center gap-1.5 shadow-sm cursor-pointer disabled:opacity-50"
              >
                {deleting ? (
                  <>
                    <span className="loading-dot" aria-hidden="true" />
                    <span>Removing…</span>
                  </>
                ) : (
                  <>
                    <TrashIcon className="w-3.5 h-3.5" />
                    <span>Confirm Remove</span>
                  </>
                )}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
