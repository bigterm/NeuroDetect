CREATE TABLE assessments (
    id UUID PRIMARY KEY,
    participant_reference UUID,
    respondent_type VARCHAR(30) NOT NULL,
    status VARCHAR(40) NOT NULL,
    age_months INTEGER,
    district VARCHAR(120),
    first_concern_age_months INTEGER,
    pinned_policy_id VARCHAR(100) NOT NULL,
    pinned_policy_version INTEGER NOT NULL,
    clinical_policy_status VARCHAR(40) NOT NULL,
    current_question_id VARCHAR(100),
    current_questionnaire_code VARCHAR(100),
    current_questionnaire_version INTEGER,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_at TIMESTAMPTZ,
    optimistic_lock_version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_assessments_respondent_type
        CHECK (respondent_type IN ('CAREGIVER')),
    CONSTRAINT chk_assessments_status
        CHECK (status IN (
            'INTAKE_IN_PROGRESS',
            'IN_PROGRESS',
            'PAUSED',
            'READY_TO_SUBMIT',
            'SUBMITTED',
            'INSUFFICIENT_INFORMATION',
            'CLINICAL_ESCALATION_REQUIRED')),
    CONSTRAINT chk_assessments_age
        CHECK (age_months IS NULL OR age_months BETWEEN 0 AND 216),
    CONSTRAINT chk_assessments_district
        CHECK (district IS NULL OR btrim(district) <> ''),
    CONSTRAINT chk_assessments_first_concern_age
        CHECK (
            first_concern_age_months IS NULL
            OR (first_concern_age_months >= 0 AND age_months IS NOT NULL AND first_concern_age_months <= age_months)),
    CONSTRAINT chk_assessments_policy_version
        CHECK (pinned_policy_version > 0),
    CONSTRAINT chk_assessments_policy_status
        CHECK (clinical_policy_status IN ('APPROVED', 'SYNTHETIC_TEST_ONLY')),
    CONSTRAINT chk_assessments_current_question_complete
        CHECK (
            (current_question_id IS NULL
                AND current_questionnaire_code IS NULL
                AND current_questionnaire_version IS NULL)
            OR
            (current_question_id IS NOT NULL
                AND current_questionnaire_code IS NOT NULL
                AND current_questionnaire_version > 0)),
    CONSTRAINT chk_assessments_submission
        CHECK (status <> 'SUBMITTED' OR submitted_at IS NOT NULL)
);

CREATE INDEX idx_assessments_status_updated
    ON assessments (status, updated_at);

CREATE TABLE assessment_presenting_concerns (
    assessment_id UUID NOT NULL,
    concern VARCHAR(50) NOT NULL,
    CONSTRAINT pk_assessment_presenting_concerns PRIMARY KEY (assessment_id, concern),
    CONSTRAINT fk_assessment_presenting_concerns_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT chk_assessment_presenting_concerns_value
        CHECK (concern IN (
            'SOCIAL_COMMUNICATION',
            'PEER_INTERACTION',
            'ATTENTION_CONCENTRATION',
            'HYPERACTIVITY_IMPULSIVITY',
            'ROUTINES_REPETITIVE_BEHAVIOUR',
            'SENSORY_BEHAVIOUR',
            'MULTIPLE_CONCERNS',
            'NOT_SURE'))
);

CREATE TABLE assessment_questionnaire_versions (
    assessment_id UUID NOT NULL,
    questionnaire_code VARCHAR(100) NOT NULL,
    questionnaire_version INTEGER NOT NULL,
    CONSTRAINT pk_assessment_questionnaire_versions
        PRIMARY KEY (assessment_id, questionnaire_code),
    CONSTRAINT fk_assessment_questionnaire_versions_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT chk_assessment_questionnaire_code
        CHECK (questionnaire_code ~ '^[A-Z][A-Z0-9_]{2,99}$'),
    CONSTRAINT chk_assessment_questionnaire_version
        CHECK (questionnaire_version > 0)
);

