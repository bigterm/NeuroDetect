import { cookies } from "next/headers";
import Link from "next/link";
import { AuthShell } from "@/components/auth/AuthShell";
import { CheckCircleIcon, ShieldCheckIcon, AlertCircleIcon } from "@/components/auth/auth-icons";

export const metadata = {
  title: "Signed Out | NeuroAI",
  description: "Your session has ended securely. NeuroAI institutional access.",
};

const ROLE_DEST: Record<string, string> = {
  ADMIN: "/admin/dashboard",
  DOCTOR: "/doctor/dashboard",
  PARENT: "/parent/dashboard",
};

export default async function SignedOutPage() {
  const cookieStore = await cookies();
  const session = cookieStore.get("nd_session")?.value;
  const role = cookieStore.get("nd_role")?.value ?? "";

  // If a user navigates to /signed-out but still has an active session
  if (session) {
    const dashboardUrl = ROLE_DEST[role] ?? "/admin/dashboard";
    return (
      <AuthShell>
        <div className="auth-card" aria-labelledby="signed-out-heading">
          <div className="auth-signed-out-box">
            <div
              className="auth-brand-icon-wrap"
              style={{ width: 56, height: 56, borderRadius: "50%", marginBottom: 18 }}
              aria-hidden="true"
            >
              <AlertCircleIcon style={{ width: 28, height: 28, color: "var(--auth-focus)" }} />
            </div>

            <h1 id="signed-out-heading" className="auth-signed-out-title">
              Active Session Detected
            </h1>

            <p className="auth-signed-out-desc">
              You are currently signed in as <strong>{role || "Authorized User"}</strong>.
              You must sign out to terminate this session.
            </p>

            <div className="auth-signed-out-actions">
              <Link href={dashboardUrl} className="auth-btn">
                Return to Dashboard
              </Link>
              <Link
                href="/auth/logout"
                className="auth-sso-btn"
                style={{ textAlign: "center" }}
              >
                Sign Out Now
              </Link>
            </div>

            <div className="auth-sub-note">
              NeuroAI &middot; Secure Institutional Access
            </div>
          </div>
        </div>
      </AuthShell>
    );
  }

  // Session has ended successfully
  return (
    <AuthShell>
      <div className="auth-card" aria-labelledby="signed-out-heading">
        <div className="auth-signed-out-box">
          {/* Success Check Icon */}
          <div className="auth-success-icon-wrap" aria-hidden="true">
            <CheckCircleIcon className="auth-success-icon" />
          </div>

          {/* Heading */}
          <h1 id="signed-out-heading" className="auth-signed-out-title">
            Signed out successfully
          </h1>

          {/* Description */}
          <p className="auth-signed-out-desc">
            Your session has ended. You can safely close this window or sign in again.
          </p>

          {/* Primary Action Button */}
          <div className="auth-signed-out-actions">
            <Link href="/login" className="auth-btn">
              Back to Sign In
            </Link>
          </div>

          {/* Institutional note */}
          <div className="auth-sub-note">
            NeuroAI &middot; Secure Institutional Access
          </div>
        </div>
      </div>
    </AuthShell>
  );
}
