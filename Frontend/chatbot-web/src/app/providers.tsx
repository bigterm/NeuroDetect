"use client";

import { ThemeProvider } from "next-themes";
import { useEffect, type ReactNode } from "react";

export function Providers({ children }: { children: ReactNode }) {
  useEffect(() => {
    try {
      if (typeof window !== "undefined" && !localStorage.getItem("neuroai-theme")) {
        if (localStorage.getItem("theme") === "dark") {
          localStorage.removeItem("theme");
        }
      }
    } catch {}
  }, []);

  return (
    <ThemeProvider
      attribute="data-theme"
      defaultTheme="light"
      enableSystem={false}
      storageKey="neuroai-theme"
      disableTransitionOnChange={false}
    >
      {children}
    </ThemeProvider>
  );
}
