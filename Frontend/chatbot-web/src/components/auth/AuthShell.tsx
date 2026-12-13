import type { ReactNode } from "react";
import Link from "next/link";
import { ThemeToggle } from "./ThemeToggle";

interface AuthShellProps {
  children: ReactNode;
}

export function AuthShell({ children }: AuthShellProps) {
  const currentYear = new Date().getFullYear();

  return (
    <div className="auth-shell">
      {/* Top navigation bar */}
      <header className="auth-topbar">
        <Link href="/login" className="auth-topbar-brand" aria-label="NeuroAI Home">
          NEUROAI
        </Link>
        <ThemeToggle />
      </header>

      {/* Main centered authentication content */}
      <main className="auth-main" role="main">
        {children}
      </main>

      {/* Minimal confidential footer */}
      <footer className="auth-footer">
        <span>&copy; {currentYear} NeuroAI &middot; Authorized Access Only</span>
      </footer>
    </div>
  );
}
