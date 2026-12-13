"use client";

import { useState, useRef } from "react";
import { EyeIcon, EyeOffIcon } from "./auth-icons";

interface PasswordInputProps {
  id: string;
  name: string;
  value: string;
  onChange: (value: string) => void;
  placeholder?: string;
  autoComplete?: string;
  disabled?: boolean;
  invalid?: boolean;
  describedBy?: string;
}

export function PasswordInput({
  id,
  name,
  value,
  onChange,
  placeholder = "Enter your password",
  autoComplete = "current-password",
  disabled = false,
  invalid = false,
  describedBy,
}: PasswordInputProps) {
  const [visible, setVisible] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  function toggleVisibility() {
    setVisible((v) => !v);
    // Restore focus and cursor position
    requestAnimationFrame(() => {
      if (inputRef.current) {
        const len = inputRef.current.value.length;
        inputRef.current.focus();
        inputRef.current.setSelectionRange(len, len);
      }
    });
  }

  return (
    <div className="auth-input-wrap">
      {/* Lock icon */}
      <svg
        className="auth-input-icon"
        fill="none"
        viewBox="0 0 24 24"
        stroke="currentColor"
        strokeWidth={1.75}
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
        style={{ width: 16, height: 16 }}
      >
        <rect x="5" y="10" width="14" height="10" rx="2" />
        <path d="M8 10V7a4 4 0 0 1 8 0v3" />
      </svg>

      <input
        ref={inputRef}
        id={id}
        name={name}
        type={visible ? "text" : "password"}
        className="auth-input-field"
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        autoComplete={autoComplete}
        disabled={disabled}
        aria-invalid={invalid || undefined}
        aria-describedby={describedBy}
        spellCheck={false}
        autoCapitalize="none"
        autoCorrect="off"
      />

      <button
        type="button"
        className="auth-pw-toggle"
        onClick={toggleVisibility}
        aria-label={visible ? "Hide password" : "Show password"}
        tabIndex={0}
        disabled={disabled}
      >
        {visible ? (
          <EyeOffIcon style={{ width: 17, height: 17 }} />
        ) : (
          <EyeIcon style={{ width: 17, height: 17 }} />
        )}
      </button>
    </div>
  );
}
