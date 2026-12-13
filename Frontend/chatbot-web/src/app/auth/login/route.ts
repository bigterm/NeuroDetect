import { NextRequest, NextResponse } from "next/server";
import * as oidc from "openid-client";
import { applicationUrl, webClientId, webOidcConfig } from "@/lib/auth/config";
import { sealTransaction, TRANSACTION_COOKIE } from "@/lib/auth/transaction";

export const runtime = "nodejs";

export async function GET(request: NextRequest) {
  const config = await webOidcConfig();
  const verifier = oidc.randomPKCECodeVerifier();
  const challenge = await oidc.calculatePKCECodeChallenge(verifier);
  const state = oidc.randomState();
  const nonce = oidc.randomNonce();
  const returnTo = safeReturnTo(request.nextUrl.searchParams.get("returnTo"));
  const origin = request.nextUrl.origin || applicationUrl();
  const url = oidc.buildAuthorizationUrl(config, {
    client_id: webClientId,
    redirect_uri: `${origin}/auth/callback`,
    response_type: "code",
    scope: "openid profile email offline_access",
    code_challenge: challenge,
    code_challenge_method: "S256",
    state,
    nonce,
    ...(request.nextUrl.searchParams.get("registration") === "true" ? { kc_action: "register" } : {}),
  });
  const response = NextResponse.redirect(url);
  response.cookies.set(
    TRANSACTION_COOKIE,
    sealTransaction({ verifier, state, nonce, returnTo, expiresAt: Date.now() + 10 * 60_000 }),
    {
      httpOnly: true,
      secure: process.env.NODE_ENV === "production",
      sameSite: "lax",
      path: "/",
      maxAge: 600,
    }
  );
  return response;
}

function safeReturnTo(value: string | null) {
  return value?.startsWith("/") && !value.startsWith("//") ? value : "";
}
