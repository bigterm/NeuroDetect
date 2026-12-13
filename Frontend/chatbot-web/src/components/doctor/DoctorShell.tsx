"use client";

import { useState, useEffect, type ReactNode } from "react";
import { DoctorSidebar } from "./DoctorSidebar";

interface DoctorShellProps {
  children: ReactNode;
}

export function DoctorShell({ children }: DoctorShellProps) {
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

  return (
    <div className="admin-shell">
      <DoctorSidebar open={sidebarOpen} onClose={() => setSidebarOpen(false)} />
      <div className="admin-workspace">
        {children}
      </div>
    </div>
  );
}
