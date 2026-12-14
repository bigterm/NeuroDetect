export interface ModelVersionView {
  id: string;
  modelTag: string;
  baseModel: string;
  role: "LIVE" | "SHADOW" | "CANDIDATE" | "ARCHIVED";
  status: "TRAINING" | "BENCHMARKED" | "READY" | "FAILED";
  accuracyScore: number | null;
  asdAdhdF1: number | null;
  hindiParityScore: number | null;
  safetyGatePassed: boolean;
  trainingSamplesCount: number;
  notes: string | null;
  createdBy: string;
  createdAt: string;
  promotedAt: string | null;
}

export interface DatasetView {
  id: string;
  name: string;
  sourceType: string;
  format: string;
  recordCount: number;
  validRecordCount: number;
  piiScrubbed: boolean;
  consentVerified: boolean;
  validationStatus: string;
  sha256: string;
  uploadedBy: string;
  createdAt: string;
}

export interface DoctorFeedbackView {
  id: string;
  assessmentId: string;
  caseId: string;
  childAgeMonths: number | null;
  language: string;
  aiModelTag: string;
  aiPredictedCategory: string;
  aiConfidence: number | null;
  doctorVerdict: "CORRECT" | "OVERRIDE";
  doctorVerifiedCategory: string;
  doctorNotesScrubbed: string | null;
  beforePdfRef: string | null;
  afterPdfRef: string | null;
  trainingConsentGranted: boolean;
  piiScrubbed: boolean;
  includedInDatasetId: string | null;
  createdAt: string;
}

export interface TrainingJobView {
  id: string;
  candidateModelTag: string;
  baseModelTag: string;
  liveModelTagDuringRun: string;
  trainingMode: string;
  status: string;
  progressPercent: number;
  metricsJson: string | null;
  safetyReportJson: string | null;
  errorMessage: string | null;
  startedBy: string;
  startedAt: string;
  completedAt: string | null;
}

export interface InferenceLogView {
  id: string;
  assessmentId: string;
  childAgeMonths: number | null;
  language: string;
  servedByModelTag: string;
  usedOllama: boolean;
  latencyMs: number;
  predictedCategory: string;
  confidence: number;
  asdRating: number;
  adhdRating: number;
  asdAdhdRating: number;
  normalRating: number;
  promptInput: string;
  qwenThinking: string | null;
  qwenRawOutput: string | null;
  rationale: string | null;
  createdAt: string;
}

export interface AiModelOverview {
  liveModel: ModelVersionView | null;
  shadowModel: ModelVersionView | null;
  totalDatasets: number;
  totalTrainingRecords: number;
  totalDoctorFeedbackCases: number;
  doctorOverrideCount: number;
  doctorAgreementRate: number;
  pendingConsentVerifiedCases: number;
  activeTrainingJobs: number;
  versions: ModelVersionView[];
  datasets: DatasetView[];
  jobs: TrainingJobView[];
  recentFeedback: DoctorFeedbackView[];
  recentInferences?: InferenceLogView[];
}

async function handleJson<T>(res: Response): Promise<T> {
  const text = await res.text();
  const data = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw new Error(data?.message || `AI Model Service request failed (${res.status})`);
  }
  return data as T;
}

export const aiModelApi = {
  async getOverview(): Promise<AiModelOverview> {
    const res = await fetch("/api/ai-models/overview", { cache: "no-store", credentials: "same-origin" });
    return handleJson<AiModelOverview>(res);
  },

  async uploadDataset(file: File, name: string, consentVerified: boolean): Promise<DatasetView> {
    const form = new FormData();
    form.append("file", file);
    if (name.trim()) form.append("name", name.trim());
    form.append("consentVerified", String(consentVerified));
    const res = await fetch("/api/ai-models/datasets/upload", {
      method: "POST",
      body: form,
      credentials: "same-origin",
    });
    return handleJson<DatasetView>(res);
  },

  async exportDoctorOverrides(format: "SFT_JSONL" | "DPO_JSONL"): Promise<DatasetView> {
    const res = await fetch(`/api/ai-models/datasets/export-overrides?format=${encodeURIComponent(format)}`, {
      method: "POST",
      credentials: "same-origin",
    });
    return handleJson<DatasetView>(res);
  },

  async importInferenceToDataset(inferenceId: string): Promise<DatasetView> {
    const res = await fetch(`/api/ai-models/datasets/import-inference/${encodeURIComponent(inferenceId)}`, {
      method: "POST",
      credentials: "same-origin",
    });
    return handleJson<DatasetView>(res);
  },

  async deleteDataset(datasetId: string): Promise<void> {
    const res = await fetch(`/api/ai-models/datasets/${encodeURIComponent(datasetId)}`, {
      method: "DELETE",
      credentials: "same-origin",
    });
    if (!res.ok) {
      const text = await res.text();
      let msg = `Failed to delete dataset (${res.status})`;
      try {
        msg = JSON.parse(text)?.message || msg;
      } catch {
        // keep default
      }
      throw new Error(msg);
    }
  },

  async startTraining(payload: {
    candidateModelTag: string;
    trainingMode: "SFT" | "DPO" | "SFT_PLUS_DPO";
    datasetIds: string[];
    notes?: string;
  }): Promise<TrainingJobView> {
    const res = await fetch("/api/ai-models/training-jobs", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
      credentials: "same-origin",
    });
    return handleJson<TrainingJobView>(res);
  },

  async promoteVersion(versionId: string): Promise<ModelVersionView> {
    const res = await fetch(`/api/ai-models/versions/${encodeURIComponent(versionId)}/promote`, {
      method: "POST",
      credentials: "same-origin",
    });
    return handleJson<ModelVersionView>(res);
  },

  async enableShadow(versionId: string): Promise<ModelVersionView> {
    const res = await fetch(`/api/ai-models/versions/${encodeURIComponent(versionId)}/shadow`, {
      method: "POST",
      credentials: "same-origin",
    });
    return handleJson<ModelVersionView>(res);
  },
};
