CREATE INDEX IF NOT EXISTS idx_assessments_participant_reference_created
    ON assessments (participant_reference, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_assessments_participant_status
    ON assessments (participant_reference, status);

CREATE INDEX IF NOT EXISTS idx_assessment_responses_question_lookup
    ON assessment_responses (assessment_id, question_id, record_status);
