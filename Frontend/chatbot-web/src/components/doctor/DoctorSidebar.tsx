"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { ThemeToggle } from "@/components/auth/ThemeToggle";
import {
  DashboardIcon,
  UsersIcon,
  AssessmentIcon,
  ReviewIcon,
  CpuIcon,
  ReportIcon,
  ProfileIcon,
  LogOutIcon,
  CloseIcon,
  ShieldIcon,
} from "@/components/admin/admin-icons";

interface DoctorSidebarProps {
  open?: boolean;
  onClose?: () => void;
}

interface NavItem {
  href: string;
  label: string;
  icon: React.ComponentType<{ className?: string }>;
}

interface NavGroup {
  label: string;
  items: NavItem[];
}

const NAV_GROUPS: NavGroup[] = [
  {
    label: "WORKSPACE",
    items: [
      { href: "/doctor/dashboard", label: "OVERVIEW", icon: DashboardIcon },
      { href: "/doctor/patients", label: "MY PATIENTS", icon: UsersIcon },
      { href: "/doctor/assessments", label: "ASSESSMENTS", icon: AssessmentIcon },
      { href: "/doctor/reviews", label: "REVIEW QUEUE", icon: ReviewIcon },
    ],
  },
  {
    label: "CLINICAL",
    items: [
      { href: "/doctor/ai-findings", label: "AI FINDINGS", icon: CpuIcon },
      { href: "/doctor/reports", label: "REPORTS", icon: ReportIcon },
      { href: "/doctor/messages", label: "MESSAGES", icon: ReviewIcon },
      { href: "/doctor/notifications", label: "NOTIFICATIONS", icon: ShieldIcon },
    ],
  },
  {
    label: "CREDENTIALS",
    items: [
      { href: "/doctor/onboarding", label: "VERIFICATION", icon: ShieldIcon },
    ],
  },
];

export function DoctorSidebar({ open = false, onClose }: DoctorSidebarProps) {
  const pathname = usePathname();

  function isItemActive(href: string) {
    if (href === "/doctor/dashboard") {
      return pathname === "/doctor/dashboard";
    }
    if (href === "/doctor/patients") {
      return pathname === "/doctor/patients" || pathname.startsWith("/doctor/patients/");
    }
    if (href === "/doctor/assessments") {
      return pathname === "/doctor/assessments" || pathname.startsWith("/doctor/assessments/");
    }
    if (href === "/doctor/reviews") {
      return (
        pathname === "/doctor/reviews" ||
        pathname.startsWith("/doctor/reviews/") ||
        pathname.startsWith("/doctor/cases") ||
        pathname.startsWith("/doctor/screenings")
      );
    }
    if (href === "/doctor/ai-findings") {
      return pathname === "/doctor/ai-findings" || pathname.startsWith("/doctor/ai-findings/");
    }
    if (href === "/doctor/reports") {
      return pathname === "/doctor/reports" || pathname.startsWith("/doctor/reports/");
    }
    if (href === "/doctor/onboarding") {
      return pathname === "/doctor/onboarding" || pathname === "/doctor/pending";
    }
    return pathname.startsWith(href);
  }

  return (
    <>
      {/* Mobile Backdrop */}
      {open && (
        <div
          className="fixed inset-0 z-30 bg-black/60 backdrop-blur-sm lg:hidden"
          onClick={onClose}
          aria-hidden="true"
        />
      )}

      <aside className={`admin-sidebar ${open ? "admin-sidebar-open" : ""}`} aria-label="Clinical Navigation">
        {/* Brand Header — Aligned with 80px Horizontal Continuous Rule */}
        <div className="admin-sidebar-header">
          <Link href="/doctor/dashboard" className="admin-sidebar-brand" aria-label="NeuroAI Doctor Dashboard">
            <div className="admin-sidebar-icon !bg-[var(--admin-action-bg)] !text-[var(--admin-action-text)]" aria-hidden="true">
              MD
            </div>
            <div>
              <div className="admin-sidebar-title">NEUROAI</div>
              <div className="admin-sidebar-sub">CLINICAL WORKSPACE</div>
            </div>
          </Link>
          {onClose && (
            <button
              type="button"
              onClick={onClose}
              className="mr-3 p-1.5 text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)] lg:hidden"
              aria-label="Close clinical sidebar"
            >
              <CloseIcon className="w-5 h-5" />
            </button>
          )}
        </div>

        {/* Navigation Groups */}
        <div className="flex-1 overflow-y-auto py-2">
          {NAV_GROUPS.map((group) => (
            <div key={group.label} className="admin-nav-group">
              <span className="admin-nav-label">{group.label}</span>
              {group.items.map((item) => {
                const active = isItemActive(item.href);
                const IconComponent = item.icon;
                return (
                  <Link
                    key={item.href}
                    href={item.href}
                    onClick={onClose}
                    className={`admin-nav-item ${active ? "admin-nav-active" : ""}`}
                    aria-current={active ? "page" : undefined}
                  >
                    <IconComponent className="admin-nav-icon" />
                    <span>{item.label}</span>
                  </Link>
                );
              })}
            </div>
          ))}
        </div>

        {/* Bottom Profile (80%) + Theme Toggle (20%) & Sign-out */}
        <div className="admin-sidebar-footer">
          <div className="flex items-center gap-1.5 w-full">
            <Link
              href="/doctor/profile"
              onClick={onClose}
              className={`admin-nav-item flex-1 !mb-0 ${pathname === "/doctor/profile" ? "admin-nav-active" : ""}`}
            >
              <ProfileIcon className="admin-nav-icon" />
              <span className="truncate">DOCTOR PROFILE</span>
            </Link>
            <ThemeToggle className="admin-btn-secondary h-8 w-8 !p-0 inline-flex items-center justify-center flex-shrink-0" />
          </div>
          <a
            href="/auth/logout"
            className="admin-nav-item text-red-500 hover:bg-red-500/10 hover:text-red-400"
          >
            <LogOutIcon className="admin-nav-icon" />
            <span>SIGN OUT</span>
          </a>
        </div>
      </aside>
    </>
  );
}