CREATE TABLE assessment_responses (
    id UUID PRIMARY KEY,
    answer_id UUID NOT NULL,
    assessment_id UUID NOT NULL,
    question_id VARCHAR(100) NOT NULL,
    questionnaire_code VARCHAR(100) NOT NULL,
    questionnaire_version INTEGER NOT NULL,
    answer_status VARCHAR(30) NOT NULL,
    normalized_answer VARCHAR(200),
    original_response_text TEXT,
    answer_source VARCHAR(40) NOT NULL,
    record_status VARCHAR(30) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    answered_at TIMESTAMPTZ NOT NULL,
    corrected_at TIMESTAMPTZ,
    revision_number INTEGER NOT NULL,
    CONSTRAINT fk_assessment_responses_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_responses_revision
        UNIQUE (answer_id, revision_number),
    CONSTRAINT uq_assessment_responses_idempotency
        UNIQUE (assessment_id, idempotency_key),
    CONSTRAINT chk_assessment_responses_question_id
        CHECK (question_id ~ '^[A-Z][A-Z0-9-]{2,99}$'),
    CONSTRAINT chk_assessment_responses_questionnaire_code
        CHECK (questionnaire_code ~ '^[A-Z][A-Z0-9_]{2,99}$'),
    CONSTRAINT chk_assessment_responses_questionnaire_version
        CHECK (questionnaire_version > 0),
    CONSTRAINT chk_assessment_responses_answer_status
        CHECK (answer_status IN ('ANSWERED', 'SKIPPED', 'NOT_APPLICABLE', 'UNRESOLVED')),
    CONSTRAINT chk_assessment_responses_answer_value
        CHECK (
            (answer_status = 'ANSWERED' AND normalized_answer IS NOT NULL AND btrim(normalized_answer) <> '')
            OR
            (answer_status <> 'ANSWERED' AND normalized_answer IS NULL)),
    CONSTRAINT chk_assessment_responses_original_text
        CHECK (original_response_text IS NULL OR btrim(original_response_text) <> ''),
    CONSTRAINT chk_assessment_responses_answer_source
        CHECK (answer_source IN (
            'CAREGIVER_SELECTED',
            'CAREGIVER_TYPED',
            'CLINICIAN_ENTERED',
            'SPEECH_CONFIRMED')),
    CONSTRAINT chk_assessment_responses_record_status
        CHECK (record_status IN ('ACTIVE', 'SUPERSEDED', 'INVALIDATED')),
    CONSTRAINT chk_assessment_responses_idempotency_key
        CHECK (btrim(idempotency_key) <> ''),
    CONSTRAINT chk_assessment_responses_revision
        CHECK (revision_number > 0)
);

CREATE UNIQUE INDEX uq_assessment_responses_one_active_answer
    ON assessment_responses (assessment_id, question_id, questionnaire_code, questionnaire_version)
    WHERE record_status = 'ACTIVE';

CREATE INDEX idx_assessment_responses_active_order
    ON assessment_responses (assessment_id, record_status, answered_at, revision_number);

