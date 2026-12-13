import type { NextRequest } from "next/server";
import { getSession } from "@/lib/auth/session";

const FALLBACK_CASE_MANAGEMENT_URL = "http://localhost:8085";
const UPSTREAM_TIMEOUT_MS = 30_000;
const safeSegment = /^[A-Za-z0-9-_]+$/;

interface RouteContext {
  params: Promise<{ path?: string[] }>;
}

function proxyError(
  request: NextRequest,
  status: number,
  code: string,
  message: string,
  correlationId: string,
) {
  return Response.json(
    {
      code,
      message,
      path: request.nextUrl.pathname,
      correlationId,
      timestamp: new Date().toISOString(),
    },
    {
      status,
      headers: {
        "Cache-Control": "no-store",
        "X-Correlation-ID": correlationId,
      },
    },
  );
}

async function proxy(request: NextRequest, context: RouteContext): Promise<Response> {
  const { path = [] } = await context.params;
  const correlationId = request.headers.get("X-Correlation-ID") ?? crypto.randomUUID();

  if (path.some((segment) => !safeSegment.test(segment))) {
    return proxyError(request, 400, "INVALID_PROXY_PATH", "The request path is invalid.", correlationId);
  }

  let authHeader: string | undefined;
  try {
    const session = await getSession();
    if (session) {
      authHeader = `Bearer ${session.accessToken}`;
    } else if (process.env.SECURITY_ENABLED !== "false") {
      return proxyError(request, 401, "UNAUTHENTICATED", "Sign in to continue.", correlationId);
    }
  } catch {
    if (process.env.SECURITY_ENABLED !== "false") {
      return proxyError(request, 503, "AUTH_SERVICE_UNAVAILABLE", "Authentication service is unavailable.", correlationId);
    }
  }

  const baseUrl = (process.env.CASE_MANAGEMENT_SERVICE_URL ?? FALLBACK_CASE_MANAGEMENT_URL).replace(/\/$/, "");
  const suffix = path.length > 0 ? `/${path.map(encodeURIComponent).join("/")}` : "";
  const upstreamUrl = `${baseUrl}/api/v1/cases${suffix}${request.nextUrl.search}`;
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);

  try {
    const body = request.method === "GET" || request.method === "HEAD" ? undefined : await request.arrayBuffer();
    const buildHeaders = (token?: string) => ({
      Accept: request.headers.get("Accept") ?? "application/json",
      "Content-Type": request.headers.get("Content-Type") ?? "application/json",
      "X-Correlation-ID": correlationId,
      ...(token ? { Authorization: token } : {}),
    });

    let upstream = await fetch(upstreamUrl, {
      method: request.method,
      body: body && body.byteLength > 0 ? body : undefined,
      cache: "no-store",
      headers: buildHeaders(authHeader),
      signal: controller.signal,
    });

    // If upstream rejects with 401 on GET request and we had credentials, attempt single secure refresh and retry once
    if (upstream.status === 401 && authHeader && (request.method === "GET" || request.method === "HEAD")) {
      try {
        const refreshedSession = await getSession(true);
        if (refreshedSession) {
          authHeader = `Bearer ${refreshedSession.accessToken}`;
          upstream = await fetch(upstreamUrl, {
            method: request.method,
            body: undefined,
            cache: "no-store",
            headers: buildHeaders(authHeader),
            signal: controller.signal,
          });
        }
      } catch {
        // Refresh failed; proceed with original 401 response
      }
    }

    const responseHeaders = new Headers({
      "Cache-Control": "no-store",
      "Content-Type": upstream.headers.get("Content-Type") ?? "application/json",
      "X-Correlation-ID": upstream.headers.get("X-Correlation-ID") ?? correlationId,
    });

    return new Response(upstream.body, {
      status: upstream.status,
      statusText: upstream.statusText,
      headers: responseHeaders,
    });
  } catch (error) {
    const timedOut = error instanceof DOMException && error.name === "AbortError";
    return proxyError(
      request,
      timedOut ? 504 : 503,
      timedOut ? "CASE_SERVICE_TIMEOUT" : "CASE_SERVICE_UNAVAILABLE",
      timedOut ? "Case Management Service did not respond in time." : "Case Management Service is currently unavailable.",
      correlationId,
    );
  } finally {
    clearTimeout(timeout);
  }
}

export const runtime = "nodejs";

export async function GET(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}

export async function POST(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}

export async function PUT(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}

export async function PATCH(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}

export async function DELETE(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}
