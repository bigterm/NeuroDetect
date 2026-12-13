CREATE TABLE message_threads (
    id UUID PRIMARY KEY,
    case_id UUID NOT NULL,
    child_id UUID,
    case_reference VARCHAR(64),
    thread_type VARCHAR(48) NOT NULL DEFAULT 'DOCTOR_CAREGIVER',
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_by_user_id VARCHAR(128) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    last_message_at TIMESTAMPTZ,
    last_message_preview VARCHAR(160),
    closed_at TIMESTAMPTZ,
    closed_reason VARCHAR(255),
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX uk_active_case_thread
    ON message_threads (case_id, thread_type)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_threads_case_id ON message_threads (case_id);
CREATE INDEX idx_threads_last_message ON message_threads (last_message_at DESC NULLS LAST);

CREATE TABLE thread_participants (
    id UUID PRIMARY KEY,
    thread_id UUID NOT NULL REFERENCES message_threads(id) ON DELETE CASCADE,
    user_id VARCHAR(128) NOT NULL,
    participant_role VARCHAR(32) NOT NULL,
    display_name VARCHAR(160),
    joined_at TIMESTAMPTZ NOT NULL,
    access_revoked_at TIMESTAMPTZ,
    last_read_message_id UUID,
    last_read_at TIMESTAMPTZ,
    CONSTRAINT uk_thread_participant UNIQUE (thread_id, user_id)
);

CREATE INDEX idx_participants_user ON thread_participants (user_id, access_revoked_at);

CREATE TABLE messages (
    id UUID PRIMARY KEY,
    thread_id UUID NOT NULL REFERENCES message_threads(id) ON DELETE CASCADE,
    sender_user_id VARCHAR(128) NOT NULL,
    sender_role VARCHAR(32) NOT NULL,
    message_type VARCHAR(32) NOT NULL DEFAULT 'TEXT',
    body VARCHAR(2000) NOT NULL,
    client_message_id VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'SENT',
    reply_to_message_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    edited_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_message_client_idempotency UNIQUE (thread_id, sender_user_id, client_message_id)
);

CREATE INDEX idx_messages_thread_created ON messages (thread_id, created_at ASC);

CREATE TABLE message_audit (
    id UUID PRIMARY KEY,
    thread_id UUID NOT NULL,
    message_id UUID,
    action VARCHAR(64) NOT NULL,
    actor_user_id VARCHAR(128) NOT NULL,
    timestamp TIMESTAMPTZ NOT NULL,
    correlation_id VARCHAR(128),
    event_metadata VARCHAR(500)
);

CREATE INDEX idx_message_audit_thread ON message_audit (thread_id, timestamp DESC);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    event_type VARCHAR(128) NOT NULL,
    aggregate_id VARCHAR(128) NOT NULL,
    payload_json TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    attempt_count INT NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMPTZ,
    last_error VARCHAR(500)
);

CREATE INDEX idx_outbox_pending ON outbox_events (published_at, next_retry_at);
