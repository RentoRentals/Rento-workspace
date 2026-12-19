CREATE TABLE payment_obligation (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL,
    rental_id UUID,
    dealer_id UUID NOT NULL,
    component_type VARCHAR(32) NOT NULL CHECK (component_type IN ('ADVANCE', 'SECURITY_DEPOSIT', 'RENTAL_BALANCE')),
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency CHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    paid_amount NUMERIC(19,4) NOT NULL DEFAULT 0 CHECK (paid_amount >= 0 AND paid_amount <= amount),
    claimed_amount NUMERIC(19,4) NOT NULL DEFAULT 0 CHECK (claimed_amount >= paid_amount AND claimed_amount <= amount),
    status VARCHAR(24) NOT NULL CHECK (status IN ('DUE', 'PARTIALLY_PAID', 'PAID')),
    created_by_subject VARCHAR(255) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (booking_id, component_type)
);
CREATE INDEX ix_payment_obligation_dealer_booking ON payment_obligation (dealer_id, booking_id, component_type);

CREATE TABLE payment_transaction (
    id UUID PRIMARY KEY,
    obligation_id UUID NOT NULL REFERENCES payment_obligation(id),
    amount NUMERIC(19,4) NOT NULL CHECK (amount > 0),
    currency CHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    mode VARCHAR(32) NOT NULL CHECK (mode IN ('OFFLINE', 'ONLINE')),
    offline_method VARCHAR(32),
    status VARCHAR(32) NOT NULL CHECK (status IN ('RECORDED_UNVERIFIED', 'SUCCEEDED', 'FAILED')),
    external_reference VARCHAR(120),
    recorded_by_subject VARCHAR(255) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    confirmed_at TIMESTAMPTZ,
    reconciled_by_subject VARCHAR(255),
    reconciliation_reason VARCHAR(2000),
    evidence_reference VARCHAR(500),
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0)
);
CREATE INDEX ix_payment_transaction_obligation_status ON payment_transaction (obligation_id, status, recorded_at DESC);
CREATE INDEX ix_payment_transaction_actor_time ON payment_transaction (recorded_by_subject, recorded_at DESC);

CREATE TABLE payment_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    operation VARCHAR(32) NOT NULL CHECK (operation IN ('create-obligation', 'offline-record', 'reconcile')),
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    resource_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (actor_subject, operation, idempotency_key)
);
