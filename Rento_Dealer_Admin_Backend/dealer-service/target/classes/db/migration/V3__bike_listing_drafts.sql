CREATE TABLE bike_listing (
    id UUID PRIMARY KEY,
    dealer_id UUID NOT NULL,
    owner_subject VARCHAR(255) NOT NULL,
    category_id UUID NOT NULL,
    branch_id UUID,
    registration_number VARCHAR(32) NOT NULL,
    manufacture_year INTEGER CHECK (manufacture_year IS NULL OR manufacture_year BETWEEN 1950 AND 2100),
    fuel_type VARCHAR(80),
    transmission VARCHAR(80),
    hourly_rate NUMERIC(19, 4) NOT NULL CHECK (hourly_rate > 0),
    daily_rate NUMERIC(19, 4) NOT NULL CHECK (daily_rate > 0),
    currency CHAR(3) NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    advance_type VARCHAR(20) NOT NULL CHECK (advance_type IN ('FIXED', 'PERCENTAGE')),
    advance_value NUMERIC(19, 4) NOT NULL CHECK (advance_value > 0),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE', 'MAINTENANCE', 'ARCHIVED')),
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_bike_listing_owner_created
    ON bike_listing (dealer_id, owner_subject, created_at DESC, id DESC);
CREATE INDEX ix_bike_listing_owner_category_status
    ON bike_listing (dealer_id, owner_subject, category_id, status);

CREATE TABLE bike_listing_revision (
    id UUID PRIMARY KEY,
    bike_listing_id UUID NOT NULL REFERENCES bike_listing(id) ON DELETE CASCADE,
    version INTEGER NOT NULL CHECK (version >= 0),
    category_id UUID NOT NULL,
    branch_id UUID,
    registration_number VARCHAR(32) NOT NULL,
    manufacture_year INTEGER,
    fuel_type VARCHAR(80),
    transmission VARCHAR(80),
    hourly_rate NUMERIC(19, 4) NOT NULL,
    daily_rate NUMERIC(19, 4) NOT NULL,
    currency CHAR(3) NOT NULL,
    advance_type VARCHAR(20) NOT NULL,
    advance_value NUMERIC(19, 4) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    UNIQUE (bike_listing_id, version)
);

CREATE TABLE fleet_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    operation VARCHAR(80) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    bike_id UUID NOT NULL REFERENCES bike_listing(id),
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (actor_subject, operation, idempotency_key)
);
