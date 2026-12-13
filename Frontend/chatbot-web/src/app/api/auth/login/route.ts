import "server-only";

import { NextRequest, NextResponse } from "next/server";
import { applicationRoles, createSession, SESSION_COOKIE, decodeAccessToken } from "@/lib/auth/session";
import { webClientId } from "@/lib/auth/config";

export const runtime = "nodejs";

const ROLE_DEST: Record<string, string> = {
  ADMIN: "/admin/dashboard",
  DOCTOR: "/doctor/dashboard",
  PARENT: "/parent/dashboard",
};

export async function POST(request: NextRequest): Promise<NextResponse> {
  try {
    const body = await request.json();
    const { email, password, returnTo } = body;

    if (!email || typeof email !== "string" || !password || typeof password !== "string") {
      return NextResponse.json(
        { error: "Email address and password are required." },
        { status: 400 }
      );
    }

    const trimmedEmail = email.trim().toLowerCase();
    const tokenEndpoint =
      process.env.KEYCLOAK_TOKEN_ENDPOINT ||
      "http://127.0.0.1:8080/realms/neurodetect/protocol/openid-connect/token";

    const params = new URLSearchParams({
      grant_type: "password",
      client_id: webClientId,
      username: trimmedEmail,
      password: password,
      scope: "openid profile email",
    });

    const tokenRes = await fetch(tokenEndpoint, {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: params.toString(),
      cache: "no-store",
    });

    if (!tokenRes.ok) {
      const errData = await tokenRes.json().catch(() => ({}));
      const msg =
        errData.error_description || "Invalid email or password. Please try again.";
      return NextResponse.json({ error: msg }, { status: 401 });
    }

    const tokens = await tokenRes.json();
    const accessToken = tokens.access_token;
    const refreshToken = tokens.refresh_token;
    const idToken = tokens.id_token;
    const expiresIn = typeof tokens.expires_in === "number" ? tokens.expires_in : 300;

    let subject = "";
    try {
      const claims = decodeAccessToken(accessToken);
      subject = (claims.sub as string) || "";
    } catch {
      // Fallback
    }

    if (!subject && idToken) {
      try {
        const idClaims = decodeAccessToken(idToken);
        subject = (idClaims.sub as string) || "";
      } catch {
        // Fallback
      }
    }

    if (!subject) {
      return NextResponse.json(
        { error: "Could not resolve user identity." },
        { status: 500 }
      );
    }

    const now = Date.now();
    const accessTokenExpiresAt = new Date(now + expiresIn * 1000);
    const sessionExpiresAt = new Date(now + 12 * 60 * 60 * 1000);

    const created = await createSession({
      subject,
      accessToken,
      refreshToken,
      idToken,
      accessTokenExpiresAt,
      sessionExpiresAt,
    });

    const roles = applicationRoles(accessToken);
    const primaryRole = roles.includes("ADMIN")
      ? "ADMIN"
      : roles.includes("DOCTOR")
        ? "DOCTOR"
        : roles.includes("PARENT")
          ? "PARENT"
          : "";

    const destination =
      returnTo && returnTo.startsWith("/") && !returnTo.startsWith("//")
        ? returnTo
        : (ROLE_DEST[primaryRole] ?? "/admin/dashboard");

    const response = NextResponse.json({
      success: true,
      destination,
      role: primaryRole,
    });

    response.cookies.set(SESSION_COOKIE, created.sessionId, {
      httpOnly: true,
      secure: process.env.NODE_ENV === "production",
      sameSite: "lax",
      path: "/",
      maxAge: 12 * 60 * 60,
    });

    if (primaryRole) {
      response.cookies.set("nd_role", primaryRole, {
        httpOnly: false,
        secure: process.env.NODE_ENV === "production",
        sameSite: "lax",
        path: "/",
        maxAge: 12 * 60 * 60,
      });
    }

    return response;
  } catch (err: unknown) {
    console.error("Direct login error:", err);
    return NextResponse.json(
      { error: "Authentication service temporarily unavailable. Please try again." },
      { status: 500 }
    );
  }
}
