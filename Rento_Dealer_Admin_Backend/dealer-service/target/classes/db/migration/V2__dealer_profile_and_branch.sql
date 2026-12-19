CREATE TABLE dealer (
    id UUID PRIMARY KEY,
    application_id UUID NOT NULL UNIQUE REFERENCES dealer_application(id),
    primary_user_subject VARCHAR(255) NOT NULL UNIQUE,
    display_name VARCHAR(160) NOT NULL,
    phone_e164 VARCHAR(16) NOT NULL,
    email VARCHAR(320) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    activated_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE TABLE dealer_branch (
    id UUID PRIMARY KEY,
    dealer_id UUID NOT NULL UNIQUE REFERENCES dealer(id),
    name VARCHAR(160) NOT NULL,
    address_line1 VARCHAR(200) NOT NULL,
    address_line2 VARCHAR(200),
    address_city VARCHAR(100) NOT NULL,
    address_district VARCHAR(100),
    address_state VARCHAR(100) NOT NULL,
    address_postal_code VARCHAR(12) NOT NULL,
    address_country_code CHAR(2) NOT NULL,
    address_latitude NUMERIC(9, 6),
    address_longitude NUMERIC(9, 6),
    phone_e164 VARCHAR(16) NOT NULL,
    timezone VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX ix_dealer_status ON dealer (status);
