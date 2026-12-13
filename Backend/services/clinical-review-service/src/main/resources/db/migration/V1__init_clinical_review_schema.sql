CREATE TABLE clinical_reviews (
    id UUID PRIMARY KEY,
    case_id UUID NOT NULL UNIQUE,
    assessment_id UUID NOT NULL,
    doctor_reference VARCHAR(128) NOT NULL,
    review_status VARCHAR(32) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    approved_at TIMESTAMP WITH TIME ZONE,
    approved_by VARCHAR(128),
    released_at TIMESTAMP WITH TIME ZONE,
    released_by VARCHAR(128)
);

CREATE INDEX idx_clinical_reviews_case_id ON clinical_reviews(case_id);
CREATE INDEX idx_clinical_reviews_doctor_ref ON clinical_reviews(doctor_reference);
CREATE INDEX idx_clinical_reviews_status ON clinical_reviews(review_status);

CREATE TABLE review_notes (
    id UUID PRIMARY KEY,
    review_id UUID NOT NULL REFERENCES clinical_reviews(id) ON DELETE CASCADE,
    author_reference VARCHAR(128) NOT NULL,
    note_text TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_review_notes_review_id ON review_notes(review_id);

CREATE TABLE review_decisions (
    id UUID PRIMARY KEY,
    review_id UUID NOT NULL REFERENCES clinical_reviews(id) ON DELETE CASCADE,
    decision VARCHAR(64) NOT NULL,
    reason TEXT,
    actor_reference VARCHAR(128) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_review_decisions_review_id ON review_decisions(review_id);

CREATE TABLE review_audit_events (
    id UUID PRIMARY KEY,
    review_id UUID NOT NULL,
    actor_reference VARCHAR(128) NOT NULL,
    action VARCHAR(64) NOT NULL,
    timestamp TIMESTAMP WITH TIME ZONE NOT NULL,
    metadata_json TEXT
);

CREATE INDEX idx_review_audit_events_review_id ON review_audit_events(review_id);
