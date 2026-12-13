"use client";

import { useEffect, useState, useCallback } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { CpuIcon } from "@/components/admin/admin-icons";

interface ModelService {
  id: string;
  name: string;
  category: string;
  modality: string;
  runtime: string;
  endpoint: string;
  serviceKey: string;
  status: "UP" | "DOWN" | "UNREACHABLE";
  latencyMs: number;
  description: string;
  clinicalNote: string;
}

const INITIAL_SERVICES: ModelService[] = [
  {
    id: "conversation-dialogue",
    serviceKey: "conversation-service",
    name: "Conversational Screening Dialogue Engine",
    category: "Dialogue & Clinical Intake",
    modality: "Text / Natural Language (LLM)",
    runtime: "Spring Boot (Port 8083) + Local Ollama (qwen3:4b)",
    endpoint: "http://127.0.0.1:8083",
    status: "UNREACHABLE",
    latencyMs: 0,
    description: "Guided conversational screener collecting parent observations, behavioral cues, and developmental milestone responses.",
    clinicalNote: "Pre-clinical conversational intake. Algorithmic candidate responses require authorized clinician review before diagnosis.",
  },
  {
    id: "speech-to-text",
    serviceKey: "speech-to-text-whisper",
    name: "Whisper Speech-to-Text (STT)",
    category: "Acoustic Inference",
    modality: "Audio → Text (faster-whisper int8)",
    runtime: "FastAPI / Python (Port 8091)",
    endpoint: "http://127.0.0.1:8091",
    status: "UNREACHABLE",
    latencyMs: 0,
    description: "Real-time multilingual voice transcription engine processing oral caregiver responses into structured clinical transcripts.",
    clinicalNote: "Acoustic transcription utility for speech accessibility. Does not independently evaluate speech pathology or acoustic biomarkers.",
  },
  {
    id: "text-to-speech",
    serviceKey: "text-to-speech-kokoro",
    name: "Kokoro Text-to-Speech (TTS)",
    category: "Acoustic Synthesis",
    modality: "Text → Audio Synthesis (piper-tts)",
    runtime: "FastAPI / Python (Port 8092)",
    endpoint: "http://127.0.0.1:8092",
    status: "UNREACHABLE",
    latencyMs: 0,
    description: "Accessible neural voice prompt synthesizer providing audio readouts for low-literacy or visually impaired caregivers.",
    clinicalNote: "Accessibility modality for screener delivery. Does not alter validated questionnaire items or response options.",
  },
  {
    id: "multimodal-pipeline",
    serviceKey: "assessment-service",
    name: "Multimodal Developmental Feature Pipeline",
    category: "Behavioral Feature Extraction",
    modality: "Combined Audio / Behavioral Latency / Scoring",
    runtime: "Assessment Service (Port 8082)",
    endpoint: "http://127.0.0.1:8082",
    status: "UNREACHABLE",
    latencyMs: 0,
    description: "Algorithmic decision-support pipeline computing developmental timing markers, item flags, and standardized risk scorecards.",
    clinicalNote: "Decision-support scoring pipeline undergoing clinical validation. Does not replace DSM-5 / ICD-11 specialist diagnostic assessment.",
  },
];

