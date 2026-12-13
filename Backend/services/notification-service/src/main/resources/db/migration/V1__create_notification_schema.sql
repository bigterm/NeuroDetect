CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_user_id VARCHAR(128) NOT NULL,
    notification_type VARCHAR(64) NOT NULL,
    title VARCHAR(180) NOT NULL,
    body VARCHAR(500) NOT NULL,
    source_service VARCHAR(64) NOT NULL,
    source_event_id VARCHAR(128) NOT NULL,
    related_resource_type VARCHAR(64),
    related_resource_id VARCHAR(128),
    action_path VARCHAR(255),
    priority VARCHAR(32) NOT NULL DEFAULT 'NORMAL',
    read_at TIMESTAMPTZ,
    archived_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uk_notification_recipient_event UNIQUE (recipient_user_id, source_service, source_event_id, notification_type)
);

CREATE INDEX idx_notifications_recipient_created
    ON notifications (recipient_user_id, created_at DESC);

CREATE INDEX idx_notifications_recipient_unread
    ON notifications (recipient_user_id, read_at, archived_at);

CREATE TABLE notification_deliveries (
    id UUID PRIMARY KEY,
    notification_id UUID NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    channel VARCHAR(32) NOT NULL,
    delivery_status VARCHAR(32) NOT NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    last_attempt_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    failure_code VARCHAR(64),
    next_retry_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_notification_deliveries_status_retry
    ON notification_deliveries (delivery_status, next_retry_at);

CREATE TABLE notification_preferences (
    id UUID PRIMARY KEY,
    user_id VARCHAR(128) NOT NULL,
    notification_type VARCHAR(64) NOT NULL,
    channel VARCHAR(32) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_notification_pref_user_type_channel UNIQUE (user_id, notification_type, channel)
);

CREATE TABLE inbox_events (
    id UUID PRIMARY KEY,
    external_event_id VARCHAR(128) NOT NULL,
    producer_service VARCHAR(64) NOT NULL,
    event_type VARCHAR(128) NOT NULL,
    event_version INT NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    processing_status VARCHAR(32) NOT NULL,
    processed_at TIMESTAMPTZ,
    failure_reason VARCHAR(500),
    CONSTRAINT uk_inbox_producer_event UNIQUE (producer_service, external_event_id)
);

CREATE TABLE notification_audit (
    id UUID PRIMARY KEY,
    notification_id UUID,
    action VARCHAR(64) NOT NULL,
    actor_user_id VARCHAR(128) NOT NULL,
    event_time TIMESTAMPTZ NOT NULL,
    metadata VARCHAR(500)
);

CREATE INDEX idx_notification_audit_notification
    ON notification_audit (notification_id, event_time DESC);
