"use client";

import type { ReactNode } from "react";

export interface TabItem<T extends string = string> {
  id: T;
  label: string;
  badge?: number | string;
  icon?: ReactNode;
}

interface AdminTabsProps<T extends string = string> {
  tabs: TabItem<T>[];
  activeTab: T;
  onChange: (id: T) => void;
  variant?: "segmented" | "underline";
  className?: string;
}

export function AdminTabs<T extends string = string>({
  tabs,
  activeTab,
  onChange,
  variant = "segmented",
  className = "",
}: AdminTabsProps<T>) {
  if (variant === "underline") {
    return (
      <div className={`admin-tabs-underline ${className}`} role="tablist">
        {tabs.map((tab) => {
          const isActive = tab.id === activeTab;
          return (
            <button
              key={tab.id}
              type="button"
              role="tab"
              aria-selected={isActive}
              onClick={() => onChange(tab.id)}
              className={`admin-tab-underline ${isActive ? "admin-tab-active" : ""}`}
            >
              {tab.icon && <span className="w-4 h-4">{tab.icon}</span>}
              <span>{tab.label}</span>
              {tab.badge !== undefined && (
                <span className="admin-tab-badge">
                  {tab.badge}
                </span>
              )}
            </button>
          );
        })}
      </div>
    );
  }

  return (
    <div className={`admin-tabs ${className}`} role="tablist">
      {tabs.map((tab) => {
        const isActive = tab.id === activeTab;
        return (
          <button
            key={tab.id}
            type="button"
            role="tab"
            aria-selected={isActive}
            onClick={() => onChange(tab.id)}
            className={`admin-tab ${isActive ? "admin-tab-active" : ""}`}
          >
            {tab.icon && <span className="w-4 h-4">{tab.icon}</span>}
            <span>{tab.label}</span>
            {tab.badge !== undefined && (
              <span className="admin-tab-badge">
                {tab.badge}
              </span>
            )}
          </button>
        );
      })}
    </div>
  );
}
