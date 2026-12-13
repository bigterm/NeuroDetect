"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { BrandMark } from "@/components/ui/brand-mark";
import { PreclinicalBanner } from "@/components/ui/preclinical-banner";

const NAV_ITEMS = [
  { href: "/parent/dashboard", label: "Dashboard" },
  { href: "/parent/children", label: "My Children" },
  { href: "/parent/cases", label: "My Cases" },
  { href: "/parent/assessments", label: "My Assessments" },
  { href: "/parent/profile", label: "Profile" },
];

export function ParentHeader() {
  const pathname = usePathname();

  return (
    <div className="sticky top-0 z-30">
      <PreclinicalBanner />
      <header className="border-b border-[#dce8e5] bg-[#f8fbfa]/95 backdrop-blur-xl">
      <div className="mx-auto flex min-h-[72px] max-w-[1240px] items-center justify-between gap-4 px-4 sm:px-7">
        <div className="flex items-center gap-6">
          <Link href="/parent/dashboard" className="rounded-xl focus-visible:outline-offset-4" aria-label="NeuroDetect Home">
            <BrandMark />
          </Link>
          <nav className="hidden items-center gap-1 md:flex" aria-label="Parent Portal Navigation">
            {NAV_ITEMS.map((item) => {
              const active = pathname === item.href || (item.href !== "/parent/dashboard" && pathname.startsWith(item.href));
              return (
                <Link
                  key={item.href}
                  href={item.href}
                  className={`rounded-lg px-3 py-1.5 text-sm font-medium transition-colors ${
                    active
                      ? "bg-[#123f43] text-white"
                      : "text-[#3f5d5e] hover:bg-[#e7f0ee] hover:text-[#123f43]"
                  }`}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>
        </div>

        <div className="flex items-center gap-3">
          <Link
            href="/parent/children/new"
            className="hidden rounded-lg bg-[#254e50] px-3.5 py-1.5 text-sm font-semibold text-white shadow-sm hover:bg-[#1b3d3f] sm:inline-block"
          >
            + Add Child
          </Link>
          <a
            href="/auth/logout"
            className="rounded-lg border border-[#c8d9d6] px-3 py-1.5 text-sm font-medium text-[#254e50] hover:bg-[#f1f7f6]"
          >
            Sign out
          </a>
        </div>
      </div>

      {/* Mobile nav bar */}
      <div className="flex border-t border-[#e2ecea] px-4 py-2 md:hidden overflow-x-auto gap-1">
        {NAV_ITEMS.map((item) => {
          const active = pathname === item.href || (item.href !== "/parent/dashboard" && pathname.startsWith(item.href));
          return (
            <Link
              key={item.href}
              href={item.href}
              className={`shrink-0 rounded-lg px-2.5 py-1 text-xs font-medium transition-colors ${
                active
                  ? "bg-[#123f43] text-white"
                  : "text-[#3f5d5e] hover:bg-[#e7f0ee]"
              }`}
            >
              {item.label}
            </Link>
          );
        })}
      </div>
    </header>
  </div>
  );
}
