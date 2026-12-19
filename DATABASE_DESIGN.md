# RENTO — Database Design

> Client platform is React Native for Dealer and Admin. Proposed persistence/provider defaults are in `IMPLEMENTATION_APPROACH.md`; proposed does not mean approved.

> **Document status:** Logical first draft; not yet a final physical schema  
> **Database:** PostgreSQL  
> **Last updated:** 2026-12-19

## 1. Design principles

1. Exactly two services own separate schemas (`dealer` and `admin`) in one PostgreSQL database; each owns its schema and migrations.
2. No cross-schema foreign keys, joins, or direct SQL access.
3. Use UUIDs for externally referenced identifiers unless the existing repository has an established, justified convention.
4. Use `timestamptz` for instants; use `date` only for date-only business data.
5. Store monetary values as `numeric(19,4)` (or a documented currency-aware precision), never floating point. Persist ISO currency code (initially expected INR, but make currency explicit).
6. Store state codes as strings, with transition validation in the owning service. Avoid hard-coded PostgreSQL enum types where frequent lifecycle evolution would make migrations unnecessarily difficult.
7. Create migrations for every schema change. Never use production auto-DDL.
8. Store document/file bytes outside PostgreSQL (recommended private S3); store metadata and object key in the owning service schema.
9. Store immutable transaction snapshots for price/configuration terms agreed at booking.
10. Use `created_at`, `updated_at`, and audit/actor fields where appropriate. Use optimistic versioning (`version`) on records subject to concurrent updates.

## 2. Service database ownership

The approved repository layout has one PostgreSQL database and exactly two service-owned schemas.

| Service | Schema | Main data |
|---|---|---|
| `dealer-service` | `dealer` | Dealer applications/profiles/branches, bike inventory, booking requests/reservations, rentals, payment obligations/records, notifications |
| `admin-service` | `admin` | No business tables yet; Admin principal is a projection and Dealer review/payment actions operate through Dealer REST APIs |

Each service uses separate credentials and accesses only its schema. Admin calls Dealer REST APIs for Dealer-owned records. Flyway scripts are retained, but auto-run is disabled/deferred; provision both schemas and apply Dealer migrations before PostgreSQL use.

## 3. Admin identity projection

**Current implementation:** Keycloak owns credentials and realm role assignments. The `admin-service` principal projection is stateless and has no business tables in the `admin` schema yet. The following tables are a logical option for a future local identity projection, not part of the current migration set.

### 3.1 `user_account`

| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | Stable account ID |
| `subject` | VARCHAR(255) | External identity subject, if using an identity provider; unique with issuer |
| `email` | VARCHAR(320) | Nullable only if supported login method permits |
| `phone_e164` | VARCHAR(20) | Nullable only if supported login method permits |
| `status` | VARCHAR(30) | e.g. `PENDING`, `ACTIVE`, `LOCKED`, `DISABLED` |
| `created_at`, `updated_at` | TIMESTAMPTZ | Audit timestamps |

Keycloak is selected for identity. Treat its `sub` and `iss` as external identity references; where identity references are persisted, enforce uniqueness on `(issuer, subject)`. Do not store provider passwords or assume email/phone is a stable identity key.

### 3.2 `role` and `user_role`

`role(id, code UNIQUE, name)`; `user_role(user_id, role_id, assigned_at, assigned_by)`.

Initial roles: `DEALER`, `PLATFORM_ADMIN`. The dealer-to-dealer relationship/ownership mapping is maintained in Dealer Management using the account ID as an external reference; Identity does not own dealer profile data.

### 3.3 Identity considerations

- The first release has one account per dealer. Enforce the one-account rule in Dealer Management with a unique mapping to the dealer.
- Do not design the schema so that future multiple staff accounts require replacing the account model.
- Keycloak is selected as the identity provider. Persist no provider passwords. Native Authorization Code + PKCE S256 is selected; token storage is the mobile platform secure store. Local account-linking lifecycle and Admin MFA factor still need definition.

## 4. Dealer management tables

### 4.1 `dealer_application`

Suggested columns:

`id UUID PK`, `applicant_subject VARCHAR(255)` (Keycloak `sub`, not a cross-service FK), `business_name`, `legal_name`, `contact_name`, `email`, `phone_e164`, normalized address columns, `branch_name`, `status VARCHAR(40)`, `created_at`, `updated_at`, `version`.

