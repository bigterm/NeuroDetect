import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { AuthShell } from "@/components/auth/AuthShell";
import { LoginForm } from "@/components/auth/LoginForm";
import { ShieldCheckIcon } from "@/components/auth/auth-icons";
import { getSession } from "@/lib/auth/session";

const ROLE_DEST: Record<string, string> = {
  ADMIN: "/admin/dashboard",
  DOCTOR: "/doctor/dashboard",
  PARENT: "/parent/dashboard",
};

interface PageProps {
  searchParams: Promise<{ error?: string; returnTo?: string }>;
}

export const metadata = {
  title: "Sign in | NeuroAI",
  description: "Secure institutional sign-in for NeuroAI clinical platform.",
};

export default async function LoginPage({ searchParams }: PageProps) {
  const params = await searchParams;
  const errorCode = params.error;
  const returnTo = params.returnTo;

  // Validate actual active session (prevents redirect loops on expired tokens)
  const validSession = await getSession().catch(() => null);
  if (validSession) {
    const cookieStore = await cookies();
    const role = cookieStore.get("nd_role")?.value ?? "";
    const dest =
      returnTo && returnTo.startsWith("/") && !returnTo.startsWith("//")
        ? returnTo
        : ROLE_DEST[role] ?? "/admin/dashboard";
    redirect(dest);
  }

  return (
    <AuthShell>
      <div className="auth-card" aria-labelledby="auth-heading">
        {/* Brand identity block */}
        <div className="auth-brand">
          <div className="auth-brand-icon-wrap" aria-hidden="true">
            <ShieldCheckIcon className="auth-brand-icon" />
          </div>
          <h1 id="auth-heading" className="auth-brand-name">
            NeuroAI
          </h1>
          <p className="auth-brand-sub">SECURE INSTITUTIONAL ACCESS</p>
        </div>

        {/* Unified Authentication Form */}
        <LoginForm initialError={errorCode} returnTo={returnTo} />
      </div>
    </AuthShell>
  );
}
