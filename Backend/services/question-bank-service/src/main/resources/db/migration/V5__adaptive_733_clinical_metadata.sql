-- V5__adaptive_733_clinical_metadata.sql
-- NeuroDetect Phase 1: Clinical adaptive metadata, per-option directional signals,
-- age stratification, red-flag/medical rule-out flags, and localized examples.

-- 1. Extend questions with adaptive screening & clinical triage metadata
ALTER TABLE questions
    ADD COLUMN IF NOT EXISTS min_age_months INTEGER NOT NULL DEFAULT 18,
    ADD COLUMN IF NOT EXISTS max_age_months INTEGER NOT NULL DEFAULT 216,
    ADD COLUMN IF NOT EXISTS is_differential BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS is_red_flag BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS is_medical_rule_out BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS setting_context VARCHAR(30) NOT NULL DEFAULT 'GENERAL',
    ADD COLUMN IF NOT EXISTS information_weight DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    ADD COLUMN IF NOT EXISTS duplicate_of_canonical_id VARCHAR(64);

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_questions_age_range') THEN
        ALTER TABLE questions
            ADD CONSTRAINT chk_questions_age_range CHECK (min_age_months >= 0 AND max_age_months >= min_age_months);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_questions_setting_context') THEN
        ALTER TABLE questions
            ADD CONSTRAINT chk_questions_setting_context
            CHECK (setting_context IN ('HOME', 'SCHOOL_OUTSIDE', 'MULTI_SETTING', 'GENERAL'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_questions_information_weight') THEN
        ALTER TABLE questions
            ADD CONSTRAINT chk_questions_information_weight CHECK (information_weight > 0);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_questions_adaptive_filter
    ON questions (questionnaire_version_id, status, min_age_months, max_age_months, is_differential, is_red_flag);

-- 2. Extend question_options with directional signal category & uncertainty flags
ALTER TABLE question_options
    ADD COLUMN IF NOT EXISTS signal_category VARCHAR(30) NOT NULL DEFAULT 'CONTEXT_MEDICAL',
    ADD COLUMN IF NOT EXISTS is_uncertain BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS is_not_applicable BOOLEAN NOT NULL DEFAULT FALSE;

DO $$ BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_question_options_signal_category') THEN
        ALTER TABLE question_options
            ADD CONSTRAINT chk_question_options_signal_category
            CHECK (signal_category IN (
                'NORMAL',
                'ASD',
                'ADHD',
                'ASD+ADHD',
                'SAFETY_FLAG',
                'CONTEXT_MEDICAL',
                'UNCERTAIN',
                'NOT_APPLICABLE'
            ));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_question_options_signal
    ON question_options (question_id, signal_category);

-- 3. Extend question_localizations with caregiver-friendly everyday examples ("Explain with an example")
ALTER TABLE question_localizations
    ADD COLUMN IF NOT EXISTS example_text TEXT;
