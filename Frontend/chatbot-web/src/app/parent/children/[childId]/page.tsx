"use client";

import { useCallback, useEffect, useState, use } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { AdminSelect } from "@/components/admin/AdminSelect";
import {
  identityApi,
  type ChildDetail,
  type ChildAssessment,
} from "@/lib/api/identity-client";
import { formatDate } from "@/lib/utils/date";
import {
  AssessmentIcon,
  ShieldIcon,
} from "@/components/admin/admin-icons";
import { TrashIcon } from "@/components/ui/icons";
import {
  INDIA_STATES,
  INDIA_STATES_DISTRICTS,
} from "@/lib/data/india-locations";

function calculateAge(birthDateStr: string | null): string {
  if (!birthDateStr) return "Not specified";
  const birth = new Date(birthDateStr);
  if (isNaN(birth.getTime())) return "Not specified";
  const now = new Date();
  const months = (now.getFullYear() - birth.getFullYear()) * 12 + (now.getMonth() - birth.getMonth());
  if (months < 12) return `${months} months`;
  const years = Math.floor(months / 12);
  const remainingMonths = months % 12;
  return `${years} years${remainingMonths > 0 ? ` ${remainingMonths} months` : ""}`;
}

const RELATIONSHIP_OPTIONS = [
  "Mother",
  "Father",
  "Legal Guardian",
  "Grandparent",
  "Foster Parent",
  "Primary Caregiver",
];

