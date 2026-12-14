"use client";

import { useState, useEffect, type ReactNode } from "react";
import { usePathname } from "next/navigation";
import { DoctorSidebar } from "./DoctorSidebar";

interface DoctorShellProps {
  children: ReactNode;
}

export function DoctorShell({ children }: DoctorShellProps) {
  const pathname = usePathname();
  const [sidebarOpen, setSidebarOpen] = useState(false);

  // Suppress Next.js dev overlay indicator ("N 1 Issue X") on dev server
  useEffect(() => {
    if (typeof window === "undefined") return;

    const suppressDevOverlay = () => {
      const selectors = [
        "nextjs-portal",
        "[data-nextjs-toast]",
        "[data-nextjs-dialog-overlay]",
        "[data-nextjs-dev-indicator]",
        "button[data-nextjs-dev-indicator-button]",
        "#nextjs-dev-tools-indicator",
        ".__next-dev-tools-container",
      ];
      document.querySelectorAll(selectors.join(",")).forEach((node) => {
        const el = node as HTMLElement;
        el.style.display = "none";
        el.style.visibility = "hidden";
        el.style.pointerEvents = "none";
        el.style.opacity = "0";
      });
    };

    suppressDevOverlay();
    const observer = new MutationObserver(suppressDevOverlay);
    observer.observe(document.body, { childList: true, subtree: true });

    return () => observer.disconnect();
  }, []);

  if (pathname === "/doctor/pending") {
    return <>{children}</>;
  }

  return (
    <div className="admin-shell">
      <DoctorSidebar open={sidebarOpen} onClose={() => setSidebarOpen(false)} />
      <div className="admin-workspace">
        <div className="flex items-center justify-between px-4 py-2.5 border-b border-[var(--admin-border)] bg-[var(--admin-surface)] lg:hidden">
          <button
            type="button"
            onClick={() => setSidebarOpen(true)}
            className="admin-btn-secondary h-9 px-3 text-xs font-bold uppercase tracking-wider inline-flex items-center gap-2"
            aria-label="Open clinical navigation menu"
          >
            <span aria-hidden="true">☰</span>
            <span>MENU</span>
          </button>
          <span className="text-[11px] font-mono font-bold uppercase tracking-widest text-[var(--admin-text-muted)]">
            NEUROAI // DOCTOR
          </span>
        </div>
        {children}
      </div>
    </div>
  );
}
