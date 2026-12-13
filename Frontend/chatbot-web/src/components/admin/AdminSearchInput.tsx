"use client";

import { SearchIcon, CloseIcon } from "@/components/admin/admin-icons";

interface AdminSearchInputProps {
  value: string;
  onChange: (value: string) => void;
  onSubmit?: () => void;
  placeholder?: string;
  className?: string;
  size?: "sm" | "md";
  id?: string;
  "aria-label"?: string;
}

export function AdminSearchInput({
  value,
  onChange,
  onSubmit,
  placeholder = "Search records...",
  className = "",
  size = "md",
  id,
  "aria-label": ariaLabel,
}: AdminSearchInputProps) {
  const isSmall = size === "sm";

  const handleKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Enter" && onSubmit) {
      e.preventDefault();
      onSubmit();
    }
  };

  return (
    <div className={`relative flex items-center w-full ${className}`}>
      {/* Icon with guaranteed left alignment & pointer-events-none */}
      <SearchIcon
        className={`absolute left-3 text-[var(--admin-text-muted)] pointer-events-none ${
          isSmall ? "w-3.5 h-3.5" : "w-4 h-4"
        }`}
      />

      {/* Input with strict forced 38px left padding */}
      <input
        type="text"
        id={id}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        onKeyDown={handleKeyDown}
        placeholder={placeholder}
        aria-label={ariaLabel || placeholder}
        style={{ paddingLeft: "38px", paddingRight: value ? "32px" : "12px" }}
        className={`w-full bg-[var(--admin-surface)] border border-[var(--admin-border)] hover:border-[var(--admin-border-strong)] focus:border-[var(--admin-focus)] focus:ring-1 focus:ring-[var(--admin-focus)] rounded text-[var(--admin-text-primary)] placeholder-[var(--admin-text-muted)] transition-colors outline-none font-normal ${
          isSmall ? "h-8 text-xs font-mono" : "h-10 text-[13px] sm:text-sm"
        }`}
      />

      {/* Clear Button */}
      {value && (
        <button
          type="button"
          onClick={() => onChange("")}
          className="absolute right-2.5 p-0.5 text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] rounded cursor-pointer"
          aria-label="Clear search"
        >
          <CloseIcon className="w-3.5 h-3.5" />
        </button>
      )}
    </div>
  );
}
