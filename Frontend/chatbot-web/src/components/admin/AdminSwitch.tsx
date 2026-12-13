"use client";

import { useId } from "react";

interface AdminSwitchProps {
  checked: boolean;
  onChange: (checked: boolean) => void;
  label?: string;
  description?: string;
  disabled?: boolean;
  id?: string;
  className?: string;
}

export function AdminSwitch({
  checked,
  onChange,
  label,
  description,
  disabled = false,
  id: customId,
  className = "",
}: AdminSwitchProps) {
  const generatedId = useId();
  const id = customId || generatedId;

  const handleKeyDown = (e: React.KeyboardEvent<HTMLButtonElement>) => {
    if (disabled) return;
    if (e.key === " " || e.key === "Enter") {
      e.preventDefault();
      onChange(!checked);
    }
  };

  return (
    <div className={`admin-switch-container ${disabled ? "opacity-50 cursor-not-allowed" : ""} ${className}`}>
      <button
        type="button"
        role="switch"
        id={id}
        aria-checked={checked}
        aria-label={label}
        disabled={disabled}
        data-state={checked ? "checked" : "unchecked"}
        onClick={() => !disabled && onChange(!checked)}
        onKeyDown={handleKeyDown}
        className="admin-switch-track"
      >
        <span className="admin-switch-thumb" />
      </button>

      {(label || description) && (
        <div
          className="flex flex-col select-none cursor-pointer"
          onClick={() => !disabled && onChange(!checked)}
        >
          {label && (
            <label
              htmlFor={id}
              className="text-xs font-bold uppercase tracking-wider text-[var(--admin-text-primary)] cursor-pointer"
            >
              {label}
            </label>
          )}
          {description && (
            <span className="text-[11px] text-[var(--admin-text-muted)] mt-0.5">
              {description}
            </span>
          )}
        </div>
      )}
    </div>
  );
}
