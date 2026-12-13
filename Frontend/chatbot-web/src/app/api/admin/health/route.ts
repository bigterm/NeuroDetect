import { NextResponse } from "next/server";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

interface ServiceTarget {
  name: string;
  url: string;
  role: "core" | "ai" | "gateway";
}

const TARGETS: ServiceTarget[] = [
  { name: "identity-access-service", url: "http://127.0.0.1:8084/actuator/health", role: "core" },
  { name: "case-management-service", url: "http://127.0.0.1:8085/actuator/health", role: "core" },
  { name: "question-bank-service", url: "http://127.0.0.1:8081/actuator/health", role: "core" },
  { name: "assessment-service", url: "http://127.0.0.1:8082/actuator/health", role: "core" },
  { name: "clinical-review-service", url: "http://127.0.0.1:8087/actuator/health", role: "core" },
  { name: "report-service", url: "http://127.0.0.1:8086/actuator/health", role: "core" },
  { name: "conversation-service", url: "http://127.0.0.1:8083/actuator/health", role: "core" },
  { name: "speech-to-text-whisper", url: "http://127.0.0.1:8091/health", role: "ai" },
  { name: "text-to-speech-kokoro", url: "http://127.0.0.1:8092/health", role: "ai" },
];

export async function GET() {
  const results = await Promise.all(
    TARGETS.map(async (t) => {
      const start = Date.now();
      try {
        const controller = new AbortController();
        const timeout = setTimeout(() => controller.abort(), 2000);
        const res = await fetch(t.url, { signal: controller.signal, cache: "no-store" });
        clearTimeout(timeout);
        const latency = Date.now() - start;
        return {
          name: t.name,
          role: t.role,
          status: res.ok ? "UP" : "DOWN",
          statusCode: res.status,
          latencyMs: latency,
        };
      } catch {
        return {
          name: t.name,
          role: t.role,
          status: "UNREACHABLE",
          statusCode: 0,
          latencyMs: Date.now() - start,
        };
      }
    })
  );

  const coreServices = results.filter((r) => r.role === "core");
  const upCount = coreServices.filter((r) => r.status === "UP").length;

  let overallStatus: "OPERATIONAL" | "DEGRADED" | "CRITICAL";
  if (upCount === coreServices.length) {
    overallStatus = "OPERATIONAL";
  } else if (upCount >= 4) {
    overallStatus = "DEGRADED";
  } else {
    overallStatus = "CRITICAL";
  }

  return NextResponse.json(
    {
      status: overallStatus,
      servicesCount: results.length,
      onlineCount: results.filter((r) => r.status === "UP").length,
      services: results,
      checkedAt: new Date().toISOString(),
    },
    {
      headers: {
        "Cache-Control": "no-store",
      },
    }
  );
}