Dealer-required fields and documents are TBD. Add fields through migrations; do not create a giant untyped JSON blob for core searchable fields.

### 4.2 `dealer`

`id UUID PK`, `application_id UUID UNIQUE` (FK to the same-service application), `primary_user_subject VARCHAR(255) UNIQUE` (external Keycloak `sub`), `display_name`, `phone_e164`, `email`, `status`, `activated_at`, `created_at`, `updated_at`, `version`.

The unique external subject enforces one dealer account per Keycloak principal. There is no cross-schema FK to Admin or an identity database.

### 4.3 `dealer_branch`

`id UUID PK`, `dealer_id UUID NOT NULL UNIQUE`, `branch_name`, `address fields`, `latitude`, `longitude`, `timezone`, `created_at`, `updated_at`.

The unique constraint on `dealer_id` enforces one branch per dealer for the current release while preserving the separate branch entity for future expansion.

### 4.4 `dealer_review`

`dealer_application_review`: `id UUID PK`, `application_id UUID` with a Dealer-schema FK, `reviewer_subject VARCHAR(255)` (external Keycloak `sub`), `decision VARCHAR(40)`, `reason TEXT`, `occurred_at`.

`dealer_application_requested_change`: one row per requested change, owned by a review ID with a position for stable order.

Append review decisions rather than overwriting prior decisions. The application row stores current status; the review table provides decision history.

**Implemented migrations:** `V1__dealer_onboarding.sql` creates application/review/requested-change/idempotency data. `V2__dealer_profile_and_branch.sql` creates the active dealer profile and single-branch records with unique constraints on the Keycloak subject and `dealer_branch.dealer_id`. All onboarding tables are owned by `dealer-service`; all relationships remain within the Dealer schema; no cross-schema foreign keys are used. No activation records are created until the document checklist and private upload/validation policy are implemented and an application can be approved.

### 4.5 Delivery configuration tables

- `delivery_area`: `id`, `dealer_id`, `name`, `area_type`, `area_definition`, `is_active`, `effective_from`, `effective_until`, timestamps.
- `delivery_charge_config`: `id`, `dealer_id`, `calculation_type`, validated configuration payload/columns, `currency`, `version`, `status`, effective dates, audit fields.

`area_definition` may be postal codes, zone IDs, a radius or a polygon. PIN-code/zone service-area representation without PostGIS is proposed for MVP; see `IMPLEMENTATION_APPROACH.md`. Prefer typed relational fields for stable query dimensions; use validated JSONB only for extensible rule parameters.

## 5. Inventory tables

### 5.1 `bike_category`

`id UUID PK`, `make`, `model`, `variant`, `category_code`, `display_name`, `is_active`, timestamps.

Whether the catalogue is platform-managed or dealer-created is TBD. If platform-managed, the Dealer inventory feature owns the canonical catalogue; dealers reference it.

**Current migration:** `Rento_Dealer_Admin_Backend/dealer-service/src/main/resources/db/migration/V3__bike_listing_drafts.sql` creates bike draft, append-only listing revision, and idempotency tables. The category catalogue and document tables are deliberately absent until their ownership, required fields, and storage/verification rules are approved.

### 5.2 `bike_listing`

One row represents one physical bike offered by a dealer.

Suggested columns:

`id UUID PK`, `dealer_id UUID`, `branch_id UUID`, `category_id UUID`, `registration_number`, `manufacture_year`, `fuel_type`, `transmission`, `engine_capacity_cc`, `odometer_km` (optional listing attribute; do not capture runtime readings), `status`, `hourly_rate`, `daily_rate`, `currency`, `advance_type`, `advance_value`, `created_at`, `updated_at`, `version`.

Constraints/indexes:
- Unique `(registration_number)` where legally/operationally appropriate; decide whether the uniqueness scope is global or per region/dealer.
- Index `(dealer_id, status)`.
- Index `(category_id, status)`.
- Index `(dealer_id, category_id, status)` for category inventory queries.
- Check `hourly_rate > 0` and `daily_rate > 0` when those modes are enabled.
- `advance_type` is limited to approved values such as `FIXED` or `PERCENTAGE`; `advance_value` must satisfy type-specific bounds (percentage range and currency amount rules).
- Store currency explicitly.

