import "server-only";

import { type NextRequest, NextResponse } from "next/server";
import { applicationUrl } from "@/lib/auth/config";
import { deleteSession, SESSION_COOKIE } from "@/lib/auth/session";

export const runtime = "nodejs";

export async function GET(request: NextRequest): Promise<NextResponse> {
  const sessionId = request.cookies.get(SESSION_COOKIE)?.value;

  if (sessionId) {
    try {
      await deleteSession(sessionId);
    } catch {
      // Best effort — still clear the cookies and redirect
    }
  }

  const response = NextResponse.redirect(new URL("/signed-out", applicationUrl()));

  // Invalidate session cookie
  response.cookies.set(SESSION_COOKIE, "", {
    path: "/",
    maxAge: 0,
    expires: new Date(0),
    httpOnly: true,
    sameSite: "lax",
    secure: process.env.NODE_ENV === "production",
  });

  // Invalidate role cookie
  response.cookies.set("nd_role", "", {
    path: "/",
    maxAge: 0,
    expires: new Date(0),
    httpOnly: false,
    sameSite: "lax",
    secure: process.env.NODE_ENV === "production",
  });

  // Clear any transaction cookie
  response.cookies.set("nd_oidc_transaction", "", {
    path: "/auth/callback",
    maxAge: 0,
    expires: new Date(0),
  });

  return response;
}
