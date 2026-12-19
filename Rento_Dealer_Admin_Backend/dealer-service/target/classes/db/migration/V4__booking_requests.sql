CREATE TABLE booking_request (
    id UUID PRIMARY KEY,
    dealer_id UUID NOT NULL,
    owner_subject VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('REQUESTED', 'REJECTED')),
    request_payload TEXT NOT NULL,
    rejection_reason VARCHAR(2000),
    rejected_by_subject VARCHAR(255),
    rejected_at TIMESTAMPTZ,
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (status <> 'REJECTED' OR (version >= 1 AND rejected_by_subject IS NOT NULL AND rejected_at IS NOT NULL))
);

CREATE INDEX ix_booking_request_dealer_created
    ON booking_request (dealer_id, owner_subject, created_at DESC, id DESC);
CREATE INDEX ix_booking_request_dealer_status
    ON booking_request (dealer_id, owner_subject, status, created_at DESC);

CREATE TABLE booking_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    operation VARCHAR(32) NOT NULL CHECK (operation IN ('create', 'reject')),
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    booking_id UUID NOT NULL REFERENCES booking_request(id),
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (actor_subject, operation, idempotency_key)
);