The customer books a category; the assigned `bike_listing.id` is recorded in booking/availability as an external reference. No cross-service FK is created.

Current implementation uses `dealer_id UUID` (resolved within Dealer service) and `owner_subject VARCHAR(255)` (the authenticated Keycloak `sub`) for isolation. `category_id UUID` and nullable `branch_id UUID` are external references; no cross-schema FK is created. Listings persist only as `DRAFT` in the current slice. Rates and advance values use exact `NUMERIC(19,4)` decimals; `bike_listing_revision` preserves every accepted draft version, including rate/advance changes. Registration number uniqueness is intentionally not constrained while its business scope remains undecided.

### 5.3 `bike_document`

`id UUID PK`, `bike_listing_id UUID`, `document_type`, `object_key`, `original_filename`, `content_type`, `file_size_bytes`, `document_number` (optional/restricted), `issued_at`, `expires_at`, `verification_status`, `uploaded_by`, `uploaded_at`, `updated_at`.

Use a private S3 object key, not a public URL. Keep sensitive document numbers encrypted or minimised according to security requirements. Exact document type checklist and expiry rules are TBD.

### 5.4 Category security deposit

`category_rental_policy`: `id UUID PK`, `dealer_id UUID`, `category_id UUID`, `security_deposit_amount NUMERIC(19,4)`, `currency`, `status`, `effective_from`, `effective_until`, `version`, `created_by`, `created_at`.

Use a unique/effective-date strategy to prevent ambiguous active policies for the same dealer/category/time. The deposit is category-level, not per physical bike listing.

### 5.5 Listing price/configuration history

Either use versioned rows for each effective listing price/advance policy or a dedicated `bike_listing_policy` table. Do not overwrite the only copy of the current values when old bookings need an auditable snapshot.

## 6. Booking and availability tables

**Current migration:** `Rento_Dealer_Admin_Backend/dealer-service/src/main/resources/db/migration/V4__booking_requests.sql` creates dealer-owned request records and idempotency records only. It does not create assignment, reservation, or accepted-terms tables because acceptance policies and active inventory integration are not configured. Request payload JSON is stored as a service-owned snapshot; rejection records actor, time, and reason. Customer contact/consent retention policy remains open.

### 6.1 `booking_request`

Suggested columns:

`id UUID PK`, `customer_reference` (external/future identity ID), `dealer_id UUID`, `category_id UUID`, `requested_start_at TIMESTAMPTZ`, `requested_end_at TIMESTAMPTZ`, `duration_type VARCHAR(20)`, `fulfilment_mode VARCHAR(30)`, `delivery_address_snapshot JSONB` (when applicable), `delivery_charge_snapshot NUMERIC(19,4)`, `status VARCHAR(40)`, `workflow_version`, `created_at`, `updated_at`, `version`.

No customer service currently exists in the defined scope; customer reference format/ownership is TBD.

### 6.2 `booking_assignment`

`id UUID PK`, `booking_id UUID UNIQUE`, `bike_listing_id UUID`, `assigned_by_user_id UUID`, `assigned_at`, `reservation_id UUID`, `status`.

The assigned bike ID is an external reference owned by Fleet & Inventory. the Dealer booking feature verifies it through an internal contract or maintained projection.

### 6.3 `bike_reservation`

`id UUID PK`, `bike_listing_id UUID`, `booking_id UUID`, `start_at TIMESTAMPTZ`, `end_at TIMESTAMPTZ`, `status VARCHAR(30)`, `workflow_version`, `created_at`, `updated_at`.

Critical integrity rule: prevent overlapping active reservations for the same physical bike. A possible PostgreSQL implementation uses `btree_gist` and a partial exclusion constraint, adjusted and tested against the selected status model:

```sql
CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE bike_reservation
ADD CONSTRAINT no_overlapping_active_bike_reservations
EXCLUDE USING gist (
    bike_listing_id WITH =,
    tstzrange(start_at, end_at, '[)') WITH &&
)
WHERE (status IN ('HELD', 'CONFIRMED'));
```

If temporary holds are not adopted, omit `HELD` from the active set. The proposed policy uses a 15-minute provisional reservation after dealer acceptance; pending requests do not hold inventory. Final status approval is tracked in `IMPLEMENTATION_APPROACH.md`. Application code must translate exclusion violations into a clear conflict response. Test simultaneous requests against PostgreSQL.

