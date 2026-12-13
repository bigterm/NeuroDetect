import Link from "next/link";
import { ShieldIcon, LogOutIcon } from "@/components/admin/admin-icons";

export default function DoctorPendingPage() {
  return (
    <main
      id="main-content"
      className="flex min-h-screen flex-col items-center justify-center p-6 bg-[var(--admin-bg)]"
      style={{
        backgroundImage:
          "linear-gradient(var(--admin-grid) 1px, transparent 1px), linear-gradient(90deg, var(--admin-grid) 1px, transparent 1px)",
        backgroundSize: "32px 32px",
      }}
    >
      <div className="admin-card max-w-md w-full space-y-4 p-8 text-center shadow-xl">
        <div className="mx-auto w-12 h-12 rounded-sm border border-[var(--admin-border-strong)] bg-[var(--admin-surface-subtle)] flex items-center justify-center text-[var(--admin-text-primary)]">
          <ShieldIcon className="w-6 h-6" />
        </div>

        <div>
          <div className="text-[11px] font-bold font-mono tracking-wider uppercase text-amber-500">
            CREDENTIAL REVIEW PENDING
          </div>
          <h1 className="mt-1 text-xl font-bold tracking-tight text-[var(--admin-text-primary)] uppercase">
            ACCOUNT PENDING APPROVAL
          </h1>
          <p className="mt-2 text-xs text-[var(--admin-text-secondary)] leading-relaxed">
            Your clinician credentials are currently awaiting verification by an institutional administrator. You will receive notification once access to assigned pediatric screening records is granted.
          </p>
        </div>

        <div className="pt-4 border-t border-[var(--admin-border)] flex flex-col gap-2">
          <Link
            href="/doctor/onboarding"
            className="admin-btn-secondary h-10 text-xs font-semibold flex items-center justify-center"
          >
            VIEW CREDENTIAL DETAILS
          </Link>
          <a
            href="/auth/logout"
            className="admin-btn-primary h-10 text-xs font-bold flex items-center justify-center gap-2"
          >
            <LogOutIcon className="w-4 h-4 text-inherit" />
            <span>SIGN OUT</span>
          </a>
        </div>
      </div>
    </main>
  );
}