CREATE TABLE routing_decisions (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL,
    decision_sequence INTEGER NOT NULL,
    policy_id VARCHAR(100) NOT NULL,
    policy_version INTEGER NOT NULL,
    decision_type VARCHAR(50) NOT NULL,
    selected_question_id VARCHAR(100),
    selected_questionnaire_code VARCHAR(100),
    selected_questionnaire_version INTEGER,
    triggering_answer_reference UUID,
    explanation_code VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_routing_decisions_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT fk_routing_decisions_triggering_response
        FOREIGN KEY (triggering_answer_reference) REFERENCES assessment_responses (id) ON DELETE RESTRICT,
    CONSTRAINT uq_routing_decisions_sequence
        UNIQUE (assessment_id, decision_sequence),
    CONSTRAINT chk_routing_decisions_sequence
        CHECK (decision_sequence > 0),
    CONSTRAINT chk_routing_decisions_policy_version
        CHECK (policy_version > 0),
    CONSTRAINT chk_routing_decisions_type
        CHECK (decision_type IN (
            'NEXT_QUESTION',
            'CLARIFICATION_REQUIRED',
            'ASSESSMENT_COMPLETED',
            'INSUFFICIENT_INFORMATION',
            'CLINICAL_ESCALATION_REQUIRED')),
    CONSTRAINT chk_routing_decisions_selected_question
        CHECK (
            (decision_type IN ('NEXT_QUESTION', 'CLARIFICATION_REQUIRED')
                AND selected_question_id IS NOT NULL
                AND selected_questionnaire_code IS NOT NULL
                AND selected_questionnaire_version > 0)
            OR
            (decision_type NOT IN ('NEXT_QUESTION', 'CLARIFICATION_REQUIRED')
                AND selected_question_id IS NULL
                AND selected_questionnaire_code IS NULL
                AND selected_questionnaire_version IS NULL)),
    CONSTRAINT chk_routing_decisions_explanation
        CHECK (btrim(explanation_code) <> '')
);

CREATE INDEX idx_routing_decisions_assessment_order
    ON routing_decisions (assessment_id, decision_sequence);

CREATE TABLE question_presentations (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL,
    question_id VARCHAR(100) NOT NULL,
    questionnaire_code VARCHAR(100) NOT NULL,
    questionnaire_version INTEGER NOT NULL,
    presentation_sequence INTEGER NOT NULL,
    routing_decision_id UUID NOT NULL,
    presented_at TIMESTAMPTZ NOT NULL,
    presentation_status VARCHAR(30) NOT NULL,
    CONSTRAINT fk_question_presentations_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT fk_question_presentations_routing_decision
        FOREIGN KEY (routing_decision_id) REFERENCES routing_decisions (id) ON DELETE RESTRICT,
    CONSTRAINT uq_question_presentations_question
        UNIQUE (assessment_id, question_id, questionnaire_code, questionnaire_version),
    CONSTRAINT uq_question_presentations_sequence
        UNIQUE (assessment_id, presentation_sequence),
    CONSTRAINT chk_question_presentations_sequence
        CHECK (presentation_sequence > 0),
    CONSTRAINT chk_question_presentations_questionnaire_version
        CHECK (questionnaire_version > 0),
    CONSTRAINT chk_question_presentations_status
        CHECK (presentation_status IN ('PRESENTED', 'ANSWERED', 'SKIPPED', 'INVALIDATED'))
);

CREATE INDEX idx_question_presentations_assessment_order
    ON question_presentations (assessment_id, presentation_sequence);

CREATE TABLE assessment_state_history (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL,
    transition_sequence INTEGER NOT NULL,
    from_status VARCHAR(40),
    to_status VARCHAR(40) NOT NULL,
    reason_code VARCHAR(100) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_assessment_state_history_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_state_history_sequence
        UNIQUE (assessment_id, transition_sequence),
    CONSTRAINT chk_assessment_state_history_sequence
        CHECK (transition_sequence > 0),
    CONSTRAINT chk_assessment_state_history_to_status
        CHECK (to_status IN (
            'CREATED',
            'INTAKE_IN_PROGRESS',
            'IN_PROGRESS',
            'PAUSED',
            'READY_TO_SUBMIT',
            'SUBMITTED',
            'INSUFFICIENT_INFORMATION',
            'CLINICAL_ESCALATION_REQUIRED')),
    CONSTRAINT chk_assessment_state_history_reason
        CHECK (btrim(reason_code) <> '')
);

CREATE INDEX idx_assessment_state_history_order
    ON assessment_state_history (assessment_id, transition_sequence);

