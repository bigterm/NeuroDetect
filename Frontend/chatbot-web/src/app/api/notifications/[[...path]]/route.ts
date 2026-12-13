import type { NextRequest } from "next/server";
import { getSession } from "@/lib/auth/session";

const FALLBACK_NOTIFICATION_URL = "http://127.0.0.1:8088";
const UPSTREAM_TIMEOUT_MS = 15_000;
const safeSegment = /^[A-Za-z0-9-_]+$/;

interface RouteContext {
  params: Promise<{ path?: string[] }>;
}

function proxyError(request: NextRequest, status: number, code: string, message: string, correlationId: string) {
  return Response.json(
    { code, message, path: request.nextUrl.pathname, correlationId, timestamp: new Date().toISOString() },
    { status, headers: { "Cache-Control": "no-store", "X-Correlation-ID": correlationId } },
  );
}

async function proxy(request: NextRequest, context: RouteContext): Promise<Response> {
  const { path = [] } = await context.params;
  const correlationId = request.headers.get("X-Correlation-ID") ?? crypto.randomUUID();

  if (path.some((segment) => !safeSegment.test(segment)) || path[0] === "internal") {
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

  const baseUrl = (process.env.NOTIFICATION_SERVICE_URL ?? FALLBACK_NOTIFICATION_URL).replace(/\/$/, "");
  const suffix = path.length > 0 ? `/${path.map(encodeURIComponent).join("/")}` : "";
  const upstreamUrl = `${baseUrl}/api/v1/notifications${suffix}${request.nextUrl.search}`;
  const isStream = path[0] === "stream";

  const controller = new AbortController();
  const timeout = isStream ? null : setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);

  try {
    const body = request.method === "GET" || request.method === "HEAD" ? undefined : await request.arrayBuffer();
    const upstream = await fetch(upstreamUrl, {
      method: request.method,
      body: body && body.byteLength > 0 ? body : undefined,
      cache: "no-store",
      headers: {
        Accept: isStream ? "text/event-stream" : (request.headers.get("Accept") ?? "application/json"),
        ...(request.method !== "GET" && request.method !== "HEAD" ? { "Content-Type": request.headers.get("Content-Type") ?? "application/json" } : {}),
        "X-Correlation-ID": correlationId,
        ...(authHeader ? { Authorization: authHeader } : {}),
      },
      signal: isStream ? request.signal : controller.signal,
    });

    if (isStream && upstream.ok && upstream.body) {
      return new Response(upstream.body, {
        status: 200,
        headers: {
          "Content-Type": "text/event-stream; charset=utf-8",
          "Cache-Control": "no-cache, no-transform",
          Connection: "keep-alive",
          "X-Correlation-ID": correlationId,
        },
      });
    }

    const responseBody = await upstream.arrayBuffer();
    return new Response(responseBody, {
      status: upstream.status,
      headers: {
        "Content-Type": upstream.headers.get("Content-Type") ?? "application/json",
        "Cache-Control": "no-store",
        "X-Correlation-ID": correlationId,
      },
    });
  } catch {
    return proxyError(request, 503, "NOTIFICATION_SERVICE_UNAVAILABLE", "Notification service is temporarily unavailable.", correlationId);
  } finally {
    if (timeout) clearTimeout(timeout);
  }
}

export const GET = proxy;
export const POST = proxy;
export const PUT = proxy;
export const DELETE = proxy;
