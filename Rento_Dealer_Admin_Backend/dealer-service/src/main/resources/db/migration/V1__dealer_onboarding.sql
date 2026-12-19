CREATE TABLE dealer_application (
    id UUID PRIMARY KEY,
    applicant_subject VARCHAR(255) NOT NULL,
    business_name VARCHAR(160) NOT NULL,
    legal_name VARCHAR(200),
    contact_name VARCHAR(160) NOT NULL,
    email VARCHAR(320) NOT NULL,
    phone_e164 VARCHAR(16) NOT NULL,
    address_line1 VARCHAR(200) NOT NULL,
    address_line2 VARCHAR(200),
    address_city VARCHAR(100) NOT NULL,
    address_district VARCHAR(100),
    address_state VARCHAR(100) NOT NULL,
    address_postal_code VARCHAR(12) NOT NULL,
    address_country_code CHAR(2) NOT NULL,
    address_latitude NUMERIC(9, 6),
    address_longitude NUMERIC(9, 6),
    branch_name VARCHAR(120),
    status VARCHAR(40) NOT NULL CHECK (status IN ('DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'CHANGES_REQUESTED', 'APPROVED', 'REJECTED')),
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_dealer_application_applicant_created
    ON dealer_application (applicant_subject, created_at DESC);
CREATE INDEX ix_dealer_application_status_created
    ON dealer_application (status, created_at DESC);

CREATE TABLE dealer_application_review (
    id UUID PRIMARY KEY,
    application_id UUID NOT NULL REFERENCES dealer_application(id),
    reviewer_subject VARCHAR(255),
    decision VARCHAR(40) NOT NULL CHECK (decision IN ('SUBMITTED', 'REVIEW_STARTED', 'APPROVED', 'REJECTED', 'CHANGES_REQUESTED')),
    reason TEXT,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_dealer_application_review_history
    ON dealer_application_review (application_id, occurred_at, id);

CREATE TABLE dealer_application_requested_change (
    review_id UUID NOT NULL REFERENCES dealer_application_review(id),
    position INTEGER NOT NULL CHECK (position >= 0),
    requested_change VARCHAR(500) NOT NULL,
    PRIMARY KEY (review_id, position)
);

CREATE TABLE dealer_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    operation VARCHAR(80) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    resource_id UUID NOT NULL REFERENCES dealer_application(id),
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (actor_subject, operation, idempotency_key)
);
