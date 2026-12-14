"use client";

import { useCallback, useEffect, useState } from "react";
import { AdminHeader } from "@/components/admin/AdminHeader";
import { AdminAlert } from "@/components/admin/AdminAlert";
import { CpuIcon } from "@/components/admin/admin-icons";
import { aiModelApi, type AiModelOverview, type InferenceLogView } from "@/lib/api/ai-model-client";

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
  const [selectedInference, setSelectedInference] = useState<InferenceLogView | null>(null);
  const [dragActive, setDragActive] = useState(false);
  const [activeTab, setActiveTab] = useState<"studio" | "thinking" | "overrides">("studio");

  async function handleFilesUpload(files: FileList | File[]) {
    const list = Array.from(files);
    if (list.length === 0) return;
    setUploading(true);
    setError(null);
    setNotice(null);
    try {
      let count = 0;
      for (const f of list) {
        await aiModelApi.uploadDataset(f, list.length === 1 ? datasetName : "", consentChecked);
        count++;
      }
      setNotice(`Added ${count} training file${count === 1 ? "" : "s"} (PDF/JSONL/TXT) — validated & PII scrubbed.`);
      setUploadFile(null);
      setDatasetName("");
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Training file upload failed");
    } finally {
      setUploading(false);
    }
  }

  async function handleImportAssessment(inferenceId: string) {
    setBusyAction(`import-${inferenceId}`);
    setError(null);
    setNotice(null);
    try {
      const created = await aiModelApi.importInferenceToDataset(inferenceId);
      setNotice(`Added "${created.name}" to the Fine-Tuning Materials table.`);
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to add assessment to training table");
    } finally {
      setBusyAction(null);
    }
  }

  async function handleDeleteDataset(datasetId: string, name: string) {
    setBusyAction(`delete-${datasetId}`);
    setError(null);
    setNotice(null);
    try {
      await aiModelApi.deleteDataset(datasetId);
      setSelectedDatasetIds((prev) => prev.filter((id) => id !== datasetId));
      setNotice(`Removed "${name}" from the Fine-Tuning Materials table.`);
      await loadOverview();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Failed to remove dataset");
    } finally {
      setBusyAction(null);
    }
  }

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

        {/* Clean 3-Tab Studio Switcher */}
        <div className="flex flex-wrap items-center gap-1.5 border-b border-[var(--admin-border)] pb-2.5">
          {[
            { id: "studio" as const, label: "1. ACTIVE MODEL & FINE-TUNING" },
            {
              id: "thinking" as const,
              label: `2. QWEN THINKING LOGS (${overview?.recentInferences?.length ?? 0})`,
            },
            {
              id: "overrides" as const,
              label: `3. DOCTOR OVERRIDES & BENCHMARKS (${overview?.totalDoctorFeedbackCases ?? 0})`,
            },
          ].map((tab) => {
            const active = activeTab === tab.id;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={`h-9 px-3.5 rounded-[4px] border text-[11px] font-mono font-bold uppercase tracking-wider transition-colors ${
                  active
                    ? "border-[var(--admin-action-bg)] bg-[var(--admin-action-bg)] text-[var(--admin-action-text)]"
                    : "border-[var(--admin-border)] bg-[var(--admin-surface)] text-[var(--admin-text-secondary)] hover:border-[var(--admin-text-muted)]"
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>

        {/* Active Backend Model Switcher (Base Model <-> Fine-Tuned Model) */}
        {activeTab === "studio" && overview && overview.versions.length > 0 && (
          <div className="admin-card space-y-3">
            <div className="border-b border-[var(--admin-border)] pb-2 flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                  ACTIVE BACKEND MODEL SWITCHER (BASE vs FINE-TUNED)
                </h2>
                <p className="text-xs text-[var(--admin-text-muted)]">
                  Select which Ollama model serves all live screening predictions and PDF rationales. Switches atomically in PostgreSQL with zero downtime.
                </p>
              </div>
              <span className="font-mono text-[11px] font-bold text-emerald-500">
                ● ACTIVE: {overview.liveModel?.modelTag ?? "qwen3:4b"}
              </span>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-3">
              {overview.versions.map((v) => {
                const isLive = v.role === "LIVE";
                return (
                  <div
                    key={v.id}
                    className={`p-3 rounded-[4px] border flex flex-col justify-between gap-2.5 ${
                      isLive
                        ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] ring-1 ring-[var(--admin-action-bg)]"
                        : "border-[var(--admin-border)] bg-[var(--admin-surface)]"
                    }`}
                  >
                    <div className="space-y-1">
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-mono text-xs font-bold text-[var(--admin-text-primary)]">
                          {v.modelTag}
                        </span>
                        <span
                          className={`text-[10px] font-mono font-bold uppercase px-1.5 py-0.5 rounded border ${
                            isLive
                              ? "border-emerald-500/40 bg-emerald-500/10 text-emerald-500"
                              : "border-[var(--admin-border)] text-[var(--admin-text-muted)]"
                          }`}
                        >
                          {isLive ? "● LIVE IN BACKEND" : v.modelTag === v.baseModel ? "BASE MODEL" : "FINE-TUNED"}
                        </span>
                      </div>
                      <div className="text-[11px] font-mono text-[var(--admin-text-muted)]">
                        Base: {v.baseModel} · {v.trainingSamplesCount} training samples
                      </div>
                    </div>
                    <div className="flex items-center justify-between gap-2 pt-1 border-t border-[var(--admin-border-subtle)]">
                      <span className="text-[10px] font-mono text-[var(--admin-text-muted)]">
                        {v.safetyGatePassed ? "✓ Safety Gate Passed" : "⚠ Gate Pending"}
                      </span>
                      {!isLive && (
                        <button
                          type="button"
                          disabled={!v.safetyGatePassed || busyAction !== null}
                          onClick={() => void handlePromote(v.id, v.modelTag)}
                          className="admin-btn-primary h-7 px-3 text-[10px] font-bold uppercase rounded-[4px] disabled:opacity-40"
                        >
                          {busyAction === `promote-${v.id}` ? "SWITCHING…" : "USE IN BACKEND"}
                        </button>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          </div>
        )}

        {/* Unified Fine-Tuning Workspace: Drag-and-Drop (JSONL / PDF / TXT) + Single Table + Completed Assessments */}
        {activeTab === "studio" && (
        <div className="admin-card space-y-4">
          <div className="border-b border-[var(--admin-border)] pb-2 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                UNIFIED FINE-TUNING MATERIALS (DROP JSONL / PDF / ASSESSMENTS)
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)]">
                Drop .jsonl datasets, clinical .pdf documents, or add completed screening assessments below. All materials are automatically PII-scrubbed into SFT/DPO JSONL.
              </p>
            </div>
            <span className="font-mono text-[11px] text-[var(--admin-text-muted)]">
              {selectedDatasetIds.length} / {overview?.datasets.length ?? 0} SELECTED FOR TRAINING
            </span>
          </div>

          {/* Drag-and-Drop Zone */}
          <form onSubmit={handleUpload} className="space-y-3">
            <div
              onDragOver={(e) => {
                e.preventDefault();
                setDragActive(true);
              }}
              onDragLeave={() => setDragActive(false)}
              onDrop={(e) => {
                e.preventDefault();
                setDragActive(false);
                if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
                  void handleFilesUpload(e.dataTransfer.files);
                }
              }}
              className={`p-5 rounded-[4px] border-2 border-dashed transition-colors text-center space-y-2 ${
                dragActive
                  ? "border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)]"
                  : "border-[var(--admin-border)] bg-[var(--admin-surface-subtle)]/50"
              }`}
            >
              <div className="text-xs font-bold uppercase text-[var(--admin-text-primary)]">
                {uploading ? "EXTRACTING TEXT, SCRUBBING PII & VALIDATING…" : "DROP .JSONL, .PDF, OR .TXT TRAINING FILES HERE"}
              </div>
              <p className="text-[11px] text-[var(--admin-text-muted)]">
                PDFs are automatically text-extracted and chunked into SFT training pairs with full PII redaction.
              </p>
              <div className="flex flex-wrap items-center justify-center gap-2 pt-1">
                <input
                  type="text"
                  value={datasetName}
                  onChange={(e) => setDatasetName(e.target.value)}
                  placeholder="Optional label (e.g., casst-guidelines-pdf)"
                  className="admin-input h-8 px-2.5 text-xs w-56"
                />
                <input
                  type="file"
                  multiple
                  accept=".jsonl,.json,.pdf,.txt,.md"
                  onChange={(e) => {
                    const f = e.target.files?.[0] ?? null;
                    setUploadFile(f);
                  }}
                  className="text-xs text-[var(--admin-text-secondary)] file:mr-2 file:py-1 file:px-3 file:rounded-[4px] file:border file:border-[var(--admin-border)] file:text-xs file:font-bold file:bg-[var(--admin-surface)]"
                />
                <button
                  type="submit"
                  disabled={uploading || !uploadFile}
                  className="admin-btn-primary h-8 px-4 text-[11px] font-bold uppercase rounded-[4px] disabled:opacity-50"
                >
                  {uploading ? "UPLOADING…" : "UPLOAD & VALIDATE JSONL"}
                </button>
              </div>
              <label className="inline-flex items-center gap-2 text-[11px] text-[var(--admin-text-muted)] cursor-pointer pt-1">
                <input
                  type="checkbox"
                  checked={consentChecked}
                  onChange={(e) => setConsentChecked(e.target.checked)}
                />
                <span>Confirm materials are authorized &amp; de-identified for clinical model improvement (DPDP consent gate)</span>
              </label>
            </div>
          </form>

          {/* Single Unified Training Materials Table */}
          <div className="overflow-x-auto border border-[var(--admin-border)] rounded-[4px]">
            <table className="w-full text-left border-collapse text-xs">
              <thead>
                <tr className="border-b border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                  <th className="py-2 px-3 w-10">Use</th>
                  <th className="py-2 px-3">File / Training Material</th>
                  <th className="py-2 px-3">Source Type</th>
                  <th className="py-2 px-3">Records</th>
                  <th className="py-2 px-3">Status</th>
                  <th className="py-2 px-3 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                {overview && overview.datasets.length > 0 ? (
                  overview.datasets.map((ds) => (
                    <tr key={ds.id} className="hover:bg-[var(--admin-surface-hover)]">
                      <td className="py-2 px-3">
                        <input
                          type="checkbox"
                          checked={selectedDatasetIds.includes(ds.id)}
                          onChange={() => toggleDatasetSelection(ds.id)}
                          aria-label={`Select ${ds.name}`}
                        />
                      </td>
                      <td className="py-2 px-3 font-mono font-semibold text-[var(--admin-text-primary)]">
                        {ds.name}
                      </td>
                      <td className="py-2 px-3 font-mono text-[10px]">
                        <span className="px-1.5 py-0.5 rounded border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] uppercase">
                          {ds.sourceType.replace(/_/g, " ")}
                        </span>
                      </td>
                      <td className="py-2 px-3 font-mono tabular-nums">
                        {ds.validRecordCount} / {ds.recordCount}
                      </td>
                      <td className="py-2 px-3 font-mono text-[11px] text-emerald-500">
                        ✓ PII SCRUBBED
                      </td>
                      <td className="py-2 px-3 text-right">
                        <button
                          type="button"
                          disabled={busyAction !== null}
                          onClick={() => void handleDeleteDataset(ds.id, ds.name)}
                          className="text-[10px] font-mono font-bold uppercase text-red-500 hover:underline disabled:opacity-40"
                        >
                          REMOVE
                        </button>
                      </td>
                    </tr>
                  ))
                ) : (
                  <tr>
                    <td colSpan={6} className="py-6 text-center text-xs text-[var(--admin-text-muted)]">
                      No training files added yet. Drop a .jsonl or .pdf above, or add a completed assessment below.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>

          {/* Completed Assessments Ready to Drop into Training Table */}
          {overview?.recentInferences && overview.recentInferences.length > 0 && (
            <div className="p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface-subtle)] space-y-2">
              <div className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                COMPLETED ASSESSMENTS READY TO ADD TO FINE-TUNING TABLE ({overview.recentInferences.length})
              </div>
              <div className="flex flex-wrap gap-2">
                {overview.recentInferences.slice(0, 8).map((inf) => (
                  <button
                    key={inf.id}
                    type="button"
                    disabled={busyAction !== null}
                    onClick={() => void handleImportAssessment(inf.id)}
                    className="admin-btn-secondary h-8 px-3 text-[11px] font-mono inline-flex items-center gap-1.5 disabled:opacity-50"
                  >
                    <span>+</span>
                    <span>
                      Assessment {inf.assessmentId.slice(0, 8).toUpperCase()} ({inf.predictedCategory.replace("_", "+")})
                    </span>
                  </button>
                ))}
              </div>
            </div>
          )}

          {/* Launch Zero-Downtime Fine-Tuning Bar */}
          <form onSubmit={handleStartTraining} className="pt-3 border-t border-[var(--admin-border)] flex flex-wrap items-end gap-3">
            <div className="flex-1 min-w-[180px]">
              <label className="block text-[10px] font-mono uppercase text-[var(--admin-text-muted)] mb-1">
                New Fine-Tuned Candidate Model Tag
              </label>
              <input
                type="text"
                value={candidateTag}
                onChange={(e) => setCandidateTag(e.target.value)}
                className="admin-input w-full h-9 text-xs font-mono"
              />
            </div>
            <div className="w-56">
              <label className="block text-[10px] font-mono uppercase text-[var(--admin-text-muted)] mb-1">
                Training Mode
              </label>
              <select
                value={trainingMode}
                onChange={(e) => setTrainingMode(e.target.value as "SFT" | "DPO" | "SFT_PLUS_DPO")}
                className="admin-input w-full h-9 text-xs"
              >
                <option value="SFT_PLUS_DPO">SFT + DPO (Recommended)</option>
                <option value="SFT">SFT Only</option>
                <option value="DPO">DPO Preference Tuning (Overrides)</option>
              </select>
            </div>
            <button
              type="submit"
              disabled={training || !overview || overview.datasets.length === 0}
              className="admin-btn-primary h-9 px-5 text-xs font-bold uppercase rounded-[4px] disabled:opacity-50"
            >
              {training ? "TRAINING & BENCHMARKING…" : "START FINE-TUNING JOB"}
            </button>
          </form>
        </div>
        )}

        {/* Model Versions & Safety Gate Table */}
        {activeTab === "overrides" && (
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
        )}

        {/* Doctor Before/After Override Feedback Queue */}
        {activeTab === "overrides" && (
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
        )}

        {/* Qwen Thinking Trace & Output Inspector */}
        {activeTab === "thinking" && (
        <div className="admin-card space-y-3">
          <div className="border-b border-[var(--admin-border)] pb-2 flex flex-wrap items-center justify-between gap-2">
            <div>
              <h2 className="text-sm font-bold uppercase text-[var(--admin-text-primary)]">
                QWEN THINKING TRACE &amp; OUTPUT INSPECTOR
              </h2>
              <p className="text-xs text-[var(--admin-text-muted)]">
                Full PII-scrubbed Qwen3 chain-of-thought (&lt;think&gt;) reasoning, raw output, and 0–10 ratings generated for each submitted screening PDF.
              </p>
            </div>
            <span className="font-mono text-[11px] text-[var(--admin-text-muted)]">
              {overview?.recentInferences?.length ?? 0} LOGGED RUNS
            </span>
          </div>

          {overview?.recentInferences && overview.recentInferences.length > 0 ? (
            <div className="space-y-3">
              <div className="overflow-x-auto">
                <table className="w-full text-left border-collapse text-xs">
                  <thead>
                    <tr className="border-b border-[var(--admin-border)] text-[10px] font-mono uppercase text-[var(--admin-text-muted)]">
                      <th className="py-2 pr-3">Assessment</th>
                      <th className="py-2 px-3">Model / Engine</th>
                      <th className="py-2 px-3">Prediction</th>
                      <th className="py-2 px-3">0–10 Ratings</th>
                      <th className="py-2 px-3">Latency</th>
                      <th className="py-2 pl-3 text-right">Trace</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-[var(--admin-border-subtle)]">
                    {overview.recentInferences.map((inf) => {
                      const active = selectedInference?.id === inf.id;
                      return (
                        <tr
                          key={inf.id}
                          className={active ? "bg-[var(--admin-surface-subtle)]" : ""}
                        >
                          <td className="py-2 pr-3 font-mono">{inf.assessmentId.slice(0, 8)}…</td>
                          <td className="py-2 px-3 font-mono">
                            <span className="font-bold text-[var(--admin-text-primary)]">{inf.servedByModelTag}</span>
                            <span className={`ml-2 text-[10px] px-1.5 py-0.5 rounded border ${
                              inf.usedOllama
                                ? "border-emerald-500/40 text-emerald-500"
                                : "border-amber-500/40 text-amber-500"
                            }`}>
                              {inf.usedOllama ? "OLLAMA LIVE" : "FALLBACK"}
                            </span>
                          </td>
                          <td className="py-2 px-3 font-mono font-bold text-[var(--admin-text-primary)]">
                            {inf.predictedCategory.replace("_", " + ")} ({Math.round(inf.confidence * 100)}%)
                          </td>
                          <td className="py-2 px-3 font-mono text-[11px] text-[var(--admin-text-secondary)] tabular-nums">
                            ASD {inf.asdRating.toFixed(1)} · ADHD {inf.adhdRating.toFixed(1)} · BOTH {inf.asdAdhdRating.toFixed(1)} · NORM {inf.normalRating.toFixed(1)}
                          </td>
                          <td className="py-2 px-3 font-mono text-[11px] text-[var(--admin-text-muted)] tabular-nums">
                            {(inf.latencyMs / 1000).toFixed(2)}s
                          </td>
                          <td className="py-2 pl-3 text-right">
                            <button
                              type="button"
                              onClick={() => setSelectedInference(active ? null : inf)}
                              className="admin-btn-secondary h-7 px-2.5 text-[10px] font-bold uppercase"
                            >
                              {active ? "HIDE TRACE" : "INSPECT THINKING →"}
                            </button>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              {selectedInference && (
                <div className="p-4 rounded-[4px] border border-[var(--admin-action-bg)] bg-[var(--admin-surface-subtle)] space-y-3">
                  <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[var(--admin-border)] pb-2">
                    <div className="font-mono text-xs font-bold text-[var(--admin-text-primary)] uppercase">
                      TRACE · ASSESSMENT {selectedInference.assessmentId.slice(0, 8)}… · {selectedInference.servedByModelTag}
                    </div>
                    <button
                      type="button"
                      onClick={() => setSelectedInference(null)}
                      className="text-xs font-mono text-[var(--admin-text-muted)] hover:text-[var(--admin-text-primary)] uppercase"
                    >
                      ✕ CLOSE
                    </button>
                  </div>

                  <div className="grid grid-cols-1 lg:grid-cols-2 gap-3">
                    <div className="space-y-1.5">
                      <div className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                        1. QWEN3 FULL THINKING (&lt;think&gt; CHAIN OF THOUGHT)
                      </div>
                      <pre className="p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] text-[11px] font-mono text-[var(--admin-text-secondary)] whitespace-pre-wrap max-h-72 overflow-y-auto leading-relaxed">
                        {selectedInference.qwenThinking || "(No thinking trace returned for this run)"}
                      </pre>
                    </div>

                    <div className="space-y-3">
                      <div className="space-y-1.5">
                        <div className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                          2. QWEN3 EXACT RAW OUTPUT
                        </div>
                        <pre className="p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] text-[11px] font-mono text-[var(--admin-text-primary)] whitespace-pre-wrap max-h-40 overflow-y-auto leading-relaxed">
                          {selectedInference.qwenRawOutput || "(Empty output)"}
                        </pre>
                      </div>

                      <div className="space-y-1.5">
                        <div className="text-[10px] font-mono font-bold uppercase tracking-wider text-[var(--admin-text-muted)]">
                          3. DE-IDENTIFIED INPUT SENT TO QWEN (PII SCRUBBED)
                        </div>
                        <pre className="p-3 rounded-[4px] border border-[var(--admin-border)] bg-[var(--admin-surface)] text-[11px] font-mono text-[var(--admin-text-muted)] whitespace-pre-wrap max-h-28 overflow-y-auto leading-relaxed">
                          {selectedInference.promptInput}
                        </pre>
                      </div>
                    </div>
                  </div>
                </div>
              )}
            </div>
          ) : (
            <p className="text-xs text-[var(--admin-text-muted)] py-3">
              No Qwen inference traces logged yet. Submit a screening assessment to see Qwen3&apos;s full &lt;think&gt; reasoning trace and exact output here.
            </p>
          )}
        </div>
        )}
      </div>
    </div>
  );
}
