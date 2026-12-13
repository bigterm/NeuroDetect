"use client";

import { useState, useEffect, useId } from "react";
import Link from "next/link";
import { PasswordInput } from "./PasswordInput";
import { MailIcon, AlertCircleIcon, KeycloakIcon } from "./auth-icons";

const ERROR_MESSAGES: Record<string, string> = {
  token_exchange_failed: "Authentication failed. Please check your credentials.",
  missing_transaction: "Session expired. Please try signing in again.",
  invalid_transaction: "Authentication transaction was invalid or expired. Please sign in again.",
  session_creation_failed: "Unable to establish session with Identity Service. Please verify service health.",
  state_mismatch: "Security validation check failed. Please try again.",
  callback_error: "Sign-in could not be completed. Please try again.",
  session_error: "Could not establish an active session. Please try again.",
  unauthorized: "Access restricted. Your account is not authorized for this platform.",
  default: "An unexpected authentication error occurred. Please try again.",
};

interface LoginFormProps {
  initialError?: string;
  returnTo?: string;
}

function validateEmail(email: string): string | null {
  if (!email.trim()) return "Email address is required.";
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return "Enter a valid email address.";
  return null;
}

export function LoginForm({ initialError, returnTo }: LoginFormProps) {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [emailError, setEmailError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(
    initialError ? (ERROR_MESSAGES[initialError] ?? ERROR_MESSAGES.default) : null
  );
  const [loading, setLoading] = useState(false);
  const [forgotNotice, setForgotNotice] = useState(false);

  const emailId = useId();
  const passwordId = useId();
  const emailErrId = `${emailId}-err`;
  const formErrId = "form-err";

  // Clear form error when user starts typing
  useEffect(() => {
    if (formError && (email || password)) {
      setFormError(null);
    }
  }, [email, password]); // eslint-disable-line react-hooks/exhaustive-deps

  function handleEmailBlur() {
    setEmailError(validateEmail(email));
  }

  function handleForgotPassword(e: React.MouseEvent) {
    e.preventDefault();
    setForgotNotice((prev) => !prev);
  }

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();

    const emailErr = validateEmail(email);
    if (emailErr) {
      setEmailError(emailErr);
      return;
    }
    if (!password) {
      setFormError("Password is required.");
      return;
    }

    setLoading(true);
    setFormError(null);

    try {
      const res = await fetch("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password, returnTo }),
      });

      const data = await res.json().catch(() => ({}));

      if (!res.ok) {
        setFormError(data.error || "Authentication failed. Please verify your credentials.");
        setLoading(false);
        return;
      }

      if (data.destination) {
        window.location.href = data.destination;
      } else {
        window.location.href = "/";
      }
    } catch {
      setFormError("Unable to reach authentication server. Please verify network access.");
      setLoading(false);
    }
  }

  // Construct Keycloak SSO URL preserving returnTo parameter
  const ssoUrl = returnTo
    ? `/auth/login?returnTo=${encodeURIComponent(returnTo)}`
    : "/auth/login";

  return (
    <>
      <form
        className="auth-form"
        onSubmit={handleSubmit}
        noValidate
        aria-label="Sign in to NeuroAI"
      >
        {formError && (
          <div
            id={formErrId}
            className="auth-form-alert"
            role="alert"
            aria-live="assertive"
          >
            <AlertCircleIcon className="auth-alert-icon" aria-hidden="true" />
            <span>{formError}</span>
          </div>
        )}

        {forgotNotice && (
          <div
            className="auth-form-alert"
            style={{
              backgroundColor: "var(--auth-toggle-bg)",
              borderColor: "var(--auth-card-border)",
              color: "var(--auth-text)",
            }}
            role="status"
          >
            <AlertCircleIcon className="auth-alert-icon" aria-hidden="true" />
            <span>
              Password resets are managed by your institution. Please contact your IT administrator.
            </span>
          </div>
        )}

        {/* Email field */}
        <div className="auth-field">
          <label className="auth-label" htmlFor={emailId}>
            EMAIL ADDRESS
          </label>
          <div className="auth-input-wrap">
            <MailIcon className="auth-input-icon" aria-hidden="true" />
            <input
              id={emailId}
              name="email"
              type="email"
              className="auth-input-field"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              onBlur={handleEmailBlur}
              placeholder="you@institution.com"
              autoComplete="email"
              disabled={loading}
              aria-invalid={emailError ? true : undefined}
              aria-describedby={emailError ? emailErrId : undefined}
              spellCheck={false}
              autoCapitalize="none"
              autoCorrect="off"
            />
          </div>
          {emailError && (
            <p id={emailErrId} className="auth-field-error" role="alert">
              {emailError}
            </p>
          )}
        </div>

        {/* Password field */}
        <div className="auth-field">
          <label className="auth-label" htmlFor={passwordId}>
            PASSWORD
          </label>
          <PasswordInput
            id={passwordId}
            name="password"
            value={password}
            onChange={setPassword}
            placeholder="Enter your password"
            disabled={loading}
            invalid={!!(formError && !emailError)}
            describedBy={formError && !emailError ? formErrId : undefined}
          />
          <div className="auth-forgot-wrap">
            <button
              type="button"
              onClick={handleForgotPassword}
              className="auth-forgot-link"
              aria-label="Forgot password help"
            >
              Forgot password?
            </button>
          </div>
        </div>

        {/* Primary Action Button */}
        <button
          type="submit"
          className="auth-btn"
          disabled={loading}
          aria-busy={loading}
        >
          {loading ? (
            <>
              <span className="auth-spinner" aria-hidden="true" />
              Signing in&hellip;
            </>
          ) : (
            "SIGN IN"
          )}
        </button>
      </form>

      {/* Divider */}
      <div className="auth-divider" role="separator" aria-label="or continue with">
        <span>or continue with</span>
      </div>

      {/* Institutional SSO (Keycloak) Action */}
      <Link
        href={ssoUrl}
        className="auth-sso-btn"
        aria-label="Sign in with Institutional SSO (Keycloak)"
      >
        <KeycloakIcon className="auth-sso-icon" aria-hidden="true" />
        <span>Institutional SSO (Keycloak)</span>
      </Link>

      {/* Card footer access notice */}
      <div className="auth-card-footer">
        <div className="auth-card-footer-alert">
          <span>Access is restricted to authorized personnel.</span>
          <span>Contact your administrator if you need access.</span>
        </div>
      </div>
    </>
  );
}
