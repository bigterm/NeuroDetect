"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { ThemeToggle } from "@/components/auth/ThemeToggle";
import {
  DashboardIcon,

  DoctorIcon,
  UsersIcon,
  CaregiverIcon,
  AssignmentIcon,
  AssessmentIcon,
  QuestionBankIcon,
  ReviewIcon,
  ReportIcon,
  CpuIcon,
  DatabaseIcon,
  AnalyticsIcon,
  ShieldIcon,
  AuditIcon,
  SettingsIcon,
  ProfileIcon,
  LogOutIcon,
  CloseIcon,
} from "./admin-icons";

interface AdminSidebarProps {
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
    label: "CORE MANAGEMENT",
    items: [
      { href: "/admin/dashboard", label: "OVERVIEW", icon: DashboardIcon },
      { href: "/admin/doctors", label: "DOCTORS", icon: DoctorIcon },
      { href: "/admin/patients", label: "PATIENTS", icon: UsersIcon },
      { href: "/admin/caregivers", label: "CAREGIVERS", icon: CaregiverIcon },
      { href: "/admin/assignments", label: "ASSIGNMENTS", icon: AssignmentIcon },
    ],
  },
  {
    label: "CLINICAL OPERATIONS",
    items: [
      { href: "/admin/assessments", label: "ASSESSMENTS", icon: AssessmentIcon },
      { href: "/admin/questionnaires", label: "QUESTION BANK", icon: QuestionBankIcon },
      { href: "/admin/cases", label: "CLINICAL REVIEWS", icon: ReviewIcon },
      { href: "/admin/reports", label: "REPORTS", icon: ReportIcon },
    ],
  },
  {
    label: "AI & RESEARCH",
    items: [
      { href: "/admin/ai-models", label: "AI MODELS", icon: CpuIcon },
      { href: "/admin/data-collection", label: "DATA COLLECTION", icon: DatabaseIcon },
      { href: "/admin/analytics", label: "ANALYTICS", icon: AnalyticsIcon },
    ],
  },
  {
    label: "SYSTEM",
    items: [
      { href: "/admin/users", label: "USER ACCOUNTS", icon: ShieldIcon },
      { href: "/admin/notifications", label: "NOTIFICATIONS", icon: AuditIcon },
      { href: "/admin/audit", label: "AUDIT LOGS", icon: AuditIcon },
      { href: "/admin/settings", label: "SETTINGS", icon: SettingsIcon },
    ],
  },
];

export function AdminSidebar({ open = false, onClose }: AdminSidebarProps) {
  const pathname = usePathname();

  function isItemActive(href: string) {
    if (href === "/admin/dashboard") {
      return pathname === "/admin/dashboard";
    }
    if (href === "/admin/patients") {
      return pathname === "/admin/patients";
    }
    if (href === "/admin/assessments") {
      return (
        pathname === "/admin/assessments" ||
        pathname === "/admin/assessment" ||
        pathname.startsWith("/admin/assessments")
      );
    }
    if (href === "/admin/questionnaires") {
      return (
        pathname === "/admin/questionnaires" ||
        pathname === "/admin/question-bank" ||
        pathname === "/admin/questionbank" ||
        pathname === "/admin/questions" ||
        pathname.startsWith("/admin/questionnaires")
      );
    }
    if (href === "/admin/cases") {
      return (
        pathname === "/admin/cases" ||
        pathname === "/admin/clinical-reviews" ||
        pathname === "/admin/reviews" ||
        pathname.startsWith("/admin/cases")
      );
    }
    if (href === "/admin/reports") {
      return (
        pathname === "/admin/reports" ||
        pathname === "/admin/report" ||
        pathname.startsWith("/admin/reports")
      );
    }
    if (href === "/admin/audit") {
      return pathname === "/admin/audit" || pathname.startsWith("/admin/audit-logs");
    }
    if (href === "/admin/ai-models") {
      return (
        pathname === "/admin/ai-models" ||
        pathname === "/admin/ai" ||
        pathname === "/admin/models" ||
        pathname.startsWith("/admin/ai-models")
      );
    }
    if (href === "/admin/data-collection") {
      return (
        pathname === "/admin/data-collection" ||
        pathname === "/admin/data" ||
        pathname === "/admin/research" ||
        pathname.startsWith("/admin/data-collection")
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

      <aside className={`admin-sidebar ${open ? "admin-sidebar-open" : ""}`} aria-label="Admin Navigation">
        {/* Brand Header */}
        <div className="admin-sidebar-header">
          <Link href="/admin/dashboard" className="admin-sidebar-brand" aria-label="NeuroAI Dashboard">
            <div className="admin-sidebar-icon" aria-hidden="true">
              AI
            </div>
            <div>
              <div className="admin-sidebar-title">NEUROAI</div>
              <div className="admin-sidebar-sub">INSTITUTIONAL PLATFORM</div>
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
              href="/admin/profile"
              onClick={onClose}
              className={`admin-nav-item flex-1 !mb-0 ${pathname === "/admin/profile" ? "admin-nav-active" : ""}`}
            >
              <ProfileIcon className="admin-nav-icon" />
              <span className="truncate">ADMIN PROFILE</span>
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
