"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { CpuIcon } from "@/components/admin/admin-icons";
import { aiModelApi, type AiModelOverview } from "@/lib/api/ai-model-client";

export default function AdminAiModelsPage() {
  const [overview, setOverview] = useState<AiModelOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  // Upload JSONL state
  const [uploadFile, setUploadFile] = useState<File | null>(null);
  const [datasetName, setDatasetName] = useState("");
  const [consentChecked, setConsentChecked] = useState(true);
  const [uploading, setUploading] = useState(false);

  // Fine-tuning job state
  const [candidateTag, setCandidateTag] = useState("neurodetect-qwen:v2");
  const [trainingMode, setTrainingMode] = useState<"SFT" | "DPO" | "SFT_PLUS_DPO">("SFT_PLUS_DPO");
  const [selectedDatasetIds, setSelectedDatasetIds] = useState<string[]>([]);
  const [training, setTraining] = useState(false);
  const [busyAction, setBusyAction] = useState<string | null>(null);

  const loadOverview = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const data = await aiModelApi.getOverview();
      setOverview(data);
      if (data.datasets.length > 0 && selectedDatasetIds.length === 0) {
        setSelectedDatasetIds(data.datasets.map((d) => d.id));
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to load AI Model Operations");
    } finally {
      setLoading(false);
    }
  }, [selectedDatasetIds.length]);

  useEffect(() => {
    void loadOverview();
  }, [loadOverview]);

  async function handleUpload(e: React.FormEvent) {
    e.preventDefault();
    if (!uploadFile) {
      setError("Select a .jsonl dataset file to upload.");
      return;
    }
    setUploading(true);
    setError(null);
    setNotice(null);
    try {
      const created = await aiModelApi.uploadDataset(uploadFile, datasetName, consentChecked);
      setNotice(`Dataset "${created.name}" validated (${created.validRecordCount}/${created.recordCount} ${created.format} records, PII scrubbed).`);
      setUploadFile(null);
      setDatasetName("");
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Dataset upload failed");
    } finally {
      setUploading(false);
    }
  }

  async function handleExportOverrides(format: "SFT_JSONL" | "DPO_JSONL") {
    setBusyAction(`export-${format}`);
    setError(null);
    setNotice(null);
    try {
      const created = await aiModelApi.exportDoctorOverrides(format);
      setNotice(`Exported ${created.validRecordCount} consent-verified doctor cases into "${created.name}" (${created.format}).`);
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to export doctor overrides");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleStartTraining(e: React.FormEvent) {
    e.preventDefault();
    if (!candidateTag.trim()) {
      setError("Enter a candidate Qwen model tag (e.g., neurodetect-qwen:v2).");
      return;
    }
    setTraining(true);
    setError(null);
    setNotice(null);
    try {
      const job = await aiModelApi.startTraining({
        candidateModelTag: candidateTag.trim(),
        trainingMode,
        datasetIds: selectedDatasetIds,
      });
      setNotice(
        `Fine-tuning job ${job.status} for "${job.candidateModelTag}" while LIVE model "${job.liveModelTagDuringRun}" continued serving uninterrupted.`,
      );
      setCandidateTag(`neurodetect-qwen:v${(overview?.versions.length ?? 1) + 2}`);
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Training job failed");
    } finally {
      setTraining(false);
    }
  }

  async function handlePromote(versionId: string, tag: string) {
    setBusyAction(`promote-${versionId}`);
    setError(null);
    setNotice(null);
    try {
      await aiModelApi.promoteVersion(versionId);
      setNotice(`Model "${tag}" promoted to LIVE serving with zero downtime.`);
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Promotion failed");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleShadow(versionId: string, tag: string) {
    setBusyAction(`shadow-${versionId}`);
    setError(null);
    setNotice(null);
    try {
      await aiModelApi.enableShadow(versionId);
      setNotice(`Model "${tag}" enabled in silent SHADOW A/B evaluation alongside LIVE.`);
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to enable shadow mode");
    } finally {
      setBusyAction(null);
    }
  }

  function toggleDatasetSelection(id: string) {
    setSelectedDatasetIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    );
  }

  return (
    <div className="flex-1 flex flex-col min-h-0">
      <AdminHeader
        eyebrow="AI & RESEARCH // ZERO-DOWNTIME FINE-TUNING"
        title="AI / MODELS & QWEN TRAINING"
        subtitle="Manage live Qwen serving, ingest doctor before/after overrides, upload JSONL data, benchmark candidates, and promote safely"
        actions={
          <button
            type="button"
            onClick={() => void loadOverview()}
            disabled={loading}
            className="admin-btn-primary h-[40px] px-4 text-xs font-bold uppercase rounded inline-flex items-center gap-2"
          >
            <CpuIcon className={`w-4 h-4 ${loading ? "animate-spin" : ""}`} />
            <span>{loading ? "REFRESHING…" : "REFRESH"}</span>
          </button>
        }
      />

      <div className="flex-1 flex flex-col p-3 sm:p-4 md:p-5 space-y-5 w-full min-w-0">
        <AdminAlert error={error} onRetry={() => void loadOverview()} />

        {notice && (
          <div className="rounded-[4px] border border-emerald-500/40 bg-emerald-500/10 px-4 py-3 text-xs font-medium text-[var(--admin-text-primary)] flex items-center justify-between gap-3">
            <span>{notice}</span>
            <button type="button" className="text-[11px] font-mono uppercase underline" onClick={() => setNotice(null)}>
              Dismiss
            </button>
          </div>
        )}

        {/* KPI Cards */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 sm:gap-4">
          <div className="admin-stat-card !p-4 flex flex-col justify-between">
            <div className="admin-stat-label">LIVE SERVING MODEL</div>
            <div className="text-lg font-extrabold font-mono text-[var(--admin-text-primary)] mt-1">
              {overview?.liveModel?.modelTag ?? "qwen3:4b"}
            </div>
            <div className="text-[11px] text-emerald-600 font-mono mt-1">
              • SERVING LIVE (ZERO-DOWNTIME)
            </div>
          </div>

          <div className="admin-stat-card !p-4 flex flex-col justify-between">
            <div className="admin-stat-label">DOCTOR AGREEMENT RATE</div>
            <div className="admin-stat-value">
              {overview ? `${Math.round(overview.doctorAgreementRate * 100)}%` : "—"}
            </div>
            <div className="admin-stat-sub">
              {overview?.doctorOverrideCount ?? 0} overrides / {overview?.totalDoctorFeedbackCases ?? 0} verified cases
            </div>
          </div>

          <div className="admin-stat-card !p-4 flex flex-col justify-between">
            <div className="admin-stat-label">TRAINING DATASETS</div>
            <div className="admin-stat-value">{overview?.totalDatasets ?? 0}</div>
            <div className="admin-stat-sub">
              {overview?.totalTrainingRecords ?? 0} PII-scrubbed valid JSONL rows
            </div>
          </div>

          <div className="admin-stat-card !p-4 flex flex-col justify-between">
            <div className="admin-stat-label">PENDING DOCTOR CASES</div>
            <div className="admin-stat-value">{overview?.pendingConsentVerifiedCases ?? 0}</div>
            <div className="admin-stat-sub">Consent-verified & ready for JSONL export</div>
          </div>
        </div>

        {/* Upload JSONL & Trigger Fine-Tuning Grid */}
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          {/* Upload JSONL Dataset */}
          <form onSubmit={handleUpload} className="admin-card space-y-3">
            <div className="border-b border-[var(--admin-border)] pb-2">
              <h2 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                1. UPLOAD JSONL TRAINING DATASET
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Supports SFT (prompt/completion or chat messages) and DPO (prompt/chosen/rejected). Automatic PII redaction runs on upload.
              </p>
            </div>
            <div>
              <label className="block text-[11px] font-mono uppercase text-[var(--admin-text-muted)] mb-1">
                Dataset Name (Optional)
              </label>
              <input
                type="text"
                value={datasetName}
                onChange={(e) => setDatasetName(e.target.value)}
                placeholder="e.g., casst-trilingual-sft-batch-1"
                className="admin-input w-full text-xs"
              />
            </div>
            <div>
              <label className="block text-[11px] font-mono uppercase text-[var(--admin-text-muted)] mb-1">
                JSONL File (.jsonl)
              </label>
              <input
                type="file"
                accept=".jsonl,.json,.txt"
                onChange={(e) => setUploadFile(e.target.files?.[0] ?? null)}
                className="block w-full text-xs text-[var(--admin-text-secondary)] file:mr-3 file:py-1.5 file:px-3 file:rounded-[4px] file:border file:border-[var(--admin-border)] file:text-xs file:font-bold file:bg-[var(--admin-surface-subtle)]"
              />
            </div>
            <label className="flex items-center gap-2 text-xs text-[var(--admin-text-secondary)] cursor-pointer">
              <input
                type="checkbox"
                checked={consentChecked}
                onChange={(e) => setConsentChecked(e.target.checked)}
              />
              <span>Confirm records are de-identified and authorized for clinical model improvement (DPDP consent gate)</span>
            </label>
            <button
              type="submit"
              disabled={uploading || !uploadFile}
              className="admin-btn-primary h-[38px] px-4 text-xs font-bold uppercase rounded-[4px] disabled:opacity-50"
            >
              {uploading ? "VALIDATING & SCRUBBING…" : "UPLOAD & VALIDATE JSONL"}
            </button>
          </form>

          {/* Start Zero-Downtime Qwen Fine-Tuning */}
          <form onSubmit={handleStartTraining} className="admin-card space-y-3">
            <div className="border-b border-[var(--admin-border)] pb-2">
              <h2 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                2. START ZERO-DOWNTIME QWEN FINE-TUNING
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)] mt-0.5">
                Live model ({overview?.liveModel?.modelTag ?? "qwen3:4b"}) continues answering caregivers uninterrupted while the new candidate trains and benchmarks.
              </p>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="block text-[11px] font-mono uppercase text-[var(--admin-text-muted)] mb-1">
                  Candidate Model Tag
                </label>
                <input
                  type="text"
                  value={candidateTag}
                  onChange={(e) => setCandidateTag(e.target.value)}
                  className="admin-input w-full text-xs font-mono"
                />
              </div>
              <div>
                <label className="block text-[11px] font-mono uppercase text-[var(--admin-text-muted)] mb-1">
                  Training Mode
                </label>
                <select
                  value={trainingMode}
                  onChange={(e) => setTrainingMode(e.target.value as "SFT" | "DPO" | "SFT_PLUS_DPO")}
                  className="admin-input w-full text-xs"
                >
                  <option value="SFT_PLUS_DPO">SFT + DPO (Recommended)</option>
                  <option value="SFT">SFT Only</option>
                  <option value="DPO">DPO Preference Tuning (Overrides)</option>
                </select>
              </div>
            </div>
            <div>
              <div className="text-[11px] font-mono uppercase text-[var(--admin-text-muted)] mb-1.5">
                Select Validated Datasets ({selectedDatasetIds.length} selected)
              </div>
              <div className="max-h-28 overflow-y-auto space-y-1 border border-[var(--admin-border)] rounded-[4px] p-2 bg-[var(--admin-surface-subtle)]">
                {overview && overview.datasets.length > 0 ? (
                  overview.datasets.map((ds) => (
                    <label key={ds.id} className="flex items-center justify-between gap-2 text-xs cursor-pointer">
                      <span className="flex items-center gap-2 truncate">
                        <input
                          type="checkbox"
                          checked={selectedDatasetIds.includes(ds.id)}
                          onChange={() => toggleDatasetSelection(ds.id)}
                        />
                        <span className="font-medium text-[var(--admin-text-primary)] truncate">{ds.name}</span>
                      </span>
                      <span className="font-mono text-[10px] text-[var(--admin-text-muted)] shrink-0">
                        {ds.format} • {ds.validRecordCount} rows
                      </span>
                    </label>
                  ))
                ) : (
                  <p className="text-xs text-[var(--admin-text-muted)]">Upload a JSONL file or export doctor overrides first.</p>
                )}
              </div>
            </div>
            <button
              type="submit"
              disabled={training || !overview || overview.datasets.length === 0}
              className="admin-btn-primary h-[38px] px-5 text-xs font-bold uppercase rounded-[4px] disabled:opacity-50"
            >
              {training ? "TRAINING & BENCHMARKING…" : "START FINE-TUNING JOB"}
            </button>
          </form>
        </div>

        {/* Model Versions & Safety Gate Table */}
        <div className="admin-card space-y-3">
          <div className="border-b border-[var(--admin-border)] pb-2 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                MODEL REGISTRY &amp; SAFETY BENCHMARK GATE
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)]">
                Compare Accuracy, ASD+ADHD Comorbidity F1, and EN/HI/Hinglish Parity before promoting to live caregivers.
              </p>
            </div>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="border-b border-[var(--admin-border)] text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                  <th className="py-2 pr-3">Model Tag</th>
                  <th className="py-2 px-3">Role</th>
                  <th className="py-2 px-3">Accuracy</th>
                  <th className="py-2 px-3">ASD+ADHD F1</th>
                  <th className="py-2 px-3">Hindi Parity</th>
                  <th className="py-2 px-3">Safety Gate</th>
                  <th className="py-2 px-3">Samples</th>
                  <th className="py-2 pl-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                {overview?.versions.map((v) => (
                  <tr key={v.id}>
                    <td className="py-2.5 pr-3 font-mono font-bold text-[var(--admin-text-primary)]">{v.modelTag}</td>
                    <td className="py-2.5 px-3">
                      <span className={`px-2 py-0.5 rounded-[4px] font-mono text-[10px] font-bold uppercase border ${
                        v.role === "LIVE"
                          ? "border-emerald-500/40 bg-emerald-500/10 text-emerald-600"
                          : v.role === "SHADOW"
                          ? "border-amber-500/40 bg-amber-500/10 text-amber-600"
                          : "border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[var(--admin-text-secondary)]"
                      }`}>
                        {v.role}
                      </span>
                    </td>
                    <td className="py-2.5 px-3 font-mono">{v.accuracyScore != null ? `${Math.round(v.accuracyScore * 1000) / 10}%` : "—"}</td>
                    <td className="py-2.5 px-3 font-mono">{v.asdAdhdF1 != null ? `${Math.round(v.asdAdhdF1 * 1000) / 10}%` : "—"}</td>
                    <td className="py-2.5 px-3 font-mono">{v.hindiParityScore != null ? `${Math.round(v.hindiParityScore * 1000) / 10}%` : "—"}</td>
                    <td className="py-2.5 px-3 font-mono">
                      {v.safetyGatePassed ? (
                        <span className="text-emerald-600 font-bold">PASS</span>
                      ) : (
                        <span className="text-red-500 font-bold">BLOCKED</span>
                      )}
                    </td>
                    <td className="py-2.5 px-3 font-mono">{v.trainingSamplesCount}</td>
                    <td className="py-2.5 pl-3 text-right space-x-2">
                      {v.role !== "LIVE" && v.safetyGatePassed && (
                        <>
                          <button
                            type="button"
                            disabled={busyAction !== null}
                            onClick={() => void handleShadow(v.id, v.modelTag)}
                            className="admin-btn-secondary h-[28px] px-2.5 text-[10px] font-bold uppercase rounded-[4px]"
                          >
                            Shadow
                          </button>
                          <button
                            type="button"
                            disabled={busyAction !== null}
                            onClick={() => void handlePromote(v.id, v.modelTag)}
                            className="admin-btn-primary h-[28px] px-2.5 text-[10px] font-bold uppercase rounded-[4px]"
                          >
                            Promote Live
                          </button>
                        </>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        {/* Doctor Before/After Override Feedback Queue */}
        <div className="admin-card space-y-3">
          <div className="border-b border-[var(--admin-border)] pb-2 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                DOCTOR VERIFICATION &amp; OVERRIDE QUEUE (BEFORE / AFTER PDFs)
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)]">
                De-identified clinician reviews with Before-Override &amp; After-Override PDF references. Only consent-verified cases export to JSONL.
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                disabled={busyAction !== null || !overview || overview.pendingConsentVerifiedCases === 0}
                onClick={() => void handleExportOverrides("SFT_JSONL")}
                className="admin-btn-secondary h-[32px] px-3 text-[11px] font-bold uppercase rounded-[4px] disabled:opacity-50"
              >
                Export SFT JSONL
              </button>
              <button
                type="button"
                disabled={busyAction !== null || !overview || overview.pendingConsentVerifiedCases === 0}
                onClick={() => void handleExportOverrides("DPO_JSONL")}
                className="admin-btn-primary h-[32px] px-3 text-[11px] font-bold uppercase rounded-[4px] disabled:opacity-50"
              >
                Export DPO Override Pairs
              </button>
            </div>
          </div>

          {overview && overview.recentFeedback.length > 0 ? (
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse text-xs">
                <thead>
                  <tr className="border-b border-[var(--admin-border)] text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                    <th className="py-2 pr-3">Assessment</th>
                    <th className="py-2 px-3">AI Predicted</th>
                    <th className="py-2 px-3">Doctor Verdict</th>
                    <th className="py-2 px-3">Verified Label</th>
                    <th className="py-2 px-3">Consent</th>
                    <th className="py-2 pl-3">Before / After PDFs</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                  {overview.recentFeedback.map((fb) => (
                    <tr key={fb.id}>
                      <td className="py-2 pr-3 font-mono">{fb.assessmentId.slice(0, 8)}…</td>
                      <td className="py-2 px-3 font-mono">{fb.aiPredictedCategory}</td>
                      <td className="py-2 px-3 font-mono font-bold">
                        <span className={fb.doctorVerdict === "OVERRIDE" ? "text-amber-600" : "text-emerald-600"}>
                          {fb.doctorVerdict}
                        </span>
                      </td>
                      <td className="py-2 px-3 font-mono font-bold text-[var(--admin-text-primary)]">{fb.doctorVerifiedCategory}</td>
                      <td className="py-2 px-3 font-mono">{fb.trainingConsentGranted ? "OPT-IN" : "NO"}</td>
                      <td className="py-2 pl-3 font-mono text-[11px] text-[var(--admin-text-muted)]">
                        {fb.beforePdfRef ? "Before ✓" : "—"} / {fb.afterPdfRef ? "After ✓" : "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            <p className="text-xs text-[var(--admin-text-muted)] py-3">
              No doctor verification/override cases ingested yet. When doctors approve or override Qwen screening predictions, de-identified Before/After records appear here automatically.
            </p>
          )}
        </div>
      </div>
    </div>
  );
}
