ALTER TABLE chat_messages DROP CONSTRAINT chk_chat_messages_type;
ALTER TABLE chat_messages ADD CONSTRAINT chk_chat_messages_type
    CHECK (message_type IN (
        'WELCOME', 'INTAKE_QUESTION', 'INTAKE_RESPONSE', 'QUESTION', 'USER_ANSWER',
        'CLARIFICATION', 'SYSTEM_NOTICE', 'COMPLETION_NOTICE', 'USER_COMMAND',
        'CANDIDATE_PROPOSAL'));

ALTER TABLE conversation_interactions DROP CONSTRAINT chk_conversation_interactions_operation;
ALTER TABLE conversation_interactions ADD CONSTRAINT chk_conversation_interactions_operation
    CHECK (operation_type IN (
        'START', 'INTAKE', 'ANSWER', 'FREE_TEXT', 'USER_COMMAND', 'PAUSE', 'RESUME', 'SUBMIT',
        'CONFIRM_CANDIDATE', 'REJECT_CANDIDATE'));

CREATE TABLE candidate_answers (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL,
    assessment_id UUID NOT NULL,
    question_id VARCHAR(100) NOT NULL,
    questionnaire_code VARCHAR(100) NOT NULL,
    questionnaire_version INTEGER NOT NULL,
    proposed_option_code VARCHAR(200) NOT NULL,
    proposed_option_label VARCHAR(200),
    detected_language VARCHAR(12) NOT NULL,
    raw_user_text TEXT NOT NULL,
    status VARCHAR(30) NOT NULL,
    source_interaction_id UUID NOT NULL,
    confirmed_interaction_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    confirmed_at TIMESTAMPTZ,
    CONSTRAINT fk_candidate_answers_conversation
        FOREIGN KEY (conversation_id) REFERENCES conversations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_candidate_answers_source_interaction
        FOREIGN KEY (source_interaction_id) REFERENCES conversation_interactions (id) ON DELETE RESTRICT,
    CONSTRAINT fk_candidate_answers_confirmed_interaction
        FOREIGN KEY (confirmed_interaction_id) REFERENCES conversation_interactions (id) ON DELETE RESTRICT,
    CONSTRAINT chk_candidate_answers_status
        CHECK (status IN ('PENDING_CONFIRMATION', 'CONFIRMED', 'REJECTED', 'EXPIRED', 'SUPERSEDED')),
    CONSTRAINT chk_candidate_answers_language
        CHECK (detected_language IN ('en', 'hi', 'hi-Latn', 'other'))
);

CREATE INDEX idx_candidate_answers_conversation_status
    ON candidate_answers (conversation_id, status);

ALTER TABLE conversations
    ADD COLUMN active_candidate_id UUID,
    ADD CONSTRAINT fk_conversations_active_candidate
    FOREIGN KEY (active_candidate_id) REFERENCES candidate_answers (id) ON DELETE SET NULL;
