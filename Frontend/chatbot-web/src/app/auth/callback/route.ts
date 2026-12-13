import "server-only";

import { type NextRequest, NextResponse } from "next/server";
import * as oidc from "openid-client";
import { applicationUrl, webClientId, webOidcConfig } from "@/lib/auth/config";
import { openTransaction, TRANSACTION_COOKIE } from "@/lib/auth/transaction";
import { applicationRoles, createSession, SESSION_COOKIE } from "@/lib/auth/session";

export const runtime = "nodejs";

export async function GET(request: NextRequest): Promise<NextResponse> {
  const transactionCookie = request.cookies.get(TRANSACTION_COOKIE)?.value;
  if (!transactionCookie) {
    return redirectToLogin(request, "missing_transaction");
  }

  let transaction: ReturnType<typeof openTransaction>;
  try {
    transaction = openTransaction(transactionCookie);
  } catch (err) {
    console.error("[AUTH_CALLBACK] Invalid transaction cookie:", err);
    return redirectToLogin(request, "invalid_transaction");
  }

  const config = await webOidcConfig();

  let tokens: oidc.TokenEndpointResponse;
  try {
    // authorizationCodeGrant requires URL | Request, not a string
    const currentUrl = new URL(request.url);
    tokens = await oidc.authorizationCodeGrant(config, currentUrl, {
      pkceCodeVerifier: transaction.verifier,
      expectedNonce: transaction.nonce,
      expectedState: transaction.state,
    });
  } catch (err) {
    console.error("[AUTH_CALLBACK] authorizationCodeGrant failed:", err);
    return redirectToLogin(request, "token_exchange_failed");
  }

  const accessToken = tokens.access_token;
  const refreshToken = tokens.refresh_token;
  const idToken = tokens.id_token;
  const expiresIn = typeof tokens.expires_in === "number" ? tokens.expires_in : 300;

  const now = Date.now();
  const accessTokenExpiresAt = new Date(now + expiresIn * 1000);
  const sessionExpiresAt = new Date(now + 12 * 60 * 60 * 1000); // 12 hours

  // Extract subject from ID token claims via the helper method on the response
  let subject: string;
  try {
    // openid-client v6: claims() is a method on the response helpers
    const helpers = tokens as unknown as { claims(): { sub: string } | undefined };
    const idClaims = helpers.claims?.();
    subject = idClaims?.sub ?? "";
    if (!subject) throw new Error("No sub claim in ID token");
  } catch {
    return redirectToLogin(request, "invalid_id_token");
  }

  let created: { sessionId: string; expiresAt: string };
  try {
    created = await createSession({
      subject,
      accessToken,
      refreshToken,
      idToken,
      accessTokenExpiresAt,
      sessionExpiresAt,
    });
  } catch (err) {
    console.error("[AUTH_CALLBACK] createSession failed with identity vault:", err);
    return redirectToLogin(request, "session_creation_failed");
  }

  const roles = applicationRoles(accessToken);
  const primaryRole = roles.includes("ADMIN")
    ? "ADMIN"
    : roles.includes("DOCTOR")
      ? "DOCTOR"
      : roles.includes("PARENT")
        ? "PARENT"
        : "";
  const destination = roleDestination(roles, transaction.returnTo);
  const origin = request.nextUrl.origin || applicationUrl();

  const response = NextResponse.redirect(new URL(destination, origin));
  response.cookies.set(SESSION_COOKIE, created.sessionId, {
    httpOnly: true,
    secure: process.env.NODE_ENV === "production",
    sameSite: "lax",
    path: "/",
    maxAge: 12 * 60 * 60,
  });
  // nd_role is a non-sensitive hint used by edge middleware for coarse path guarding.
  // The real authorization check happens server-side in each route handler.
  if (primaryRole) {
    response.cookies.set("nd_role", primaryRole, {
      httpOnly: false,
      secure: process.env.NODE_ENV === "production",
      sameSite: "lax",
      path: "/",
      maxAge: 12 * 60 * 60,
    });
  }
  response.cookies.set(TRANSACTION_COOKIE, "", { path: "/", maxAge: 0 });
  return response;
}

function roleDestination(roles: string[], returnTo: string): string {
  if (roles.includes("ADMIN")) return "/admin/dashboard";
  if (roles.includes("DOCTOR")) return "/doctor/dashboard";
  if (roles.includes("PARENT")) return returnTo || "/parent/dashboard";
  return returnTo || "/";
}

function redirectToLogin(request: NextRequest, reason: string): NextResponse {
  const origin = request.nextUrl.origin || applicationUrl();
  const url = new URL("/login", origin);
  url.searchParams.set("error", reason);
  const response = NextResponse.redirect(url);
  response.cookies.set(TRANSACTION_COOKIE, "", { path: "/", maxAge: 0 });
  return response;
}