CREATE TABLE assessment_domain_coverage (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL,
    domain_code VARCHAR(80) NOT NULL,
    coverage_status VARCHAR(30) NOT NULL,
    resolved_question_count INTEGER NOT NULL,
    applicable_question_count INTEGER NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_assessment_domain_coverage_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_domain_coverage_domain
        UNIQUE (assessment_id, domain_code),
    CONSTRAINT chk_assessment_domain_coverage_status
        CHECK (coverage_status IN ('NOT_ASSESSED', 'PARTIAL', 'SATISFIED_BY_POLICY', 'UNRESOLVED')),
    CONSTRAINT chk_assessment_domain_coverage_counts
        CHECK (
            resolved_question_count >= 0
            AND applicable_question_count >= 0
            AND resolved_question_count <= applicable_question_count)
);

CREATE TABLE assessment_snapshots (
    id UUID PRIMARY KEY,
    assessment_id UUID NOT NULL,
    snapshot_payload TEXT NOT NULL,
    snapshot_sha256 VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_assessment_snapshots_assessment
        FOREIGN KEY (assessment_id) REFERENCES assessments (id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_snapshots_assessment UNIQUE (assessment_id),
    CONSTRAINT chk_assessment_snapshots_payload
        CHECK (btrim(snapshot_payload) <> ''),
    CONSTRAINT chk_assessment_snapshots_sha256
        CHECK (snapshot_sha256 ~ '^[0-9a-f]{64}$')
);

CREATE OR REPLACE FUNCTION prevent_submitted_assessment_update()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.status = 'SUBMITTED' THEN
        RAISE EXCEPTION 'Submitted assessments are immutable';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_prevent_submitted_assessment_update
BEFORE UPDATE OR DELETE ON assessments
FOR EACH ROW
EXECUTE FUNCTION prevent_submitted_assessment_update();

CREATE OR REPLACE FUNCTION prevent_submitted_assessment_child_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    target_assessment_id UUID;
    submitted BOOLEAN;
BEGIN
    target_assessment_id := CASE WHEN TG_OP = 'DELETE' THEN OLD.assessment_id ELSE NEW.assessment_id END;
    SELECT status = 'SUBMITTED'
      INTO submitted
      FROM assessments
     WHERE id = target_assessment_id;
    IF COALESCE(submitted, FALSE) THEN
        RAISE EXCEPTION 'Data belonging to a submitted assessment is immutable';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_protect_submitted_responses
BEFORE INSERT OR UPDATE OR DELETE ON assessment_responses
FOR EACH ROW EXECUTE FUNCTION prevent_submitted_assessment_child_mutation();

CREATE TRIGGER trg_protect_submitted_presentations
BEFORE INSERT OR UPDATE OR DELETE ON question_presentations
FOR EACH ROW EXECUTE FUNCTION prevent_submitted_assessment_child_mutation();

CREATE TRIGGER trg_protect_submitted_decisions
BEFORE INSERT OR UPDATE OR DELETE ON routing_decisions
FOR EACH ROW EXECUTE FUNCTION prevent_submitted_assessment_child_mutation();

CREATE TRIGGER trg_protect_submitted_coverage
BEFORE INSERT OR UPDATE OR DELETE ON assessment_domain_coverage
FOR EACH ROW EXECUTE FUNCTION prevent_submitted_assessment_child_mutation();

CREATE OR REPLACE FUNCTION prevent_immutable_audit_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'Audit and snapshot records are immutable';
END;
$$;

CREATE TRIGGER trg_immutable_routing_decisions
BEFORE UPDATE OR DELETE ON routing_decisions
FOR EACH ROW EXECUTE FUNCTION prevent_immutable_audit_mutation();

CREATE TRIGGER trg_immutable_state_history
BEFORE UPDATE OR DELETE ON assessment_state_history
FOR EACH ROW EXECUTE FUNCTION prevent_immutable_audit_mutation();

CREATE TRIGGER trg_immutable_snapshots
BEFORE UPDATE OR DELETE ON assessment_snapshots
FOR EACH ROW EXECUTE FUNCTION prevent_immutable_audit_mutation();
