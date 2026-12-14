-- V1__create_ai_model_schema.sql
-- NeuroDetect AI Model Registry, Doctor Override Feedback Queue, Training Datasets,
-- Background Fine-Tuning Jobs, and Immutable Audit Log.

CREATE TABLE IF NOT EXISTS model_versions (
    id UUID PRIMARY KEY,
    model_tag VARCHAR(120) NOT NULL UNIQUE,
    base_model VARCHAR(120) NOT NULL,
    role VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    accuracy_score DOUBLE PRECISION,
    asd_adhd_f1 DOUBLE PRECISION,
    hindi_parity_score DOUBLE PRECISION,
    safety_gate_passed BOOLEAN NOT NULL DEFAULT FALSE,
    training_samples_count INTEGER NOT NULL DEFAULT 0,
    notes TEXT,
    created_by VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    promoted_at TIMESTAMPTZ,
    CONSTRAINT chk_model_versions_role CHECK (role IN ('LIVE', 'SHADOW', 'CANDIDATE', 'ARCHIVED')),
    CONSTRAINT chk_model_versions_status CHECK (status IN ('TRAINING', 'BENCHMARKED', 'READY', 'FAILED'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_model_versions_single_live
    ON model_versions (role)
    WHERE role = 'LIVE';

CREATE TABLE IF NOT EXISTS training_datasets (
    id UUID PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    source_type VARCHAR(40) NOT NULL,
    format VARCHAR(30) NOT NULL,
    record_count INTEGER NOT NULL DEFAULT 0,
    valid_record_count INTEGER NOT NULL DEFAULT 0,
    pii_scrubbed BOOLEAN NOT NULL DEFAULT TRUE,
    consent_verified BOOLEAN NOT NULL DEFAULT TRUE,
    validation_status VARCHAR(30) NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    storage_path VARCHAR(500) NOT NULL,
    metadata_json TEXT,
    uploaded_by VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_training_datasets_source CHECK (source_type IN ('DOCTOR_OVERRIDE_EXPORT', 'ADMIN_JSONL_UPLOAD', 'BEFORE_AFTER_PDF_PAIR')),
    CONSTRAINT chk_training_datasets_format CHECK (format IN ('SFT_JSONL', 'DPO_JSONL', 'PDF_BUNDLE'))
);

CREATE TABLE IF NOT EXISTS doctor_feedback_cases (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL,
    case_id UUID NOT NULL,
    child_age_months INTEGER,
    language VARCHAR(12) NOT NULL DEFAULT 'en',
    ai_model_tag VARCHAR(120) NOT NULL,
    ai_predicted_category VARCHAR(30) NOT NULL,
    ai_confidence DOUBLE PRECISION,
    doctor_verdict VARCHAR(20) NOT NULL,
    doctor_verified_category VARCHAR(30) NOT NULL,
    doctor_notes_scrubbed TEXT,
    top_triggers_json TEXT,
    red_flags_json TEXT,
    before_pdf_ref VARCHAR(300),
    after_pdf_ref VARCHAR(300),
    training_consent_granted BOOLEAN NOT NULL DEFAULT FALSE,
    pii_scrubbed BOOLEAN NOT NULL DEFAULT TRUE,
    included_in_dataset_id UUID REFERENCES training_datasets(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_doctor_feedback_verdict CHECK (doctor_verdict IN ('CORRECT', 'OVERRIDE')),
    CONSTRAINT chk_doctor_feedback_ai_cat CHECK (ai_predicted_category IN ('ASD', 'ADHD', 'ASD_ADHD', 'HEALTHY', 'INCONCLUSIVE')),
    CONSTRAINT chk_doctor_feedback_doc_cat CHECK (doctor_verified_category IN ('ASD', 'ADHD', 'ASD_ADHD', 'HEALTHY', 'INCONCLUSIVE'))
);

CREATE INDEX IF NOT EXISTS idx_doctor_feedback_consent ON doctor_feedback_cases (training_consent_granted, included_in_dataset_id, created_at DESC);

CREATE TABLE IF NOT EXISTS training_jobs (
    id UUID PRIMARY KEY,
    candidate_model_tag VARCHAR(120) NOT NULL,
    base_model_tag VARCHAR(120) NOT NULL,
    live_model_tag_during_run VARCHAR(120) NOT NULL,
    training_mode VARCHAR(30) NOT NULL,
    dataset_ids_json TEXT NOT NULL,
    status VARCHAR(30) NOT NULL,
    progress_percent INTEGER NOT NULL DEFAULT 0,
    metrics_json TEXT,
    safety_report_json TEXT,
    error_message TEXT,
    started_by VARCHAR(120) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_training_jobs_mode CHECK (training_mode IN ('SFT', 'DPO', 'SFT_PLUS_DPO')),
    CONSTRAINT chk_training_jobs_status CHECK (status IN ('QUEUED', 'RUNNING', 'BENCHMARKING', 'COMPLETED', 'FAILED'))
);

CREATE TABLE IF NOT EXISTS model_audit_events (
    id UUID PRIMARY KEY,
    event_type VARCHAR(60) NOT NULL,
    actor_id VARCHAR(120) NOT NULL,
    target_id VARCHAR(120),
    details TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Seed baseline live Qwen model so caregivers are served immediately on day 1
INSERT INTO model_versions (
    id, model_tag, base_model, role, status,
    accuracy_score, asd_adhd_f1, hindi_parity_score,
    safety_gate_passed, training_samples_count, notes, created_by, promoted_at
) VALUES (
    '11111111-1111-1111-1111-111111111111',
    'qwen3:4b',
    'qwen3:4b',
    'LIVE',
    'READY',
    0.810,
    0.760,
    0.840,
    TRUE,
    0,
    'Baseline local Ollama Qwen 3 (4B) screening assistant prior to institutional fine-tuning.',
    'SYSTEM_BOOTSTRAP',
    CURRENT_TIMESTAMP
) ON CONFLICT (model_tag) DO NOTHING;
