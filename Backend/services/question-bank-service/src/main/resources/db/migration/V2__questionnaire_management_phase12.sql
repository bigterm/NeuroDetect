ALTER TABLE questionnaires
    ADD COLUMN IF NOT EXISTS description TEXT,
    ADD COLUMN IF NOT EXISTS minimum_age_months INTEGER,
    ADD COLUMN IF NOT EXISTS maximum_age_months INTEGER;

ALTER TABLE questionnaire_versions
    ADD COLUMN IF NOT EXISTS scoring_config TEXT;

ALTER TABLE questions
    ADD COLUMN IF NOT EXISTS question_type VARCHAR(50) NOT NULL DEFAULT 'SINGLE_CHOICE',
    ADD COLUMN IF NOT EXISTS allowed_responses TEXT,
    ADD COLUMN IF NOT EXISTS branching_rules TEXT,
    ADD COLUMN IF NOT EXISTS scoring_rules TEXT,
    ADD COLUMN IF NOT EXISTS required BOOLEAN NOT NULL DEFAULT TRUE;

UPDATE questionnaires
SET description = 'Comprehensive autism spectrum screening instrument evaluating social interaction, communication, and restricted repetitive behaviors.',
    minimum_age_months = 18,
    maximum_age_months = 144
WHERE code = 'CASST_ASD_PARENT' AND description IS NULL;

UPDATE questionnaires
SET description = 'Structured attention-deficit/hyperactivity screening instrument assessing inattention, hyperactivity, and impulsivity.',
    minimum_age_months = 36,
    maximum_age_months = 144
WHERE code = 'CASST_ADHD_PARENT' AND description IS NULL;

UPDATE questionnaires
SET description = 'Integrated developmental screening assessment evaluating both ASD and ADHD behavioral indicators.',
    minimum_age_months = 36,
    maximum_age_months = 144
WHERE code = 'CASST_COMBINED_PARENT' AND description IS NULL;
