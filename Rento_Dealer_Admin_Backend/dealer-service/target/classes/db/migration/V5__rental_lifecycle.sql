CREATE TABLE rental (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL UNIQUE,
    dealer_id UUID NOT NULL,
    bike_id UUID NOT NULL,
    status VARCHAR(40) NOT NULL CHECK (status IN ('SCHEDULED', 'HANDOVER_PENDING', 'ACTIVE', 'RETURN_PENDING_CONFIRMATION', 'COMPLETED')),
    fulfilment_mode VARCHAR(32) NOT NULL CHECK (fulfilment_mode IN ('CUSTOMER_PICKUP', 'DEALER_DELIVERY')),
    scheduled_start_at TIMESTAMPTZ NOT NULL,
    scheduled_end_at TIMESTAMPTZ NOT NULL,
    actual_start_at TIMESTAMPTZ,
    started_by_subject VARCHAR(255),
    return_confirmed_at TIMESTAMPTZ,
    return_confirmed_by_subject VARCHAR(255),
    provisioned_by_subject VARCHAR(255) NOT NULL,
    provision_request_sha256 CHAR(64) NOT NULL,
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CHECK (scheduled_end_at > scheduled_start_at),
    CHECK (status NOT IN ('ACTIVE', 'RETURN_PENDING_CONFIRMATION', 'COMPLETED') OR (actual_start_at IS NOT NULL AND started_by_subject IS NOT NULL)),
    CHECK (status <> 'COMPLETED' OR (return_confirmed_at IS NOT NULL AND return_confirmed_by_subject IS NOT NULL))
);

CREATE INDEX ix_rental_dealer_created ON rental (dealer_id, created_at DESC, id DESC);
CREATE INDEX ix_rental_dealer_status ON rental (dealer_id, status, created_at DESC);

CREATE TABLE rental_provision_idempotency (
    actor_subject VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    rental_id UUID NOT NULL REFERENCES rental(id),
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (actor_subject, idempotency_key)
);

CREATE TABLE rental_operation_idempotency (
    rental_id UUID NOT NULL REFERENCES rental(id),
    operation VARCHAR(32) NOT NULL CHECK (operation IN ('handover', 'confirm-return')),
    actor_subject VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (rental_id, operation, actor_subject, idempotency_key)
);