Use half-open ranges `[start,end)` unless approved business rules specify a turnaround buffer. Add indexes for dealer/category/time search using service-owned projections or appropriate query tables.

### 6.4 `booking_snapshot`

Persist immutable values agreed at acceptance/confirmation:
- category and assigned bike references;
- rental period and duration type;
- accepted rental rates and calculated rental amount;
- advance type/value and calculated amount;
- security deposit amount and category policy version;
- delivery mode/address/charge and delivery configuration version;
- currency, tax/fee breakdown if applicable;
- workflow/configuration version identifiers.

This can be represented as typed columns plus a validated JSON snapshot for less frequently queried detail. Do not use an opaque JSON-only record for fields needed in filtering or financial calculations.

## 7. Rental tables

**Current migration:** `Rento_Dealer_Admin_Backend/dealer-service/src/main/resources/db/migration/V5__rental_lifecycle.sql` owns the rental lifecycle, service provisioning idempotency, and handover/return idempotency. Booking, dealer, and bike UUIDs are external references with no cross-schema foreign keys. Rental creation is unique per booking. A row lock protects state transitions and the database checks required timestamps for active/completed states.

### 7.1 `rental`

`id UUID PK`, `booking_id UUID UNIQUE`, `dealer_id UUID`, `bike_listing_id UUID`, `status VARCHAR(40)`, `scheduled_start_at`, `scheduled_end_at`, `actual_start_at`, `return_reported_at`, `return_confirmed_at`, `started_by_user_id`, `return_confirmed_by_user_id`, `workflow_version`, `created_at`, `updated_at`, `version`.

`booking_id` and `bike_listing_id` are external references; no cross-service FKs.

### 7.2 `rental_fulfilment`

`id UUID PK`, `rental_id UUID`, `mode` (`CUSTOMER_PICKUP` / `DEALER_DELIVERY`), address/area snapshot, delivery charge snapshot, status, scheduled time and timestamps.

No live GPS tracking, condition capture, odometer/fuel capture or damage/late-charge records are required for this release.

## 8. Payments and settlement tables

Implemented schema is in `dealer-service` migration `V6__payment_obligations_and_offline_records.sql`: `payment_obligation`, `payment_transaction`, and `payment_idempotency_record`. It tracks `paid_amount` separately from `claimed_amount`, so a dealer-entered offline claim does not count as paid before Admin reconciliation. Booking and rental identifiers remain external references. Online attempts, refunds, and settlement tables are not enabled until provider and Finance decisions are approved.

### 8.1 `payment_obligation`

Represents an amount due, separate from an individual payment attempt.

`id UUID PK`, `booking_id UUID`, `rental_id UUID NULL`, `dealer_id UUID`, `component_type` (`ADVANCE`, `SECURITY_DEPOSIT`, `RENTAL_BALANCE`), `amount`, `currency`, `status`, `due_at`, `policy_version`, `created_at`, `updated_at`.

The payment service owns the obligation and transaction ledger; booking/rental IDs are external references.

### 8.2 `payment_transaction`

`id UUID PK`, `obligation_id UUID`, `payment_mode` (`ONLINE`, `OFFLINE`), `provider`, `provider_reference`, `amount`, `currency`, `status`, `idempotency_key`, `initiated_at`, `confirmed_at`, `recorded_by_user_id`, `offline_reference`, `failure_code`, `failure_reason`, timestamps.

Use a unique idempotency key within a defined scope. Avoid storing raw payment credentials. Provider and offline verification fields may need adjustment after gateway selection.

### 8.3 `refund`

`id UUID PK`, `payment_transaction_id UUID`, `obligation_id UUID`, `amount`, `currency`, `reason_code`, `status`, `provider_reference`, `idempotency_key`, `initiated_at`, `completed_at`, `created_by`, timestamps.

Deposit refund process/timing/mode is TBD. Do not invent deductions for damage or late return in the current scope.

### 8.4 Commission and settlement (future-ready, not finalised)

Potential tables:
- `commission_policy`: type (`FIXED` / `PERCENTAGE`), value, calculation basis code, currency where relevant, effective dates, version and status.
- `dealer_settlement`: dealer, period, gross amount, commission, adjustments, net amount, status and payout reference.
- `settlement_line`: links to source booking/payment obligations and amounts.

