"use client";

import { use, useEffect, useState } from "react";
import Link from "next/link";
import { AdminHeader } from "@/components/admin/AdminHeader";
import {
  identityApi,
  type AdminUserDetail,
} from "@/lib/api/identity-client";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { formatDateTime } from "@/lib/utils/date";

export default function AdminUserDetailPage({
  params,
}: {
  params: Promise<{ userId: string }>;
}) {
  const { userId } = use(params);

  const [user, setUser] = useState<AdminUserDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  // Status modal
  const [showStatusModal, setShowStatusModal] = useState(false);
  const [reason, setReason] = useState("");
  const [submittingStatus, setSubmittingStatus] = useState(false);
  const [statusError, setStatusError] = useState<string | null>(null);

  const loadUser = () => {
    setLoading(true);
    identityApi
      .getAdminUserDetail(userId)
      .then((data) => {
        setUser(data);
        setError(null);
      })
      .catch((err) => setError(err.message || "Failed to load user details"))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadUser();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [userId]);

  const handleStatusSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!user) return;
    if (!reason.trim()) {
      setStatusError("Administrative justification is required.");
      return;
    }

    setSubmittingStatus(true);
    setStatusError(null);

    const nextActive = !user.active;

    try {
      await identityApi.updateAdminUserStatus(user.id, {
        active: nextActive,
        reason: reason.trim(),
      });
      setShowStatusModal(false);
      setReason("");
      loadUser();
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to update user status";
      setStatusError(msg);
    } finally {
      setSubmittingStatus(false);
    }
  };

  return (
    <div className="flex-1 flex flex-col">
      <AdminHeader
        eyebrow="SYSTEM // USER PROFILE"
        title={user ? (user.displayName || user.email || "USER ACCOUNT").toUpperCase() : "ACCOUNT DETAILS"}
        subtitle={`Identity ID: ${userId}`}
        actions={
          <Link href="/admin/users" className="admin-btn-secondary">
            &larr; Back to Directory
          </Link>
        }
      />

      <div className="p-3 sm:p-4 space-y-3 max-w-[1400px] w-full">
        {loading ? (
          <div className="p-8 text-center text-xs text-[var(--admin-text-muted)] font-mono uppercase tracking-wider">
            Loading user profile&hellip;
          </div>
        ) : error || !user ? (
          <AdminAlert error={error || "User account not found."} />
        ) : (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-3">
            {/* Left 2 Cols: User Details */}
            <div className="lg:col-span-2 space-y-3">
              <div className="admin-card">
                <div className="admin-card-header">
                  <h2 className="admin-card-title">ACCOUNT PROFILE</h2>
                  <div className="flex gap-2">
                    <span className="admin-badge admin-badge-neutral">{user.accountType}</span>
                    <span
                      className={`admin-badge ${
                        user.active ? "admin-badge-success" : "admin-badge-error"
                      }`}
                    >
                      {user.active ? "ACTIVE" : "SUSPENDED"}
                    </span>
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 text-xs font-mono">
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">DISPLAY NAME</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {user.displayName || "Not recorded"}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">INSTITUTIONAL EMAIL</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {user.email || "—"}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">PHONE NUMBER</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {user.phoneNumber || "Not provided"}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded">
                    <span className="text-[var(--admin-text-muted)] block mb-1">PREFERRED LANGUAGE</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)]">
                      {user.preferredLanguage.toUpperCase()}
                    </span>
                  </div>
                  <div className="p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded sm:col-span-2">
                    <span className="text-[var(--admin-text-muted)] block mb-1">KEYCLOAK IDENTITY SUBJECT</span>
                    <span className="text-sm font-bold text-[var(--admin-text-primary)] break-all">
                      {user.keycloakSubject}
                    </span>
                  </div>
                </div>

                {user.accountType === "DOCTOR" && (
                  <div className="mt-6 pt-4 border-t border-[var(--admin-border)] space-y-3">
                    <h3 className="admin-card-title text-xs">DOCTOR CREDENTIALS</h3>
                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs font-mono">
                      <div>
                        <strong>Reg #:</strong> {user.medicalRegistrationNumber || "Not recorded"}
                      </div>
                      <div>
                        <strong>Specialty:</strong> {user.specialty || "General Pediatrics"}
                      </div>
                      <div className="sm:col-span-2">
                        <strong>Hospital:</strong> {user.hospitalAffiliation || "Independent"}
                      </div>
                    </div>
                  </div>
                )}
              </div>

              {/* Audit History */}
              <div className="admin-card">
                <div className="admin-card-header">
                  <h2 className="admin-card-title">ACCOUNT AUDIT TRAIL</h2>
                  <span className="text-xs text-[var(--admin-text-muted)] font-mono">
                    {user.auditHistory?.length ?? 0} events
                  </span>
                </div>

                {!user.auditHistory || user.auditHistory.length === 0 ? (
                  <p className="text-xs text-[var(--admin-text-muted)] py-4 text-center">
                    No specific administrative actions recorded for this user.
                  </p>
                ) : (
                  <div className="admin-table-container">
                    <table className="admin-table">
                      <thead>
                        <tr>
                          <th>TIMESTAMP</th>
                          <th>EVENT</th>
                          <th>ACTOR</th>
                          <th>OUTCOME</th>
                        </tr>
                      </thead>
                      <tbody>
                        {user.auditHistory.map((a) => (
                          <tr key={a.id}>
                            <td className="font-mono text-xs text-[var(--admin-text-muted)] tabular-nums">
                              {formatDateTime(a.occurredAt)}
                            </td>
                            <td className="font-mono text-xs font-semibold">{a.eventType}</td>
                            <td className="font-mono text-xs text-[var(--admin-text-secondary)]">
                              {a.actorSubject.slice(0, 16)}&hellip;
                            </td>
                            <td>
                              <span
                                className={`admin-badge ${
                                  a.outcome === "SUCCESS" || a.outcome === "APPROVED" || a.outcome === "ACTIVATED"
                                    ? "admin-badge-success"
                                    : "admin-badge-error"
                                }`}
                              >
                                {a.outcome}
                              </span>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </div>
            </div>

            {/* Right Col: Access Actions */}
            <div className="space-y-3">
              <div className="admin-card">
                <h3 className="admin-card-title mb-2">ACCESS CONTROL</h3>
                <p className="text-xs text-[var(--admin-text-secondary)] mb-4">
                  Current state: <strong>{user.active ? "ACTIVE" : "SUSPENDED"}</strong>
                </p>

                <button
                  type="button"
                  onClick={() => setShowStatusModal(true)}
                  className={`w-full ${
                    user.active ? "admin-btn-secondary text-red-400 border-red-500/40" : "admin-btn-primary"
                  }`}
                >
                  {user.active ? "Suspend User Access" : "Reactivate User Account"}
                </button>
              </div>

              <div className="admin-card font-mono text-xs text-[var(--admin-text-muted)] space-y-2">
                <div>Created: {formatDateTime(user.createdAt)}</div>
                <div>Updated: {formatDateTime(user.updatedAt)}</div>
              </div>
            </div>
          </div>
        )}
      </div>

      {/* Status Modal */}
      {showStatusModal && user && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm">
          <div className="admin-card max-w-md w-full space-y-4">
            <div className="admin-card-header pb-2 border-b border-[var(--admin-border)]">
              <h3 className="admin-card-title">
                {user.active ? "CONFIRM ACCOUNT SUSPENSION" : "CONFIRM ACCOUNT REACTIVATION"}
              </h3>
              <button
                type="button"
                onClick={() => setShowStatusModal(false)}
                className="text-xs text-[var(--admin-text-muted)] hover:text-white"
              >
                ✕
              </button>
            </div>

            <p className="text-xs text-[var(--admin-text-secondary)]">
              {user.active
                ? `Suspend account for ${user.displayName || user.email}? This will immediately block session authentication.`
                : `Reactivate account for ${user.displayName || user.email}? This will restore portal privileges.`}
            </p>

            {statusError && (
              <div className="p-3 text-xs rounded border border-red-500/30 bg-red-500/10 text-red-400">
                {statusError}
              </div>
            )}

            <form onSubmit={handleStatusSubmit} className="space-y-4">
              <div className="space-y-1">
                <label className="text-xs uppercase font-bold text-[var(--admin-text-muted)]">
                  Administrative Reason
                </label>
                <textarea
                  rows={3}
                  value={reason}
                  onChange={(e) => setReason(e.target.value)}
                  placeholder="Record operational reason..."
                  className="admin-input w-full h-auto py-2"
                  required
                />
              </div>

              <div className="flex justify-end gap-2 pt-2 border-t border-[var(--admin-border)]">
                <button
                  type="button"
                  onClick={() => setShowStatusModal(false)}
                  className="admin-btn-secondary"
                  disabled={submittingStatus}
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className={user.active ? "admin-btn-secondary text-red-400 border-red-500/40" : "admin-btn-primary"}
                  disabled={submittingStatus}
                >
                  {submittingStatus ? "Saving..." : user.active ? "Confirm Suspension" : "Confirm Reactivation"}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