export default function ChildDetailsPage({
  params,
}: {
  params: Promise<{ childId: string }>;
}) {
  const { childId } = use(params);
  const router = useRouter();

  const [child, setChild] = useState<ChildDetail | null>(null);
  const [assessments, setAssessments] = useState<ChildAssessment[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [starting, setStarting] = useState(false);

  // Edit state
  const [isEditing, setIsEditing] = useState(false);
  const [editName, setEditName] = useState("");
  const [editRelationship, setEditRelationship] = useState("");
  const [editBirthDate, setEditBirthDate] = useState("");
  const [editState, setEditState] = useState("");
  const [editDistrict, setEditDistrict] = useState("");
  const [savingEdit, setSavingEdit] = useState(false);
  const [editError, setEditError] = useState<string | null>(null);

  function handleEditStateChange(nextState: string) {
    setEditState(nextState);
    setEditDistrict("");
  }

  // Delete state
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deletingChild, setDeletingChild] = useState(false);

  async function handleDeleteChild() {
    setDeletingChild(true);
    try {
      await identityApi.deleteChild(childId);
      router.push("/parent/children");
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to remove child profile");
      setConfirmingDelete(false);
      setDeletingChild(false);
    }
  }

  const loadChildDetails = useCallback(() => {
    setError(null);
    Promise.all([
      identityApi.getChild(childId),
      identityApi.getChildAssessments(childId),
    ])
      .then(([childData, assessData]) => {
        setChild(childData);
        setAssessments(assessData);
        setEditName(childData.displayName);
        setEditRelationship(childData.relationshipType);
        setEditBirthDate(childData.birthDate ?? "");
        const resolvedState =
          childData.state && INDIA_STATES_DISTRICTS[childData.state]
            ? childData.state
            : "";
        setEditState(resolvedState);
        const stateDistricts = resolvedState ? INDIA_STATES_DISTRICTS[resolvedState] ?? [] : [];
        setEditDistrict(
          childData.district && stateDistricts.includes(childData.district)
            ? childData.district
            : "",
        );
      })
      .catch((err) => setError(err.message || "Failed to load child details"));
  }, [childId]);

  useEffect(() => {
    loadChildDetails();
  }, [loadChildDetails]);

  async function handleStartAssessment() {
    if (!child) return;
    setStarting(true);
    setError(null);

    try {
      if (!child.hasActiveConsent) {
        router.push(`/parent/children/${childId}/consent?required=true`);
        return;
      }
      router.push(`/parent/screenings?childId=${encodeURIComponent(childId)}`);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to start screening assessment";
      setError(msg);
      setStarting(false);
    }
  }

  async function handleSaveEdit(e: React.FormEvent) {
    e.preventDefault();
    if (!editName.trim()) {
      setEditError("Name is required");
      return;
    }

    setSavingEdit(true);
    setEditError(null);

    try {
      const updated = await identityApi.updateChild(childId, {
        displayName: editName.trim(),
        birthDate: editBirthDate || null,
        relationshipType: editRelationship,
        state: editState || null,
        district: editDistrict || null,
      });
      setChild(updated);
      setIsEditing(false);
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to save changes";
      setEditError(msg);
    } finally {
      setSavingEdit(false);
    }
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="CAREGIVER DIRECTORY // CHILD PROFILE"
        title={child ? `${child.displayName.toUpperCase()} / PROFILE` : "CHILD / PROFILE"}
        subtitle="Pediatric demographic details, guardian relationship, legal consent, and assessment timeline"
        actions={
          <div className="flex items-center gap-2.5">
            <Link
              href="/parent/children"
              className="admin-btn-secondary h-[44px] min-w-[150px] px-4 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs"
            >
              <span>← ALL CHILDREN</span>
            </Link>
            <button
              type="button"
              disabled={starting || !child}
              onClick={handleStartAssessment}
              className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2 disabled:opacity-50"
            >
              <AssessmentIcon className="w-4 h-4 text-inherit" />
              <span>
                {starting
                  ? "STARTING…"
                  : child?.hasActiveConsent
                  ? "START SCREENING →"
                  : "SIGN CONSENT TO START →"}
              </span>
            </button>
            <button
              type="button"
              disabled={deletingChild || !child}
              onClick={() => setConfirmingDelete(true)}
              className="admin-btn-secondary !text-red-500 hover:!bg-red-500/10 hover:!border-red-500/40 h-[44px] px-3.5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-1.5 uppercase text-xs cursor-pointer disabled:opacity-50"
              title="Remove child profile"
            >
              <TrashIcon className="w-3.5 h-3.5" />
              <span>REMOVE PROFILE</span>
            </button>
          </div>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={loadChildDetails} />

        {/* 4 Summary Metric Cards */}
        {child && (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
            {/* Card 1: Age */}
            <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
              <div>
                <div className="admin-stat-label">DEVELOPMENTAL AGE</div>
                <div className="admin-stat-value text-[var(--admin-text-primary)]">
                  {calculateAge(child.birthDate)}
                </div>
                <div className="admin-stat-sub">
                  DOB: {child.birthDate ? formatDate(child.birthDate) : "Not recorded"}
                </div>
              </div>
              <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                <span>AGE BAND</span>
                <span className="font-semibold text-emerald-500">• CALIBRATED</span>
              </div>
            </div>

            {/* Card 2: Relationship */}
            <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
              <div>
                <div className="admin-stat-label">RELATIONSHIP</div>
                <div className="admin-stat-value text-[var(--admin-text-primary)] truncate">
                  {child.relationshipType || "Guardian"}
                </div>
                <div className="admin-stat-sub">Authorized legal guardian</div>
              </div>
              <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                <span>LINKAGE</span>
                <span className="font-semibold text-emerald-500">• VERIFIED</span>
              </div>
            </div>

            {/* Card 3: Consent */}
            <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
              <div>
                <div className="admin-stat-label">SCREENING CONSENT</div>
                <div className={`admin-stat-value ${child.hasActiveConsent ? "text-emerald-500" : "text-amber-500"}`}>
                  {child.hasActiveConsent ? "ACTIVE" : "NEEDED"}
                </div>
                <div className="admin-stat-sub">
                  {child.hasActiveConsent ? "Agreement signed" : "Signature required"}
                </div>
              </div>
              <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                <span>STATUS</span>
                <span className={`font-semibold ${child.hasActiveConsent ? "text-emerald-500" : "text-amber-500"}`}>
                  {child.hasActiveConsent ? "VALIDATED" : "PENDING"}
                </span>
              </div>
            </div>

            {/* Card 4: Screenings Count */}
            <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
              <div>
                <div className="admin-stat-label">TOTAL ASSESSMENTS</div>
                <div className="admin-stat-value">
                  {assessments.length}
                </div>
                <div className="admin-stat-sub">Screening records on file</div>
              </div>
              <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
                <span>HISTORY</span>
                <span className="font-semibold text-emerald-500">• RECORDED</span>
              </div>
            </div>
          </div>
        )}

        {/* Workspace Card */}
        {child && (
          <div className="space-y-4">
            {/* Demographics Card */}
            <div className="admin-card space-y-4">
              <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                <div>
                  <h2 className="admin-card-title text-base font-bold">CHILD INFORMATION</h2>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Authorized demographic details linked to your care
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setIsEditing(!isEditing)}
                  className="admin-btn-secondary h-8 px-3 text-xs font-semibold uppercase"
                >
                  {isEditing ? "CANCEL EDITING" : "EDIT DETAILS"}
                </button>
              </div>

              {isEditing ? (
                <form onSubmit={handleSaveEdit} className="space-y-4 pt-2">
                  {editError && (
                    <div className="p-3 bg-red-500/10 border border-red-500/20 text-red-500 text-xs rounded">
                      {editError}
                    </div>
                  )}
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                    <div>
                      <label htmlFor="edit-name" className="admin-stat-label block text-xs mb-1">
                        CHILD DISPLAY NAME *
                      </label>
                      <input
                        id="edit-name"
                        type="text"
                        required
                        value={editName}
                        onChange={(e) => setEditName(e.target.value)}
                        className="admin-input w-full h-[40px] px-3 text-xs"
                      />
                    </div>
                    <div>
                      <label htmlFor="edit-birthdate" className="admin-stat-label block text-xs mb-1">
                        DATE OF BIRTH
                      </label>
                      <input
                        id="edit-birthdate"
                        type="date"
                        value={editBirthDate}
                        onChange={(e) => setEditBirthDate(e.target.value)}
                        className="admin-input w-full h-[40px] px-3 text-xs"
                      />
                    </div>
                    <div>
                      <label htmlFor="edit-rel" className="admin-stat-label block text-xs mb-1">
                        RELATIONSHIP
                      </label>
                      <AdminSelect
                        id="edit-rel"
                        value={editRelationship}
                        onChange={(val) => setEditRelationship(val)}
                        options={RELATIONSHIP_OPTIONS}
                        aria-label="Relationship to child"
                        className="w-full"
                      />
                    </div>
                  </div>
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                    <div>
                      <label htmlFor="edit-state" className="admin-stat-label block text-xs mb-1">
                        STATE / UT
                      </label>
                      <select
                        id="edit-state"
                        value={editState}
                        onChange={(e) => handleEditStateChange(e.target.value)}
                        className="admin-input w-full h-[40px] px-3 text-xs"
                      >
                        <option value="">Select State / UT…</option>
                        {INDIA_STATES.map((st) => (
                          <option key={st} value={st}>
                            {st}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div>
                      <label htmlFor="edit-district" className="admin-stat-label block text-xs mb-1">
                        DISTRICT / CITY
                      </label>
                      <select
                        id="edit-district"
                        disabled={!editState}
                        value={editDistrict}
                        onChange={(e) => setEditDistrict(e.target.value)}
                        className="admin-input w-full h-[40px] px-3 text-xs disabled:opacity-50"
                      >
                        <option value="">
                          {editState ? "Select District / City…" : "Select State first…"}
                        </option>
                        {(INDIA_STATES_DISTRICTS[editState] ?? []).map((dist) => (
                          <option key={dist} value={dist}>
                            {dist}
                          </option>
                        ))}
                      </select>
                    </div>
                  </div>
                  <div className="flex justify-end gap-2 pt-3 mt-1 border-t border-[var(--admin-border-subtle)]">
                    <button
                      type="button"
                      onClick={() => setIsEditing(false)}
                      className="admin-btn-secondary h-9 px-4 text-xs font-semibold"
                    >
                      CANCEL
                    </button>
                    <button
                      type="submit"
                      disabled={savingEdit}
                      className="admin-btn-primary h-9 px-5 text-xs font-bold uppercase tracking-wider disabled:opacity-50"
                    >
                      {savingEdit ? "SAVING…" : "SAVE CHANGES"}
                    </button>
                  </div>
                </form>
              ) : (
                <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 pt-1">
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] font-mono uppercase block">
                      FULL NAME
                    </span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {child.displayName}
                    </span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] font-mono uppercase block">
                      DATE OF BIRTH
                    </span>
                    <span className="text-sm font-semibold text-[var(--admin-text-primary)]">
                      {child.birthDate ? formatDate(child.birthDate) : "Not specified"}
                    </span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] font-mono uppercase block">
                      LOCATION
                    </span>
                    <span className="text-sm font-semibold text-[var(--admin-text-primary)]">
                      {child.district && child.state
                        ? `${child.district}, ${child.state}`
                        : child.district || child.state || "Not recorded"}
                    </span>
                  </div>
                  <div>
                    <span className="text-[var(--admin-text-muted)] text-[10px] font-mono uppercase block">
                      PATIENT ID
                    </span>
                    <span className="text-xs font-mono font-bold text-[var(--admin-text-secondary)]">
                      {child.id}
                    </span>
                  </div>
                </div>
              )}
            </div>

            {/* Consent Status Card */}
            <div className="admin-card space-y-3">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                  <h3 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                    SCREENING CONSENT & DATA PRIVACY
                  </h3>
                  <p className="text-xs text-[var(--admin-text-secondary)] mt-0.5">
                    {child.hasActiveConsent
                      ? `Active parental screening agreement on record since ${
                          child.consentGrantedAt ? formatDate(child.consentGrantedAt) : "registration"
                        }.`
                      : "Parental consent is legally required before clinical screening questions can be administered."}
                  </p>
                </div>
                <Link
                  href={`/parent/children/${childId}/consent`}
                  className={`h-9 px-4 text-xs font-bold uppercase tracking-wider inline-flex items-center justify-center gap-1.5 rounded-[4px] flex-shrink-0 ${
                    child.hasActiveConsent
                      ? "admin-btn-secondary"
                      : "admin-btn-primary"
                  }`}
                >
                  <ShieldIcon className="w-3.5 h-3.5 text-inherit" />
                  <span>{child.hasActiveConsent ? "MANAGE CONSENT" : "COMPLETE CONSENT →"}</span>
                </Link>
              </div>
            </div>

            {/* Assessment History for this child */}
            <div className="admin-card space-y-4">
              <div className="flex items-center justify-between pb-3 border-b border-[var(--admin-border)]">
                <div>
                  <h3 className="admin-card-title text-base font-bold">ASSESSMENT TIMELINE</h3>
                  <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                    Developmental screening sessions recorded for {child.displayName}
                  </p>
                </div>
              </div>

              {assessments.length === 0 ? (
                <div className="p-8 text-center text-sm text-[var(--admin-text-muted)] space-y-2">
                  <p className="font-semibold text-[var(--admin-text-primary)] uppercase">
                    NO ASSESSMENTS RECORDED
                  </p>
                  <p className="text-xs max-w-sm mx-auto">
                    No developmental evaluations have been started for {child.displayName} yet.
                  </p>
                  <div className="pt-2">
                    <button
                      type="button"
                      disabled={starting}
                      onClick={handleStartAssessment}
                      className="admin-btn-primary h-8 px-4 text-xs font-bold uppercase"
                    >
                      {child.hasActiveConsent ? "START SCREENING →" : "COMPLETE CONSENT →"}
                    </button>
                  </div>
                </div>
              ) : (
                <div className="admin-table-container">
                  <table className="admin-table">
                    <thead>
                      <tr>
                        <th>SESSION REF</th>
                        <th>STARTED DATE</th>
                        <th>COMPLETED DATE</th>
                        <th>STATUS</th>
                        <th className="text-right">ACTIONS</th>
                      </tr>
                    </thead>
                    <tbody>
                      {assessments.map((a) => (
                        <tr key={a.id}>
                          <td className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                            {a.id.slice(0, 8)}…
                          </td>
                          <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                            {formatDate(a.startedAt)}
                          </td>
                          <td className="text-xs text-[var(--admin-text-secondary)] font-mono">
                            {a.completedAt ? formatDate(a.completedAt) : "—"}
                          </td>
                          <td>
                            <span
                              className={`admin-badge ${
                                a.status === "ACTIVE"
                                  ? "admin-badge-warning"
                                  : "admin-badge-success"
                              }`}
                            >
                              <span className="w-1.5 h-1.5 rounded-full bg-current" />
                              {a.status === "ACTIVE" ? "IN PROGRESS" : a.status}
                            </span>
                          </td>
                          <td className="text-right">
                            <Link
                              href={
                                a.status === "ACTIVE"
                                  ? `/chat/${a.conversationId}`
                                  : `/parent/assessments/${a.assessmentId || a.id}/summary`
                              }
                              className="admin-btn-primary h-8 px-3 text-xs inline-flex items-center gap-1 font-semibold"
                            >
                              <span>{a.status === "ACTIVE" ? "RESUME" : "VIEW SUMMARY"}</span>
                              <span>→</span>
                            </Link>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </div>
        )}
      </div>

      {/* Delete Child Confirmation Modal */}
      {confirmingDelete && child && (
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
              <strong className="text-[var(--admin-text-primary)] font-bold">{child.displayName}</strong>?
              All associated screening consent agreements, relationship records, and case linkages will be revoked. This action cannot be undone.
            </p>
            <div className="pt-2 flex items-center justify-end gap-2.5">
              <button
                type="button"
                onClick={() => setConfirmingDelete(false)}
                disabled={deletingChild}
                className="admin-btn-secondary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px]"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={handleDeleteChild}
                disabled={deletingChild}
                className="h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] bg-red-600 hover:bg-red-700 text-white inline-flex items-center gap-1.5 shadow-sm cursor-pointer disabled:opacity-50"
              >
                {deletingChild ? (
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