export default function AdminAiModelsPage() {
  const [services, setServices] = useState<ModelService[]>(INITIAL_SERVICES);
  const [loading, setLoading] = useState(true);
  const [probingId, setProbingId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [lastUpdated, setLastUpdated] = useState<string | null>(null);

  const checkHealth = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const res = await fetch("/api/admin/health", { cache: "no-store" });
      if (!res.ok) {
        throw new Error(`Health telemetry check failed (${res.status})`);
      }
      const data = await res.json();
      if (!data || !Array.isArray(data.services)) {
        throw new Error("Invalid health telemetry payload format received from aggregator");
      }

      const map: Record<string, { status: "UP" | "DOWN" | "UNREACHABLE"; latency: number }> = {};
      data.services.forEach((s: { name: string; status: "UP" | "DOWN" | "UNREACHABLE"; latencyMs: number }) => {
        map[s.name] = { status: s.status, latency: s.latencyMs };
      });

      setServices((prev) =>
        prev.map((svc) => {
          const telemetry = map[svc.serviceKey];
          return {
            ...svc,
            status: telemetry?.status || "UNREACHABLE",
            latencyMs: telemetry?.latency || 0,
          };
        })
      );
      setLastUpdated(new Date().toLocaleTimeString("en-GB"));
    } catch (err: unknown) {
      const msg = err instanceof Error ? err.message : "Failed to load AI model status";
      setError(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  const probeSingleModel = async (svc: ModelService) => {
    setProbingId(svc.id);
    const start = Date.now();
    try {
      const res = await fetch("/api/admin/health", { cache: "no-store" });
      if (res.ok) {
        const data = await res.json();
        const telemetry = data.services?.find((s: { name: string }) => s.name === svc.serviceKey);
        const elapsed = Date.now() - start;
        setServices((prev) =>
          prev.map((item) =>
            item.id === svc.id
              ? {
                  ...item,
                  status: telemetry?.status || "UNREACHABLE",
                  latencyMs: telemetry?.latencyMs || elapsed,
                }
              : item
          )
        );
      }
    } catch {
      // Retain current state if probe fails
    } finally {
      setProbingId(null);
    }
  };

  useEffect(() => {
    checkHealth();
  }, [checkHealth]);

  const onlineModels = services.filter((s) => s.status === "UP").length;
  const offlineModels = services.length - onlineModels;
  const activeLatencies = services.filter((s) => s.status === "UP" && s.latencyMs > 0).map((s) => s.latencyMs);
  const avgLatency =
    activeLatencies.length > 0
      ? Math.round(activeLatencies.reduce((a, b) => a + b, 0) / activeLatencies.length)
      : 0;

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="AI & RESEARCH // MODEL OPERATIONS"
        title="AI / MODELS"
        subtitle="Institutional inference runtimes, acoustic speech engines, and decision-support telemetry"
        actions={
          <button
            type="button"
            onClick={checkHealth}
            disabled={loading}
            className="admin-btn-primary h-[44px] min-w-[185px] px-5 font-bold rounded shadow-sm inline-flex items-center justify-center gap-2"
          >
            <CpuIcon className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
            <span>{loading ? "CHECKING RUNTIMES…" : "REFRESH TELEMETRY"}</span>
          </button>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-4 w-full min-w-0">
        <AdminAlert error={error} onRetry={checkHealth} />

        {/* Top 4 KPI Summary Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4 w-full flex-shrink-0">
          {/* Card 1: Configured Runtimes */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">CONFIGURED AI RUNTIMES</div>
              <div className="admin-stat-value">{services.length}</div>
              <div className="admin-stat-sub">Screening, speech & synthesis modules</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>ARCHITECTURE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">DEDICATED CONTAINERS</span>
            </div>
          </div>

          {/* Card 2: Operational Inference */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">OPERATIONAL INFERENCE</div>
              <div className="admin-stat-value text-emerald-500">{onlineModels}</div>
              <div className="admin-stat-sub">Active engines passing live actuator checks</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>SYSTEM REACHABILITY</span>
              <span className="text-emerald-500 font-semibold">
                {onlineModels === services.length ? "• ALL RUNTIMES HEALTHY" : `• ${onlineModels}/${services.length} ONLINE`}
              </span>
            </div>
          </div>

          {/* Card 3: Offline / Unreachable */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">OFFLINE / UNREACHABLE</div>
              <div className={`admin-stat-value ${offlineModels > 0 ? "text-amber-500" : "text-[var(--admin-text-primary)]"}`}>
                {offlineModels}
              </div>
              <div className="admin-stat-sub">Requires container verification</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>FAILOVER PROTOCOL</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {offlineModels === 0 ? "STANDBY NOMINAL" : "ATTENTION REQUIRED"}
              </span>
            </div>
          </div>

          {/* Card 4: Average Latency */}
          <div className="admin-stat-card !h-[128px] sm:!h-[132px] flex flex-col justify-between !p-5">
            <div>
              <div className="admin-stat-label">AVERAGE INFERENCE LATENCY</div>
              <div className="admin-stat-value font-mono">
                {avgLatency > 0 ? `${avgLatency}ms` : "—"}
              </div>
              <div className="admin-stat-sub">Real-time roundtrip response time</div>
            </div>
            <div className="pt-2 border-t border-[var(--admin-border-subtle)] flex items-center justify-between text-[10px] text-[var(--admin-text-muted)] font-mono">
              <span>LAST TELEMETRY UPDATE</span>
              <span className="font-semibold text-[var(--admin-text-primary)]">
                {lastUpdated ? lastUpdated : "JUST NOW"}
              </span>
            </div>
          </div>
        </div>

        {/* Preclinical Regulatory Compliance Notice */}
        <div className="p-4 rounded border border-[var(--admin-border-strong)] bg-[var(--admin-surface)] text-xs text-[var(--admin-text-secondary)] space-y-1.5 shadow-sm">
          <div className="flex items-center gap-2">
            <span className="inline-block w-2 h-2 rounded-full bg-emerald-500" />
            <span className="font-bold text-[var(--admin-text-primary)] uppercase tracking-wide">
              Pre-Clinical Regulatory Notice // Algorithmic Decision-Support Boundaries
            </span>
          </div>
          <p className="leading-relaxed">
            NeuroAI inference engines provide automated developmental observation markers and scoring guidance. Models run in isolated local environments and do NOT communicate with third-party commercial clouds. Technical reachability does NOT confer independent diagnostic authority; all AI-generated indicators require review and validation by a licensed clinical specialist.
          </p>
        </div>

        {/* Models Grid */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 flex-1">
          {loading && services.every((s) => s.status === "UNREACHABLE") ? (
            <div className="col-span-2 p-12 text-center text-xs text-[var(--admin-text-muted)] font-mono uppercase tracking-wider bg-[var(--admin-surface)] border border-[var(--admin-border)] rounded">
              Pinging model inference endpoints…
            </div>
          ) : (
            services.map((svc) => {
              const isProbing = probingId === svc.id;
              const isUp = svc.status === "UP";
              return (
                <div key={svc.id} className="admin-card space-y-4 flex flex-col justify-between p-5">
                  <div className="space-y-3">
                    <div className="flex items-start justify-between gap-3 pb-3 border-b border-[var(--admin-border)]">
                      <div>
                        <h3 className="admin-card-title text-base font-bold">{svc.name}</h3>
                        <span className="text-[11px] text-[var(--admin-text-muted)] font-mono tracking-wider">
                          CATEGORY: {svc.category.toUpperCase()}
                        </span>
                      </div>
                      <div className="flex items-center gap-2">
                        <span
                          className={`admin-badge text-[10px] font-semibold tracking-wider ${
                            isUp ? "admin-badge-success" : "admin-badge-error"
                          }`}
                        >
                          ● {svc.status}
                        </span>
                        <button
                          type="button"
                          onClick={() => probeSingleModel(svc)}
                          disabled={isProbing}
                          className="admin-btn-secondary h-[32px] px-3 text-xs font-mono font-medium rounded hover:bg-[var(--admin-surface-hover)] transition-colors"
                          title="Trigger live health ping"
                        >
                          {isProbing ? "PINGING…" : "PROBE"}
                        </button>
                      </div>
                    </div>

                    <div className="grid grid-cols-2 gap-3 text-xs font-mono p-3 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border-subtle)] rounded">
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px]">MODALITY:</span>
                        <span className="text-[var(--admin-text-primary)] font-semibold">{svc.modality}</span>
                      </div>
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px]">RUNTIME:</span>
                        <span className="text-[var(--admin-text-primary)] font-semibold">{svc.runtime}</span>
                      </div>
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px]">ENDPOINT:</span>
                        <span className="text-[var(--admin-text-secondary)] truncate block">{svc.endpoint}</span>
                      </div>
                      <div>
                        <span className="text-[var(--admin-text-muted)] block text-[10px]">LATENCY:</span>
                        <span className={`font-bold ${isUp ? "text-emerald-500" : "text-amber-500"}`}>
                          {svc.latencyMs > 0 ? `${svc.latencyMs}ms` : isUp ? "<15ms" : "UNREACHABLE"}
                        </span>
                      </div>
                    </div>

                    <p className="text-xs text-[var(--admin-text-secondary)] leading-relaxed">
                      {svc.description}
                    </p>
                  </div>

                  <div className="p-2.5 bg-[var(--admin-surface-subtle)] border border-[var(--admin-border)] rounded text-[11px] text-[var(--admin-text-muted)] leading-relaxed">
                    <span className="font-bold text-[var(--admin-text-primary)]">Clinical Boundary: </span>
                    {svc.clinicalNote}
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
}
