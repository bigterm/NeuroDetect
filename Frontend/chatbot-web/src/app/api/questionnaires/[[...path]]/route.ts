import type { NextRequest } from "next/server";
import { getSession } from "@/lib/auth/session";

const FALLBACK_QUESTION_BANK_URL = "http://localhost:8081";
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

  const baseUrl = (process.env.QUESTION_BANK_SERVICE_URL ?? FALLBACK_QUESTION_BANK_URL).replace(/\/$/, "");
  let upstreamPath = "/api/v1/questionnaires";
  if (path.length > 0) {
    if (path[0] === "admin") {
      upstreamPath = `/api/v1/${path.map(encodeURIComponent).join("/")}`;
    } else {
      upstreamPath = `/api/v1/questionnaires/${path.map(encodeURIComponent).join("/")}`;
    }
  }

  const upstreamUrl = `${baseUrl}${upstreamPath}${request.nextUrl.search}`;
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), UPSTREAM_TIMEOUT_MS);

  try {
    const body = request.method === "GET" || request.method === "HEAD" ? undefined : await request.arrayBuffer();
    const upstream = await fetch(upstreamUrl, {
      method: request.method,
      body: body && body.byteLength > 0 ? body : undefined,
      cache: "no-store",
      headers: {
        Accept: request.headers.get("Accept") ?? "application/json",
        "Content-Type": request.headers.get("Content-Type") ?? "application/json",
        "X-Correlation-ID": correlationId,
        "X-NeuroDetect-Service-Key": process.env.QUESTION_BANK_SERVICE_KEY ?? "question-bank-internal-secret-2026",
        ...(authHeader ? { Authorization: authHeader } : {}),
      },
      signal: controller.signal,
    });

    const responseHeaders = new Headers();
    if (upstream.headers.get("Content-Type")) {
      responseHeaders.set("Content-Type", upstream.headers.get("Content-Type")!);
    }
    responseHeaders.set("Cache-Control", upstream.headers.get("Cache-Control") ?? "private, no-store, max-age=0");
    responseHeaders.set("X-Correlation-ID", upstream.headers.get("X-Correlation-ID") ?? correlationId);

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
      timedOut ? "QUESTION_BANK_SERVICE_TIMEOUT" : "QUESTION_BANK_SERVICE_UNAVAILABLE",
      timedOut ? "Question Bank Service did not respond in time." : "Question Bank Service is currently unavailable.",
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

export async function DELETE(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}