Create only the minimum structures required by the approved MVP. Commission percentage/fixed support is a confirmed capability; the calculation base, charge bearer, tax treatment, timing, rounding and payout process are TBD. Do not infer these rules.

## 9. Notification tables

Implemented schema is in `dealer-service` migration `V7__in_app_notifications.sql`: `notification_inbox`, `notification_delivery_attempt`, and `notification_idempotency_record`. The current delivery-attempt row records only first-party in-app persistence. External provider attempts/outbox dispatch are not active because transport, providers, consent, content and retry policy remain open.

### 9.1 `notification_outbox`

`id UUID PK`, `event_id`, `recipient_reference`, `channel`, `template_code`, `payload JSONB`, `status`, `scheduled_at`, `attempt_count`, `next_attempt_at`, `created_at`, `updated_at`.

### 9.2 `notification_delivery_attempt`

`id UUID PK`, `notification_id UUID`, `provider`, `provider_reference`, `status`, `attempted_at`, `response_code`, `safe_error_summary`.

### 9.3 `notification_template`

`id UUID PK`, `template_code`, `channel`, `locale`, `version`, `content`, `status`, `effective_from`, `effective_until`, `updated_by`, timestamps.

Do not store unnecessary message content containing sensitive user data. Consent and channel preference ownership are TBD.

## 10. Configuration, workflow and audit data

Configuration should be stored by the domain service that owns the relevant rule. A reusable logical pattern may include:

`id`, `config_key`, `version`, `status`, `effective_from`, `effective_until`, `config_schema_version`, typed values/validated JSONB, `created_by`, `approved_by`, `created_at`, `activated_at`.

For workflows, an owning service may store versioned `workflow_definition`, `workflow_state` and `workflow_transition` records if runtime configurability is required. Keep transition side effects and guard implementations in code; configuration selects only approved transitions/guards/actions. Do not allow arbitrary scripts.

Audit records should capture actor, action, entity type/ID, timestamp, correlation ID, safe before/after change summary and reason. Avoid duplicating full sensitive documents or payment data in audit payloads.

## 11. Indexing and integrity checklist

- Foreign keys only within the owning schema for relationships owned by that service.
- Unique dealer-to-primary-user mapping and unique `dealer_branch.dealer_id` for current limits.
- Index all common foreign-key and filter columns.
- Index booking by dealer, status and requested start time.
- Index bike listing by dealer/category/status.
- Index payment obligations/transactions by booking, rental, dealer and status.
- Use partial indexes for active records when query patterns justify them.
- Use exclusion constraint or equivalent transactionally safe design for overlapping physical-bike reservations.
- Use check constraints for non-negative amounts, valid ranges and supported payment component types.
- Add optimistic locking for updates that may race.
- Review query plans with realistic data before adding speculative indexes.

## 12. Migration and evolution strategy

- Use expand-and-contract migrations for changes consumed by multiple deployed service versions: add compatible schema first, deploy compatible code, backfill, switch reads/writes, then remove obsolete schema only after old code is retired.
- Never rename/drop columns in a single deploy if running instances may still use them.
- Backfill large tables in batches; avoid long locks.
- Version configuration and snapshot relevant policy values on business transactions.
- Keep API/event compatibility during rolling deployments.
- Add tests for migration from the previous released schema, not just an empty database.

## 13. Open data-model decisions

Recommended data-model choices are documented in `IMPLEMENTATION_APPROACH.md`; pending product/engineering approval.

| ID | Decision | Status |
|---|---|---|
| DB-TBD-01 | Canonical bike category catalogue ownership | Open |
| DB-TBD-02 | Exact bike and dealer fields/documents | Open |
| DB-TBD-03 | Pricing display strategy where listings in one category differ | Open |
| DB-TBD-04 | Booking hold policy and reservation status set | Open |
| DB-TBD-05 | Delivery area geometry and PostGIS requirement | Open |
| DB-TBD-06 | Payment provider metadata and offline proof fields | Open |
| DB-TBD-07 | Currency/tax/rounding rules | Open |
| DB-TBD-08 | Deposit refund lifecycle | Open |
| DB-TBD-09 | Commission/settlement schema after policy is defined | Open |
| DB-TBD-10 | Authentication/session storage model | Keycloak issuer/subject selected; live setup deferred; local account-linking, token/session persistence and recovery remain open |

