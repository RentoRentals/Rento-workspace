-- dealer management feature
CREATE TABLE IF NOT EXISTS dealer_application (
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
    status VARCHAR(40) NOT NULL,
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_dealer_application_applicant_created ON dealer_application (applicant_subject, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_dealer_application_status_created ON dealer_application (status, created_at DESC);
CREATE TABLE IF NOT EXISTS dealer_application_review (
    id UUID PRIMARY KEY,
    application_id UUID NOT NULL REFERENCES dealer_application(id),
    reviewer_subject VARCHAR(255),
    decision VARCHAR(40) NOT NULL,
    reason TEXT,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_dealer_application_review_history ON dealer_application_review (application_id, occurred_at, id);
CREATE TABLE IF NOT EXISTS dealer_application_requested_change (
    review_id UUID NOT NULL REFERENCES dealer_application_review(id),
    position INTEGER NOT NULL,
    requested_change VARCHAR(500) NOT NULL,
    PRIMARY KEY (review_id, position)
);
CREATE TABLE IF NOT EXISTS dealer_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    operation VARCHAR(80) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    resource_id UUID NOT NULL REFERENCES dealer_application(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (actor_subject, operation, idempotency_key)
);
CREATE TABLE IF NOT EXISTS dealer (
    id UUID PRIMARY KEY,
    application_id UUID NOT NULL UNIQUE REFERENCES dealer_application(id),
    primary_user_subject VARCHAR(255) NOT NULL UNIQUE,
    display_name VARCHAR(160) NOT NULL,
    phone_e164 VARCHAR(16) NOT NULL,
    email VARCHAR(320) NOT NULL,
    status VARCHAR(20) NOT NULL,
    activated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS dealer_branch (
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
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version INTEGER NOT NULL DEFAULT 0
);

-- inventory management feature
CREATE TABLE IF NOT EXISTS bike_listing (
    id UUID PRIMARY KEY,
    dealer_id UUID NOT NULL,
    owner_subject VARCHAR(255) NOT NULL,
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
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_bike_listing_owner_created ON bike_listing (dealer_id, owner_subject, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS ix_bike_listing_owner_category_status ON bike_listing (dealer_id, owner_subject, category_id, status);
CREATE TABLE IF NOT EXISTS bike_listing_revision (
    id UUID PRIMARY KEY,
    bike_listing_id UUID NOT NULL REFERENCES bike_listing(id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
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
    recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (bike_listing_id, version)
);
CREATE TABLE IF NOT EXISTS fleet_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    operation VARCHAR(80) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    bike_id UUID NOT NULL REFERENCES bike_listing(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (actor_subject, operation, idempotency_key)
);

-- booking and availability feature
CREATE TABLE IF NOT EXISTS booking_request (
    id UUID PRIMARY KEY,
    dealer_id UUID NOT NULL,
    owner_subject VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('REQUESTED', 'REJECTED')),
    request_payload TEXT NOT NULL,
    rejection_reason VARCHAR(2000),
    rejected_by_subject VARCHAR(255),
    rejected_at TIMESTAMP WITH TIME ZONE,
    version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CHECK (status <> 'REJECTED' OR (version >= 1 AND rejected_by_subject IS NOT NULL AND rejected_at IS NOT NULL))
);
CREATE INDEX IF NOT EXISTS ix_booking_request_dealer_created ON booking_request (dealer_id, owner_subject, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS ix_booking_request_dealer_status ON booking_request (dealer_id, owner_subject, status, created_at DESC);
CREATE TABLE IF NOT EXISTS booking_idempotency_record (
    actor_subject VARCHAR(255) NOT NULL,
    operation VARCHAR(32) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    booking_id UUID NOT NULL REFERENCES booking_request(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (actor_subject, operation, idempotency_key)
);

-- rental operations feature
CREATE TABLE IF NOT EXISTS rental (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL UNIQUE,
    dealer_id UUID NOT NULL,
    bike_id UUID NOT NULL,
    status VARCHAR(40) NOT NULL,
    fulfilment_mode VARCHAR(32) NOT NULL,
    scheduled_start_at TIMESTAMP WITH TIME ZONE NOT NULL,
    scheduled_end_at TIMESTAMP WITH TIME ZONE NOT NULL,
    actual_start_at TIMESTAMP WITH TIME ZONE,
    started_by_subject VARCHAR(255),
    return_confirmed_at TIMESTAMP WITH TIME ZONE,
    return_confirmed_by_subject VARCHAR(255),
    provisioned_by_subject VARCHAR(255) NOT NULL,
    provision_request_sha256 CHAR(64) NOT NULL,
    version INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_rental_dealer_created ON rental (dealer_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS ix_rental_dealer_status ON rental (dealer_id, status, created_at DESC);
CREATE TABLE IF NOT EXISTS rental_provision_idempotency (
    actor_subject VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    rental_id UUID NOT NULL REFERENCES rental(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (actor_subject, idempotency_key)
);
CREATE TABLE IF NOT EXISTS rental_operation_idempotency (
    rental_id UUID NOT NULL REFERENCES rental(id),
    operation VARCHAR(32) NOT NULL,
    actor_subject VARCHAR(255) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_sha256 CHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (rental_id, operation, actor_subject, idempotency_key)
);

-- payments and settlement feature
CREATE TABLE IF NOT EXISTS payment_obligation (
 id UUID PRIMARY KEY, booking_id UUID NOT NULL, rental_id UUID, dealer_id UUID NOT NULL,
 component_type VARCHAR(32) NOT NULL, amount NUMERIC(19,4) NOT NULL, currency CHAR(3) NOT NULL,
 paid_amount NUMERIC(19,4) NOT NULL DEFAULT 0, claimed_amount NUMERIC(19,4) NOT NULL DEFAULT 0,
 status VARCHAR(24) NOT NULL, created_by_subject VARCHAR(255) NOT NULL, request_sha256 CHAR(64) NOT NULL,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL, updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
 UNIQUE (booking_id, component_type));
CREATE TABLE IF NOT EXISTS payment_transaction (
 id UUID PRIMARY KEY, obligation_id UUID NOT NULL REFERENCES payment_obligation(id), amount NUMERIC(19,4) NOT NULL,
 currency CHAR(3) NOT NULL, mode VARCHAR(32) NOT NULL, offline_method VARCHAR(32), status VARCHAR(32) NOT NULL,
 external_reference VARCHAR(120), recorded_by_subject VARCHAR(255) NOT NULL, recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
 confirmed_at TIMESTAMP WITH TIME ZONE, reconciled_by_subject VARCHAR(255), reconciliation_reason VARCHAR(2000),
 evidence_reference VARCHAR(500), version INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS payment_idempotency_record (
 actor_subject VARCHAR(255) NOT NULL, operation VARCHAR(32) NOT NULL, idempotency_key VARCHAR(128) NOT NULL,
 request_sha256 CHAR(64) NOT NULL, resource_id UUID NOT NULL, created_at TIMESTAMP WITH TIME ZONE NOT NULL,
 PRIMARY KEY (actor_subject, operation, idempotency_key));

-- notification management feature
CREATE TABLE IF NOT EXISTS notification_inbox (
 id UUID PRIMARY KEY, event_id UUID NOT NULL, recipient_subject VARCHAR(255) NOT NULL, title VARCHAR(200) NOT NULL,
 body VARCHAR(2000) NOT NULL, related_entity_type VARCHAR(80), related_entity_id UUID,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL, read_at TIMESTAMP WITH TIME ZONE,
 publisher_subject VARCHAR(255) NOT NULL, payload_sha256 CHAR(64) NOT NULL, UNIQUE (event_id, recipient_subject));
CREATE TABLE IF NOT EXISTS notification_delivery_attempt (
 id UUID PRIMARY KEY, notification_id UUID NOT NULL REFERENCES notification_inbox(id), channel VARCHAR(20) NOT NULL,
 status VARCHAR(20) NOT NULL, attempted_at TIMESTAMP WITH TIME ZONE NOT NULL, safe_error_summary VARCHAR(500),
 UNIQUE (notification_id, channel));
CREATE TABLE IF NOT EXISTS notification_idempotency_record (
 actor_subject VARCHAR(255) NOT NULL, idempotency_key VARCHAR(128) NOT NULL, request_sha256 CHAR(64) NOT NULL,
 notification_id UUID NOT NULL REFERENCES notification_inbox(id), created_at TIMESTAMP WITH TIME ZONE NOT NULL,
 PRIMARY KEY (actor_subject, idempotency_key));
