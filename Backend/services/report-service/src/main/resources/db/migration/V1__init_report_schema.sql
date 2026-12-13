CREATE TABLE reports (
    id UUID PRIMARY KEY,
    report_reference VARCHAR(64) NOT NULL UNIQUE,
    case_id UUID NOT NULL,
    case_reference VARCHAR(64) NOT NULL,
    assessment_id UUID NOT NULL,
    submission_reference VARCHAR(128) NOT NULL,
    report_type VARCHAR(64) NOT NULL,
    report_version INTEGER NOT NULL DEFAULT 1,
    status VARCHAR(32) NOT NULL,
    storage_reference VARCHAR(512),
    file_checksum VARCHAR(64),
    file_size_bytes BIGINT,
    generated_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    error_message VARCHAR(1000),
    CONSTRAINT uq_reports_assessment_type_version UNIQUE (assessment_id, report_type, report_version)
);

CREATE INDEX idx_reports_case_id ON reports(case_id);
CREATE INDEX idx_reports_assessment_id ON reports(assessment_id);
CREATE INDEX idx_reports_status ON reports(status);
