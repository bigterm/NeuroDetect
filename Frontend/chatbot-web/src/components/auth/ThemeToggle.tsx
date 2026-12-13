"use client";

import { useTheme } from "next-themes";
import { useEffect, useState } from "react";
import { SunIcon, MoonIcon } from "./auth-icons";

export function ThemeToggle({ className = "" }: { className?: string }) {
  const { theme, setTheme, resolvedTheme } = useTheme();
  const [mounted, setMounted] = useState(false);

  // Avoid hydration mismatch — only render after mount
  useEffect(() => {
    setMounted(true);
  }, []);

  const buttonClasses = className ? className : "auth-toggle-btn";

  if (!mounted) {
    // Render a stable placeholder to prevent layout shift
    return (
      <button
        className={buttonClasses}
        aria-label="Toggle theme"
        disabled
        style={{ opacity: 0 }}
      >
        <SunIcon className="w-[18px] h-[18px]" />
      </button>
    );
  }

  const isDark = resolvedTheme === "dark";

  return (
    <button
      type="button"
      className={buttonClasses}
      onClick={() => setTheme(isDark ? "light" : "dark")}
      aria-label={isDark ? "Switch to light mode" : "Switch to dark mode"}
      title={isDark ? "Switch to light mode" : "Switch to dark mode"}
    >
      {isDark ? (
        <SunIcon className="w-[18px] h-[18px]" />
      ) : (
        <MoonIcon className="w-[18px] h-[18px]" />
      )}
    </button>
  );
}

