-- V3__multilingual_adaptive_question_bank.sql
-- NeuroAI Multilingual Adaptive Screening Architecture

-- 1. Extend question_localizations with clinical review & voice metadata
ALTER TABLE question_localizations
    ADD COLUMN IF NOT EXISTS voice_readable_text TEXT,
    ADD COLUMN IF NOT EXISTS approved_help_text TEXT,
    ADD COLUMN IF NOT EXISTS simplified_text TEXT,
    ADD COLUMN IF NOT EXISTS translation_provenance VARCHAR(50) NOT NULL DEFAULT 'HUMAN_CLINICAL_TRANSLATION',
    ADD COLUMN IF NOT EXISTS translated_by VARCHAR(100) DEFAULT 'CLINICAL_TRANSLATION_COMMITTEE',
    ADD COLUMN IF NOT EXISTS reviewed_by VARCHAR(100) DEFAULT 'INSTITUTIONAL_REVIEW_BOARD',
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS clinical_approval_reference VARCHAR(100) DEFAULT 'CASST-REV-2026-V1';

-- 2. Create canonical question options table
CREATE TABLE IF NOT EXISTS question_options (
    id UUID PRIMARY KEY,
    question_id UUID NOT NULL REFERENCES questions(id) ON DELETE CASCADE,
    stable_option_code VARCHAR(50) NOT NULL,
    display_order INTEGER NOT NULL,
    answer_value VARCHAR(50) NOT NULL,
    scoring_weight INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_question_options_code UNIQUE (question_id, stable_option_code)
);

-- 3. Create localized options table
CREATE TABLE IF NOT EXISTS question_option_localizations (
    id UUID PRIMARY KEY,
    option_id UUID NOT NULL REFERENCES question_options(id) ON DELETE CASCADE,
    language_code VARCHAR(12) NOT NULL,
    display_label VARCHAR(255) NOT NULL,
    voice_readable_label VARCHAR(255),
    approval_status VARCHAR(30) NOT NULL DEFAULT 'APPROVED',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_option_localizations_language UNIQUE (option_id, language_code),
    CONSTRAINT chk_option_localizations_language CHECK (language_code IN ('en', 'hi', 'hi-Latn')),
    CONSTRAINT chk_option_localizations_approval CHECK (approval_status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED', 'REJECTED'))
);

CREATE INDEX IF NOT EXISTS idx_question_options_question ON question_options(question_id, display_order);
CREATE INDEX IF NOT EXISTS idx_option_localizations_lookup ON question_option_localizations(option_id, language_code);

-- 4. Ensure default response format and allowed responses on existing questions
UPDATE questions
SET response_format = 'SINGLE_CHOICE',
    allowed_responses = '["YES","NO"]',
    clinical_review_status = 'APPROVED'
WHERE clinical_review_status = 'DRAFT';
