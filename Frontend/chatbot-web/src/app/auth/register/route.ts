import { NextRequest, NextResponse } from "next/server";

export async function GET(request: NextRequest) {
  const target = new URL("/auth/login", request.url);
  target.searchParams.set("registration", "true");
  const returnTo = request.nextUrl.searchParams.get("returnTo");
  if (returnTo) target.searchParams.set("returnTo", returnTo);
  return NextResponse.redirect(target);
}
