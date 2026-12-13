CREATE TABLE conversations (
    id UUID PRIMARY KEY,
    assessment_id UUID,
    participant_reference UUID,
    status VARCHAR(30) NOT NULL,
    preferred_language VARCHAR(12) NOT NULL,
    assessment_status VARCHAR(40),
    assessment_version BIGINT,
    draft_age_months INTEGER,
    draft_district VARCHAR(120),
    draft_first_concern_age_months INTEGER,
    draft_presenting_concerns TEXT,
    active_interaction_id UUID,
    submission_reference UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    last_message_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_conversations_status
        CHECK (status IN ('INITIALIZING', 'ACTIVE', 'PAUSED', 'COMPLETED', 'CLOSED')),
    CONSTRAINT chk_conversations_language
        CHECK (preferred_language IN ('en', 'hi', 'hi-Latn')),
    CONSTRAINT chk_conversations_assessment_version
        CHECK (assessment_version IS NULL OR assessment_version >= 0),
    CONSTRAINT chk_conversations_age
        CHECK (draft_age_months IS NULL OR draft_age_months BETWEEN 0 AND 216),
    CONSTRAINT chk_conversations_first_concern_age
        CHECK (draft_first_concern_age_months IS NULL OR draft_first_concern_age_months BETWEEN 0 AND 216),
    CONSTRAINT chk_conversations_district
        CHECK (draft_district IS NULL OR btrim(draft_district) <> '')
);

CREATE UNIQUE INDEX uq_conversations_assessment
    ON conversations (assessment_id)
    WHERE assessment_id IS NOT NULL;

CREATE INDEX idx_conversations_status_updated
    ON conversations (status, updated_at);

CREATE TABLE conversation_interactions (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    client_request_id VARCHAR(128) NOT NULL,
    operation_type VARCHAR(30) NOT NULL,
    request_fingerprint CHAR(64) NOT NULL,
    status VARCHAR(30) NOT NULL,
    upstream_idempotency_key VARCHAR(128),
    upstream_assessment_reference UUID,
    upstream_request_payload TEXT,
    response_payload TEXT,
    failure_code VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_conversation_interactions_conversation
        FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE RESTRICT,
    CONSTRAINT uq_conversation_interactions_client_request UNIQUE (client_request_id),
    CONSTRAINT chk_conversation_interactions_operation
        CHECK (operation_type IN ('START', 'INTAKE', 'ANSWER', 'FREE_TEXT', 'USER_COMMAND', 'PAUSE', 'RESUME', 'SUBMIT')),
    CONSTRAINT chk_conversation_interactions_status
        CHECK (status IN ('RECEIVED', 'PROCESSING', 'APPLIED_TO_ASSESSMENT', 'COMPLETED', 'RETRYABLE_FAILURE', 'TERMINAL_FAILURE')),
    CONSTRAINT chk_conversation_interactions_fingerprint
        CHECK (request_fingerprint ~ '^[0-9a-f]{64}$'),
    CONSTRAINT chk_conversation_interactions_client_request
        CHECK (btrim(client_request_id) <> ''),
    CONSTRAINT chk_conversation_interactions_upstream_key
        CHECK (upstream_idempotency_key IS NULL OR btrim(upstream_idempotency_key) <> '')
);

ALTER TABLE conversations
    ADD CONSTRAINT fk_conversations_active_interaction
    FOREIGN KEY (active_interaction_id) REFERENCES conversation_interactions (id) ON DELETE RESTRICT;

CREATE INDEX idx_conversation_interactions_conversation_created
    ON conversation_interactions (conversation_id, created_at);

CREATE TABLE chat_messages (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    sequence_number BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    message_type VARCHAR(30) NOT NULL,
    text_content TEXT NOT NULL,
    language VARCHAR(12) NOT NULL,
    question_id VARCHAR(100),
    questionnaire_code VARCHAR(100),
    questionnaire_version INTEGER,
    interaction_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_chat_messages_conversation
        FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_chat_messages_interaction
        FOREIGN KEY (interaction_id) REFERENCES conversation_interactions (id) ON DELETE RESTRICT,
    CONSTRAINT uq_chat_messages_sequence UNIQUE (conversation_id, sequence_number),
    CONSTRAINT chk_chat_messages_sequence CHECK (sequence_number > 0),
    CONSTRAINT chk_chat_messages_role CHECK (role IN ('SYSTEM', 'ASSISTANT', 'USER')),
    CONSTRAINT chk_chat_messages_type
        CHECK (message_type IN (
            'WELCOME', 'INTAKE_QUESTION', 'INTAKE_RESPONSE', 'QUESTION', 'USER_ANSWER',
            'CLARIFICATION', 'SYSTEM_NOTICE', 'COMPLETION_NOTICE', 'USER_COMMAND')),
    CONSTRAINT chk_chat_messages_text CHECK (btrim(text_content) <> ''),
    CONSTRAINT chk_chat_messages_language CHECK (language IN ('en', 'hi', 'hi-Latn')),
    CONSTRAINT chk_chat_messages_question_reference
        CHECK (
            (question_id IS NULL AND questionnaire_code IS NULL AND questionnaire_version IS NULL)
            OR
            (question_id IS NOT NULL AND questionnaire_code IS NOT NULL AND questionnaire_version > 0)
        )
);

CREATE INDEX idx_chat_messages_conversation_order
    ON chat_messages (conversation_id, sequence_number);

CREATE INDEX idx_chat_messages_interaction
    ON chat_messages (interaction_id)
    WHERE interaction_id IS NOT NULL;
