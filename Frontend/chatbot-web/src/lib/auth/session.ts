import "server-only";

import { cookies } from "next/headers";
import * as oidc from "openid-client";
import { identityServiceUrl, serviceOidcConfig, webOidcConfig } from "./config";

export const SESSION_COOKIE = "nd_session";

interface StoredSession {
  subject: string;
  accessToken: string;
  refreshToken?: string;
  idToken?: string;
  accessTokenExpiresAt: string;
  sessionExpiresAt: string;
}

interface ServiceToken {
  token: string;
  expiresAt: number;
}

interface SessionGlobals {
  __ndServiceToken?: ServiceToken;
  __ndInFlightRefreshes?: Map<string, Promise<(StoredSession & { sessionId: string }) | null>>;
}

const sessionGlobals = globalThis as unknown as SessionGlobals;
const inFlightRefreshes =
  sessionGlobals.__ndInFlightRefreshes ??
  (sessionGlobals.__ndInFlightRefreshes = new Map<string, Promise<(StoredSession & { sessionId: string }) | null>>());

async function getServiceToken() {
  const existing = sessionGlobals.__ndServiceToken;
  if (existing && existing.expiresAt > Date.now() + 30_000) return existing.token;
  const result = await oidc.clientCredentialsGrant(await serviceOidcConfig());
  sessionGlobals.__ndServiceToken = {
    token: result.access_token,
    expiresAt: Date.now() + Math.max(30, result.expires_in ?? 60) * 1000,
  };
  return sessionGlobals.__ndServiceToken.token;
}

async function vaultFetch(path: string, init?: RequestInit) {
  return fetch(`${identityServiceUrl()}/internal/v1/bff-sessions${path}`, {
    ...init,
    cache: "no-store",
    headers: {
      Authorization: `Bearer ${await getServiceToken()}`,
      "Content-Type": "application/json",
      ...init?.headers,
    },
  });
}

export async function createSession(input: {
  subject: string;
  accessToken: string;
  refreshToken?: string;
  idToken?: string;
  accessTokenExpiresAt: Date;
  sessionExpiresAt: Date;
}) {
  const response = await vaultFetch("", {
    method: "POST",
    body: JSON.stringify({
      ...input,
      accessTokenExpiresAt: input.accessTokenExpiresAt.toISOString(),
      sessionExpiresAt: input.sessionExpiresAt.toISOString(),
    }),
  });
  if (!response.ok) throw new Error(`Identity session vault rejected session creation (${response.status})`);
  return response.json() as Promise<{ sessionId: string; expiresAt: string }>;
}

export async function getSession(forceRefresh = false): Promise<(StoredSession & { sessionId: string }) | null> {
  const sessionId = (await cookies()).get(SESSION_COOKIE)?.value;
  if (!sessionId) return null;

  try {
    const response = await vaultFetch(`/${encodeURIComponent(sessionId)}`);
    if (response.status === 404 || response.status === 401 || response.status === 403) return null;
    if (!response.ok) throw new Error(`Identity session vault lookup failed (${response.status})`);
    let session = (await response.json()) as StoredSession;

    // Check overall session expiry
    if (session.sessionExpiresAt && new Date(session.sessionExpiresAt).getTime() <= Date.now()) {
      deleteSession(sessionId).catch(() => {});
      return null;
    }

    // Access token still valid (more than 30s remaining), unless forceRefresh requested
    if (!forceRefresh && new Date(session.accessTokenExpiresAt).getTime() > Date.now() + 30_000) {
      return { ...session, sessionId };
    }

    // No refresh token available to refresh expired access token
    if (!session.refreshToken) {
      deleteSession(sessionId).catch(() => {});
      return null;
    }

    // Deduplicate concurrent refreshes for the same session ID
    let refreshPromise = inFlightRefreshes.get(sessionId);
    if (!refreshPromise) {
      refreshPromise = (async () => {
        try {
          // Re-check vault in case another worker or request already refreshed this session
          const freshRes = await vaultFetch(`/${encodeURIComponent(sessionId)}`);
          if (freshRes.ok) {
            const freshSession = (await freshRes.json()) as StoredSession;
            if (new Date(freshSession.accessTokenExpiresAt).getTime() > Date.now() + 30_000) {
              return { ...freshSession, sessionId };
            }
            if (freshSession.refreshToken) {
              session = freshSession;
            }
          }

          const refreshed = await oidc.refreshTokenGrant(await webOidcConfig(), session.refreshToken!);
          const now = Date.now();
          const sessionExpiry = new Date(session.sessionExpiresAt);
          const updatedSession: StoredSession = {
            ...session,
            accessToken: refreshed.access_token,
            refreshToken: refreshed.refresh_token ?? session.refreshToken,
            idToken: refreshed.id_token ?? session.idToken,
            accessTokenExpiresAt: new Date(now + Math.max(30, refreshed.expires_in ?? 300) * 1000).toISOString(),
          };

          const update = await vaultFetch(`/${encodeURIComponent(sessionId)}`, {
            method: "PUT",
            body: JSON.stringify(updatedSession),
          });
          if (!update.ok) return null;

          return { ...updatedSession, sessionExpiresAt: sessionExpiry.toISOString(), sessionId };
        } catch (err: unknown) {
          // Distinguish between grant rejection (expired/invalid/revoked refresh token)
          // and true network / upstream infrastructure outage
          const isGrantRejection =
            (err && typeof err === "object" && ("error" in err || "status" in err)) ||
            (err instanceof Error &&
              /invalid_grant|invalid_token|revoked|expired|unauthorized|bad request|400|401/i.test(err.message));

          if (isGrantRejection) {
            // Re-check vault once in case a concurrent worker already rotated and saved a fresh token
            try {
              const retryVault = await vaultFetch(`/${encodeURIComponent(sessionId)}`);
              if (retryVault.ok) {
                const latest = (await retryVault.json()) as StoredSession;
                if (new Date(latest.accessTokenExpiresAt).getTime() > Date.now() + 30_000) {
                  return { ...latest, sessionId };
                }
              }
            } catch {
              // Fall through to cleanup
            }
            deleteSession(sessionId).catch(() => {});
            return null;
          }

          // True network or upstream identity error
          throw err;
        } finally {
          inFlightRefreshes.delete(sessionId);
        }
      })();

      inFlightRefreshes.set(sessionId, refreshPromise);
    }

    return await refreshPromise;
  } catch (err: unknown) {
    throw err;
  }
}

export async function deleteSession(sessionId: string) {
  try {
    await vaultFetch(`/${encodeURIComponent(sessionId)}`, { method: "DELETE" });
  } catch {
    // Gracefully handle deletion failures
  }
}

export function decodeAccessToken(token: string): Record<string, unknown> {
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Malformed access token");
  return JSON.parse(Buffer.from(parts[1], "base64url").toString("utf8")) as Record<string, unknown>;
}

export function applicationRoles(token: string): string[] {
  const claims = decodeAccessToken(token);
  const realm = claims.realm_access as { roles?: unknown } | undefined;
  return Array.isArray(realm?.roles)
    ? realm.roles.filter((role): role is string => typeof role === "string" && ["PARENT", "DOCTOR", "ADMIN"].includes(role))
    : [];
}
