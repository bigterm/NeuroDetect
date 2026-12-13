CREATE TABLE screening_results (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL,
    scoring_version VARCHAR(64) NOT NULL,
    score NUMERIC(5,2),
    interpretation VARCHAR(120) NOT NULL,
    clinical_summary TEXT,
    domain_scores_json TEXT,
    clinician_review_status VARCHAR(40) NOT NULL DEFAULT 'UNREVIEWED',
    completed_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_screening_results_session
        FOREIGN KEY (session_id) REFERENCES assessments (id) ON DELETE CASCADE,
    CONSTRAINT uq_screening_results_session
        UNIQUE (session_id),
    CONSTRAINT chk_screening_results_clinician_status
        CHECK (clinician_review_status IN ('UNREVIEWED', 'PENDING_CLINICAL_REVIEW', 'REVIEWED', 'AMENDED'))
);

CREATE INDEX idx_screening_results_session
    ON screening_results (session_id);

CREATE TABLE doctor_screening_reviews (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL,
    doctor_reference VARCHAR(128) NOT NULL,
    doctor_name VARCHAR(200),
    clinical_notes TEXT NOT NULL,
    review_decision VARCHAR(50) NOT NULL,
    reviewed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_doctor_screening_reviews_session
        FOREIGN KEY (session_id) REFERENCES assessments (id) ON DELETE CASCADE,
    CONSTRAINT chk_doctor_screening_reviews_decision
        CHECK (review_decision IN ('CONFIRMED_SCREENING', 'FURTHER_EVALUATION_NEEDED', 'INCONCLUSIVE', 'DRAFT_SAVED'))
);

CREATE INDEX idx_doctor_screening_reviews_session
    ON doctor_screening_reviews (session_id);
