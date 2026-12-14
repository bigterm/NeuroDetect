import type { NextRequest } from "next/server";
import { getSession } from "@/lib/auth/session";

const FALLBACK_URL = "http://127.0.0.1:8090";
const safeSegment = /^[A-Za-z0-9-_]+$/;

interface RouteContext {
  params: Promise<{ path?: string[] }>;
}

async function proxy(request: NextRequest, context: RouteContext): Promise<Response> {
  const { path = [] } = await context.params;
  const correlationId = request.headers.get("X-Correlation-ID") ?? crypto.randomUUID();

  if (path.some((segment) => !safeSegment.test(segment))) {
    return Response.json(
      { code: "INVALID_PROXY_PATH", message: "The request path is invalid.", correlationId },
      { status: 400 },
    );
  }

  let authHeader: string | undefined;
  try {
    const session = await getSession();
    if (session) {
      authHeader = `Bearer ${session.accessToken}`;
    } else if (process.env.SECURITY_ENABLED !== "false") {
      return Response.json(
        { code: "UNAUTHENTICATED", message: "Sign in to continue.", correlationId },
        { status: 401 },
      );
    }
  } catch {
    if (process.env.SECURITY_ENABLED !== "false") {
      return Response.json(
        { code: "AUTH_SERVICE_UNAVAILABLE", message: "Authentication service unavailable.", correlationId },
        { status: 503 },
      );
    }
  }

  const baseUrl = (process.env.AI_MODEL_SERVICE_URL ?? FALLBACK_URL).replace(/\/$/, "");
  const suffix = path.length > 0 ? `/${path.map(encodeURIComponent).join("/")}` : "";
  const upstreamUrl = `${baseUrl}/api/v1/ai-models${suffix}${request.nextUrl.search}`;

  try {
    const body = request.method === "GET" ? undefined : await request.arrayBuffer();
    const contentType = request.headers.get("Content-Type");
    const upstream = await fetch(upstreamUrl, {
      method: request.method,
      body: body && body.byteLength > 0 ? body : undefined,
      cache: "no-store",
      headers: {
        Accept: request.headers.get("Accept") ?? "application/json",
        ...(contentType ? { "Content-Type": contentType } : {}),
        "X-Correlation-ID": correlationId,
        ...(authHeader ? { Authorization: authHeader } : {}),
      },
    });

    return new Response(upstream.body, {
      status: upstream.status,
      statusText: upstream.statusText,
      headers: {
        "Cache-Control": "no-store",
        "Content-Type": upstream.headers.get("Content-Type") ?? "application/json",
        "X-Correlation-ID": correlationId,
      },
    });
  } catch {
    return Response.json(
      { code: "AI_MODEL_SERVICE_UNAVAILABLE", message: "AI Model Service is currently unavailable.", correlationId },
      { status: 503 },
    );
  }
}

export const runtime = "nodejs";

export async function GET(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}

export async function POST(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}

export async function DELETE(request: NextRequest, context: RouteContext) {
  return proxy(request, context);
}
