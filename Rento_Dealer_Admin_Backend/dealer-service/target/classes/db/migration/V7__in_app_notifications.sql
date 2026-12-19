CREATE TABLE notification_inbox (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    recipient_subject VARCHAR(255) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body VARCHAR(2000) NOT NULL,
    related_entity_type VARCHAR(80),
    related_entity_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    read_at TIMESTAMPTZ,
    publisher_subject VARCHAR(255) NOT NULL,
    payload_sha256 CHAR(64) NOT NULL,
    UNIQUE (event_id, recipient_subject)
);
CREATE INDEX ix_notification_inbox_recipient_created ON notification_inbox (recipient_subject, created_at DESC, id DESC);
CREATE INDEX ix_notification_inbox_recipient_unread ON notification_inbox (recipient_subject, read_at, created_at DESC);

CREATE TABLE notification_delivery_attempt (
    id UUID PRIMARY KEY,
    notification_id UUID NOT NULL REFERENCES notification_inbox(id),
    channel VARCHAR(20) NOT NULL CHECK (channel = 'IN_APP'),
    status VARCHAR(20) NOT NULL CHECK (status IN ('DELIVERED', 'FAILED')),
    attempted_at TIMESTAMPTZ NOT NULL,
    safe_error_summary VARCHAR(500),
    UNIQUE (notification_id, channel)
);

CREATE TABLE notification_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    notification_id UUID NOT NULL REFERENCES notification_inbox(id),
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (actor_subject, idempotency_key)
);
