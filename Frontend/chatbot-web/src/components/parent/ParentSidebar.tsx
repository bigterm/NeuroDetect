"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { ThemeToggle } from "@/components/auth/ThemeToggle";
import {
  DashboardIcon,
  UsersIcon,
  AssessmentIcon,
  ReviewIcon,
  ReportIcon,
  ProfileIcon,
  LogOutIcon,
  CloseIcon,
} from "@/components/admin/admin-icons";

interface ParentSidebarProps {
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
      { href: "/parent/dashboard", label: "OVERVIEW", icon: DashboardIcon },
      { href: "/parent/children", label: "MY CHILDREN", icon: UsersIcon },
      { href: "/parent/screenings", label: "SCREENING CENTER", icon: AssessmentIcon },
      { href: "/parent/cases", label: "SCREENING HISTORY", icon: ReviewIcon },
      { href: "/parent/assessments", label: "REPORTS & RESULTS", icon: ReportIcon },
      { href: "/parent/messages", label: "MESSAGES", icon: UsersIcon },
      { href: "/parent/notifications", label: "NOTIFICATIONS", icon: AssessmentIcon },
    ],
  },
];

export function ParentSidebar({ open = false, onClose }: ParentSidebarProps) {
  const pathname = usePathname();

  function isItemActive(href: string) {
    if (href === "/parent/dashboard") {
      return pathname === "/parent/dashboard";
    }
    if (href === "/parent/children") {
      return (
        pathname === "/parent/children" ||
        pathname.startsWith("/parent/children/")
      );
    }
    if (href === "/parent/screenings") {
      return (
        pathname === "/parent/screenings" ||
        pathname.startsWith("/parent/screenings/")
      );
    }
    if (href === "/parent/cases") {
      return (
        pathname === "/parent/cases" ||
        pathname.startsWith("/parent/cases/") ||
        pathname === "/parent/history"
      );
    }
    if (href === "/parent/assessments") {
      return (
        pathname === "/parent/assessments" ||
        pathname.startsWith("/parent/assessments/") ||
        pathname === "/parent/reports"
      );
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

      <aside className={`admin-sidebar ${open ? "admin-sidebar-open" : ""}`} aria-label="Caregiver Navigation">
        {/* Brand Header — Aligned with 80px Horizontal Continuous Rule */}
        <div className="admin-sidebar-header">
          <Link href="/parent/dashboard" className="admin-sidebar-brand" aria-label="NeuroAI Caregiver Portal">
            <div className="admin-sidebar-icon !bg-[var(--admin-action-bg)] !text-[var(--admin-action-text)]" aria-hidden="true">
              CG
            </div>
            <div>
              <div className="admin-sidebar-title">NEUROAI</div>
              <div className="admin-sidebar-sub">PATIENT WORKSPACE</div>
            </div>
          </Link>
          {onClose && (
            <button
              type="button"
              onClick={onClose}
              className="mr-3 p-1.5 text-[var(--admin-text-secondary)] hover:text-[var(--admin-text-primary)] lg:hidden"
              aria-label="Close navigation sidebar"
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
              href="/parent/profile"
              onClick={onClose}
              className={`admin-nav-item flex-1 !mb-0 ${pathname === "/parent/profile" ? "admin-nav-active" : ""}`}
            >
              <ProfileIcon className="admin-nav-icon" />
              <span className="truncate">MY PROFILE</span>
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
