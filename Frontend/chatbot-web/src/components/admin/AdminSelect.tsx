"use client";

import { useState, useRef, useEffect, type ReactNode } from "react";
import { ChevronDownIcon, CheckIcon } from "@/components/admin/admin-icons";

export interface SelectOption<T extends string = string> {
  value: T;
  label: string;
  badge?: string;
  icon?: ReactNode;
}

interface AdminSelectProps<T extends string = string> {
  value: T;
  onChange: (val: T) => void;
  options: (SelectOption<T> | string)[];
  placeholder?: string;
  className?: string;
  size?: "sm" | "md";
  align?: "left" | "right";
  disabled?: boolean;
  id?: string;
  "aria-label"?: string;
  required?: boolean;
}

export function AdminSelect<T extends string = string>({
  value,
  onChange,
  options,
  placeholder = "Select an option...",
  className = "",
  size = "md",
  align = "left",
  disabled = false,
  id,
  "aria-label": ariaLabel,
}: AdminSelectProps<T>) {
  const [isOpen, setIsOpen] = useState(false);
  const containerRef = useRef<HTMLDivElement>(null);

  // Normalize options into structured SelectOption objects
  const normalizedOptions: SelectOption<T>[] = options.map((opt) =>
    typeof opt === "string" ? { value: opt as T, label: opt } : opt
  );

  const selectedOption = normalizedOptions.find((opt) => opt.value === value);

  // Close when clicking outside
  useEffect(() => {
    function handleClickOutside(event: MouseEvent) {
      if (containerRef.current && !containerRef.current.contains(event.target as Node)) {
        setIsOpen(false);
      }
    }

    if (isOpen) {
      document.addEventListener("mousedown", handleClickOutside);
    }
    return () => {
      document.removeEventListener("mousedown", handleClickOutside);
    };
  }, [isOpen]);

  // Handle escape key
  const handleKeyDown = (e: React.KeyboardEvent) => {
    if (disabled) return;
    if (e.key === "Escape") {
      setIsOpen(false);
    } else if (e.key === "Enter" || e.key === " ") {
      e.preventDefault();
      setIsOpen(!isOpen);
    }
  };

  const isSmall = size === "sm";
  const isRight = align === "right";
  const isFullWidth = className.includes("w-full");

  return (
    <div
      ref={containerRef}
      className={`relative select-none text-left ${isFullWidth ? "w-full" : "inline-block"} ${className}`}
    >
      <button
        type="button"
        id={id}
        aria-haspopup="listbox"
        aria-expanded={isOpen}
        aria-label={ariaLabel || placeholder}
        disabled={disabled}
        onClick={() => !disabled && setIsOpen(!isOpen)}
        onKeyDown={handleKeyDown}
        className={`w-full flex items-center justify-between gap-2 border rounded-[4px] font-medium transition-all outline-none ${
          isSmall
            ? "h-[36px] px-3 text-xs"
            : "h-[40px] px-3.5 text-xs sm:text-sm"
        } ${
          disabled
            ? "opacity-50 cursor-not-allowed bg-[var(--admin-surface-subtle)] border-[var(--admin-border)]"
            : isOpen
            ? "border-[var(--admin-border-strong)] bg-[var(--admin-surface)] text-[var(--admin-text-primary)] shadow-sm"
            : "bg-[var(--admin-surface)] border-[var(--admin-border)] hover:border-[var(--admin-border-strong)] text-[var(--admin-text-primary)] cursor-pointer"
        }`}
      >
        <span className="truncate text-left">
          {selectedOption ? selectedOption.label : placeholder}
        </span>
        <ChevronDownIcon
          className={`w-4 h-4 text-[var(--admin-text-muted)] flex-shrink-0 transition-transform duration-150 ${
            isOpen ? "rotate-180 text-[var(--admin-text-primary)]" : ""
          }`}
        />
      </button>

      {/* Custom In-DOM Popover Listbox (Zero OS Native Menus) */}
      {isOpen && (
        <div
          role="listbox"
          tabIndex={-1}
          className={`absolute z-50 ${isRight ? "right-0" : "left-0"} mt-1 ${
            isFullWidth ? "w-full min-w-full" : "min-w-full w-max max-w-sm"
          } max-h-64 overflow-y-auto bg-[var(--admin-surface)] border border-[var(--admin-border-strong)] rounded-[4px] shadow-xl py-1 focus:outline-none`}
        >
          {normalizedOptions.map((opt) => {
            const isSelected = opt.value === value;
            return (
              <button
                key={opt.value}
                type="button"
                role="option"
                aria-selected={isSelected}
                onClick={() => {
                  onChange(opt.value);
                  setIsOpen(false);
                }}
                className={`w-full text-left px-3.5 py-2 text-[13px] sm:text-sm min-h-[38px] flex items-center justify-between gap-3 transition-colors cursor-pointer ${
                  isSelected
                    ? "bg-[var(--admin-surface-subtle)] text-[var(--admin-text-primary)] font-bold"
                    : "text-[var(--admin-text-secondary)] hover:bg-[var(--admin-surface-hover)] hover:text-[var(--admin-text-primary)] font-medium"
                }`}
              >
                <div className="flex items-center gap-2 truncate">
                  {opt.icon && <span className="flex-shrink-0">{opt.icon}</span>}
                  <span className="truncate">{opt.label}</span>
                </div>
                {isSelected && (
                  <CheckIcon className="w-3.5 h-3.5 flex-shrink-0 text-inherit" />
                )}
                {opt.badge && !isSelected && (
                  <span className="text-[10px] px-1.5 py-0.5 rounded bg-[var(--admin-surface-hover)] text-[var(--admin-text-muted)]">
                    {opt.badge}
                  </span>
                )}
              </button>
            );
          })}
        </div>
      )}
    </div>
  );
}
