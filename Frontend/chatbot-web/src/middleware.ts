import { type NextRequest, NextResponse } from "next/server";

export const config = {
  matcher: ["/parent/:path*", "/doctor/:path*", "/admin/:path*", "/chat/:path*", "/login"],
};

const ROLE_FOR_PREFIX: Record<string, string> = {
  "/parent": "PARENT",
  "/doctor": "DOCTOR",
  "/admin": "ADMIN",
};

const ROLE_DEST: Record<string, string> = {
  PARENT: "/parent/dashboard",
  DOCTOR: "/doctor/dashboard",
  ADMIN: "/admin/dashboard",
};

export default function middleware(request: NextRequest): NextResponse {
  const sessionId = request.cookies.get("nd_session")?.value;
  const roleClaim = request.cookies.get("nd_role")?.value ?? "";
  const pathname = request.nextUrl.pathname;

  // If authenticated user hits /login → send to their dashboard (unless explicitly re-authenticating)
  if (pathname === "/login") {
    const forceLogin =
      request.nextUrl.searchParams.has("expired") ||
      request.nextUrl.searchParams.has("returnTo");
    if (sessionId && !forceLogin) {
      const dest = ROLE_DEST[roleClaim] ?? "/admin/dashboard";
      return NextResponse.redirect(new URL(dest, request.url));
    }
    return NextResponse.next();
  }

  // Protected routes — require session
  if (!sessionId) {
    const returnTo = encodeURIComponent(pathname + request.nextUrl.search);
    return NextResponse.redirect(new URL(`/login?returnTo=${returnTo}`, request.url));
  }

  // Role check: coarse path-prefix guard using nd_role hint cookie.
  // Real enforcement is in route handlers (getSession + applicationRoles).
  for (const [prefix, required] of Object.entries(ROLE_FOR_PREFIX)) {
    if (pathname.startsWith(prefix)) {
      if (roleClaim !== required) {
        return NextResponse.redirect(new URL("/unauthorized", request.url));
      }
      break;
    }
  }

  return NextResponse.next();
}
