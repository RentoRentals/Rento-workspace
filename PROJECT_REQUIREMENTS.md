# RENTO — Project Requirements

> **Document status:** Initial baseline — ready for review  
> **Product scope:** Dealer and Minimal Admin mobile experiences (React Native)  
> **Launch market:** Tenkasi, Tamil Nadu, India  
> **Last updated:** 2026-12-07

## 1. Purpose

RENTO is a two-wheeler rental platform. This release establishes the dealer-facing operating platform and the minimum administrative capability needed to review and onboard dealers. The design must support the later addition of customer-facing applications, additional locations, more dealer branches, staff accounts and expanded rental operations without requiring a wholesale redesign.

## 2. Document conventions

- **Confirmed** means explicitly agreed as part of the current requirements.
- **Proposed** means an architectural or product recommendation that still needs review.
- **TBD** means a decision is intentionally open. Codex must not silently turn it into a business rule.
- Requirement IDs (for example, `ONB-001`) are stable references. Do not renumber them when requirements change; mark retired requirements as deprecated.
- These documents are living specifications. Update the relevant document whenever approved scope, behaviour, architecture, API contracts or data structures change.

## 3. Confirmed technology baseline

| Area | Baseline | Status |
|---|---|---|
| Mobile frontend | React Native (TypeScript recommended) | Confirmed platform/framework; exact release/build tooling is proposed in `IMPLEMENTATION_APPROACH.md` |
| Backend | Java + Spring Boot | Confirmed |
| Database | PostgreSQL | Confirmed |
| Overall architecture | Exactly two independently deployable Spring Boot microservices: `dealer-service` and `admin-service`; feature packages stay inside them. One PostgreSQL database with only `dealer` and `admin` schemas. | Confirmed |
| Cloud | AWS | Confirmed as target |
| API style | REST | Working baseline; detailed contract conventions in `API_SPECIFICATION.md` |

The backend has exactly two independently deployable services (`dealer-service`, `admin-service`) and one PostgreSQL database with only `dealer` and `admin` schemas. Feature domains are packages, not deployable services. Engineering defaults are listed in `IMPLEMENTATION_APPROACH.md`. Java 25, Spring Boot 4.2.x, Maven, Flyway, and Keycloak backend authentication are approved. Flyway auto-run and live Keycloak setup are disabled/deferred for now; protected APIs must fail closed until authentication is configured. Other products remain proposals unless separately approved.

## 4. Release scope

### 4.1 In scope

1. Dealer self-registration and application submission.
2. Minimal Admin mobile experience for reviewing dealer applications: approve, reject or request changes.
3. One branch and one dealer account per dealer for the initial release.
4. Dealer profile and branch information management within the agreed limits.
5. Bike category and individual bike listing/inventory management.
6. Mandatory bike-document upload before a bike listing can be submitted/published.
7. Dealer-configured hourly and daily rental prices, advance-payment rule and delivery settings.
8. Category-based booking requests.
9. Manual dealer acceptance/rejection and assignment of a specific bike at the time the dealer accepts a request.
10. Availability conflict prevention for assigned bikes.
11. Customer pickup and dealer delivery options.
12. Rental lifecycle tracking through dealer-confirmed return.
13. Online and offline payment recording/options for advance, security deposit and remaining rental amount.
14. Refundable security deposit configured per bike category and collected at booking.
15. Notification channels: in-app, SMS and WhatsApp.
16. Admin-controlled configuration foundations and auditability so supported business rules and workflow variations can evolve safely.

### 4.2 Out of scope for this release

Unless separately approved, do not implement these as part of the current release:

- Customer mobile application and customer self-service booking experience are out of scope for this MVP. Booking requests are proposed to be entered by dealers on behalf of customers; future customer mobile support must use the same backend contracts.
- Multiple branches per dealer.
- Multiple staff accounts and detailed dealer-side staff management.
- Automated approval of individual bike listings by an admin.
- Bike-condition, odometer or fuel-level capture during handover/return.
- Damage assessment, damage charges or late-return charges.
- Live GPS tracking or delivery tracking maps.
- A full-featured Admin experience beyond dealer application review and essential configuration administration.
- Final commission percentages/amounts, settlement schedule and settlement execution rules.
- Unconfirmed cancellation, refund, extension, rescheduling and no-show policies.

**Integration boundary:** Although a customer-facing channel is outside this release, booking APIs and domain contracts must allow a future customer application or approved external channel to create booking requests. The proposed source is dealer-entered requests on behalf of customers; this remains subject to approval as documented in `IMPLEMENTATION_APPROACH.md`.

## 5. Actors and access

| Actor | Responsibilities | Current-release access |
|---|---|---|
| Dealer | Register, maintain its profile, manage bikes, availability, bookings, rentals and payment records | One account per dealer |
| Platform Admin | Review dealer applications; approve, reject or request changes; manage approved platform configurations | Minimal Admin Portal |
| Customer | Future actor who searches and requests category-based rentals and makes payments | No customer-facing UI in current release; represented in contracts/data where needed |
| System/Integration | Sends notifications and receives payment-provider callbacks or future channel requests | Service-to-service only |

All Dealer and Admin experiences are mobile. Dealer and Admin screens may share one React Native app with role-based navigation (proposed); backend authorization remains authoritative. All dealer data access must be scoped to the authenticated dealer. Hiding screens in the app is not an authorization control.

## 6. Functional requirements

### 6.1 Dealer onboarding

- `ONB-001` **Confirmed:** A dealer can create and submit its own onboarding application.
- `ONB-002` **Confirmed:** A submitted application must be reviewed by a Platform Admin before the dealer becomes active.
- `ONB-003` **Confirmed:** An admin can approve, reject or request changes to an application.
- `ONB-004` **Confirmed:** Only an approved dealer can use protected dealer operating functions such as publishing bikes and managing bookings.
- `ONB-005` **Confirmed:** One branch is supported per dealer in this release.
- `ONB-006` **Confirmed:** One dealer account is supported per dealer in this release.
- `ONB-007` **TBD:** Required dealer verification documents, fields, validation rules and expiry handling must be finalised before production onboarding.
- `ONB-008` **Required design:** Store review decisions, reviewer, timestamp and reason/comments in an auditable history.
- `ONB-009` **Required design:** A change-requested application can be edited and resubmitted; the exact edit restrictions and resubmission limits are TBD.

### 6.2 Bike categories and listings

- `INV-001` **Confirmed:** Dealers can create and manage individual bike listings.
- `INV-002` **Confirmed:** Required bike documents must be supplied before a listing can be submitted/published.
- `INV-003` **Confirmed:** Individual bike listings do not require a separate admin approval.
- `INV-004` **Confirmed:** Customers book a bike category, not a specific registration-numbered bike.
- `INV-005` **Confirmed:** When accepting a booking, the dealer assigns a specific available bike belonging to the requested category.
- `INV-006` **Confirmed:** Advance payment is configured as part of each bike listing. The dealer can choose a fixed amount or a percentage.
- `INV-007` **Confirmed:** Refundable security deposit is configured per bike category.
- `INV-008` **TBD:** Exact bike fields and mandatory document types must be defined. Do not assume all document types are universally applicable; allow a configurable document checklist by vehicle/category and applicable rules.
- `INV-009` **TBD:** Define how customer-facing category display price is derived when individual listings in the same category have different prices (for example, lowest available, starting-from price or a common category price).
- `INV-010` **Required design:** Preserve a history of listing/pricing changes so changes do not silently alter an already accepted booking's agreed price.

### 6.3 Availability and bookings

- `BKG-001` **Confirmed:** Booking is category-based.
- `BKG-002` **Confirmed:** Booking duration supports both hourly and daily rentals.
- `BKG-003` **Confirmed:** Dealer manually accepts or rejects booking requests.
- `BKG-004` **Confirmed:** Dealer assigns a specific physical bike when accepting a booking.
- `BKG-005` **Required design:** The system must prevent overlapping confirmed reservations for the same physical bike.
- `BKG-006` **Required design:** Booking must retain a snapshot of the category, rental period, accepted bike, agreed price, advance rule/amount and deposit amount applicable at confirmation.
- `BKG-007` **TBD:** Booking request expiry, temporary holds, cancellation, rescheduling, extension, no-show and customer cancellation rules.
- `BKG-008` **TBD:** Exact rental start/end time semantics, grace periods, rounding and minimum/maximum duration.
- `BKG-009` **TBD:** Whether a booking request holds category capacity while awaiting dealer action. Until decided, do not promise a bike as reserved before dealer acceptance and successful confirmation conditions are met.
- `BKG-010` **Required design:** An acceptance operation must atomically validate and reserve the selected bike. Concurrent acceptance attempts must not create double bookings.

### 6.4 Pickup and delivery

- `DLV-001` **Confirmed:** Both customer pickup at the dealer and dealer delivery are supported.
- `DLV-002` **Confirmed:** Dealer can configure delivery charges and serviceable delivery areas.
- `DLV-003` **TBD:** Delivery pricing model (flat fee, distance slab, zone, minimum order or combination), service-area representation and address validation.
- `DLV-004` **TBD:** Delivery scheduling, assignment, proof of delivery and failed-delivery rules.
- `DLV-005` **Required design:** Delivery choice, charge and applicable configuration version must be snapshotted against the booking.

### 6.5 Rental operations

- `RNT-001` **Confirmed:** Rental operations must support the selected pickup mode and the lifecycle through return.
- `RNT-002` **Confirmed:** Dealer confirmation of bike return is the point after which the remaining rental payment becomes due/collectable.
- `RNT-003` **Confirmed:** Handover/return condition, odometer and fuel capture are not required in this release.
- `RNT-004` **Confirmed:** Damage and late-return charges are not required in this release.
- `RNT-005` **Required design:** Record who started the rental and who confirmed the return, with timestamps.
- `RNT-006` **TBD:** Exact operational statuses and the handling of delayed pickup, failed delivery, early return, late return and disputed returns.

### 6.6 Payments, deposits and commission

- `PAY-001` **Confirmed:** Support online and offline payment modes.
- `PAY-002` **Confirmed:** Online/offline modes apply to the advance, security deposit and remaining rental payment.
- `PAY-003` **Confirmed:** The customer pays an advance at booking rather than the complete rental amount.
- `PAY-004` **Confirmed:** Advance configuration is per bike listing and supports either a fixed amount or percentage.
- `PAY-005` **Confirmed:** A refundable security deposit is configured per bike category and collected at booking.
- `PAY-006` **Confirmed:** Remaining rental payment is collected after the dealer confirms the bike return.
- `PAY-007` **Confirmed:** RENTO commission must support fixed-amount or percentage configuration, but detailed calculation and settlement rules are deferred.
- `PAY-008` **Required design:** Keep payment status separate from booking and rental status. Track advance, deposit, balance and refund as distinct financial components/transactions.
- `PAY-009` **Required design:** Store payment mode, amount, currency, status, external reference (when applicable), actor, timestamps and reconciliation/audit metadata.
- `PAY-010` **TBD:** Payment gateway/provider, supported currencies, payment callback model, offline proof/receipt requirements, refund timing/mode, tax handling, commission calculation base, settlement ownership and payout schedule.
- `PAY-011` **Required design:** Do not mark an online payment successful solely from a mobile checkout return/deep link. Verify using trusted server-side provider confirmation/webhook and idempotent processing.
- `PAY-012` **Required design:** Do not collect or store raw card credentials or sensitive payment authentication data.

### 6.7 Notifications

- `NTF-001` **Confirmed:** Support in-app notifications, SMS and WhatsApp.
- `NTF-002` **Required design:** Notification sending must be asynchronous/retryable and must not make core booking transactions depend on a third-party channel being available.
- `NTF-003` **TBD:** Providers, templates, languages, opt-in/consent, delivery windows, retry policy and channel fallback.

### 6.8 Location and rollout

- `LOC-001` **Confirmed:** Initial launch geography is Tenkasi, Tamil Nadu, India.
- `LOC-002` **Required design:** Location and service-area rules must be data/configuration driven, not hardcoded into business logic, to support expansion to other cities.
- `LOC-003` **TBD:** Exact operational boundary (city limits, pin codes, radius or defined service zones).

## 7. Cross-cutting quality requirements

- **Extensibility:** Use clear domain boundaries, interfaces and versioned contracts. New scope should be added through local changes where possible, not broad rewrites.
- **Configurability:** Separate business policy values from code. Support versioned configuration, effective dates, audit history and controlled activation/rollback where practical.
- **Workflow evolution:** Keep workflow states and transitions centralised within the owning domain. Design for versioned workflow definitions/configuration; do not scatter status strings and transition logic across controllers, UI and services.
- **Data integrity:** Enforce critical constraints in the owning service/database, not only in the UI.
- **Security:** Enforce authentication, authorization, dealer-level data isolation, input validation, secure document access and secret management.
- **Reliability:** Use idempotency for payment callbacks and operations that may be retried. Persist notification/event work before dispatch.
- **Auditability:** Audit dealer reviews, material configuration changes, booking decisions, bike assignment, payment records and rental return confirmation.
- **Observability:** Structured logs, correlation IDs, health checks and service metrics.
- **Accessibility/usability:** Forms must provide clear validation and error feedback; responsive design is expected for supported dealer devices.

## 8. Configurability and change-management requirement

This is a **core product and development requirement**, not an optional enhancement.

1. Do not hardcode Tenkasi-specific rules, rates, delivery zones, payment amounts, commission values, notification templates or workflow transition decisions into scattered code.
2. Store configurable policy values in the database or configuration layer owned by the relevant domain service.
3. Give configurations versions, status (draft/active/retired), effective-from/effective-until dates where applicable, and audit metadata.
4. New bookings/rentals must retain snapshots of the policies and prices applied when the transaction was accepted. Later configuration changes must not rewrite historical agreements.
5. Workflow transitions must be implemented through a central workflow/policy component in each owning service. Support versioned transition definitions for changes that can safely be represented as configuration.
6. Do not build a generic workflow/BPM engine without an approved requirement. New workflow behaviour that requires new business logic may still require code, migration and deployment; keep that change local and backward-compatible where possible.
7. Every proposed scope change must include impact analysis across requirements, workflow, service ownership, APIs/events, database schema, security and tests.

## 9. Acceptance baseline

The first release is not considered functionally complete until the following end-to-end scenarios pass in an integrated test environment:

1. Dealer submits an onboarding application; admin requests changes; dealer resubmits; admin approves; dealer gains access.
2. Admin can reject an application, and the decision/reason is auditable.
3. Approved dealer creates a bike listing; submission is blocked until configured mandatory documents are present; no per-bike admin approval is required.
4. Dealer configures hourly/daily pricing, a fixed or percentage advance for a listing, and a security deposit for a category.
5. A category-based booking request can be received and reviewed by the dealer.
6. Dealer acceptance assigns a physical bike and the system rejects an overlapping reservation for that bike, including concurrent requests.
7. Dealer can reject a booking request.
8. A booking supports customer pickup or dealer delivery and preserves the applicable delivery configuration/charge.
9. Advance and security deposit can be recorded through online and offline payment flows; payment records are independently auditable.
10. Dealer confirms return; remaining amount becomes due/collectable; deposit becomes eligible for the configured refund process.
11. In-app, SMS and WhatsApp notifications can be queued and delivery outcomes recorded.
12. Dealer A cannot access or modify Dealer B's data by changing an ID or request payload.
13. A configuration change is versioned and does not change the policy snapshot on an already accepted booking.

## 10. Open decisions register

Market-informed proposed defaults for the open decisions below are consolidated in `IMPLEMENTATION_APPROACH.md`. They are recommendations only and require product-owner approval before implementation.

| ID | Decision | Status / owner |
|---|---|---|
| TBD-01 | Dealer onboarding fields and mandatory verification documents | Open — Product/Admin |
| TBD-02 | Bike fields and exact mandatory document checklist | Open — Product/Operations |
| TBD-03 | Category catalogue ownership and customer display-price calculation | Open — Product |
| TBD-04 | Booking-request expiry, temporary capacity holds and cancellation/reschedule rules | Open — Product/Operations |
| TBD-05 | Rental date/time rules, buffers, minimum/maximum durations and rounding | Open — Product/Operations |
| TBD-06 | Delivery charge calculation and service-area definition | Open — Product/Operations |
| TBD-07 | Payment gateway, offline evidence, refund process and tax treatment | Open — Finance/Engineering |
| TBD-08 | Commission calculation base, effective date and settlement/payout model | Open — Finance/Product |
| TBD-09 | Notification providers, templates, consent and retry/fallback | Open — Product/Engineering |
| TBD-10 | Authentication provider, token/session policy and account recovery | Keycloak backend JWT validation and native Authorization Code + PKCE S256 selected; native redirect URI, Admin MFA factor, token/session lifetime, provisioning and recovery remain open — Engineering/Security |
| TBD-11 | AWS deployment, API gateway, messaging and database hosting products | Open — Engineering/Operations |
| TBD-12 | Booking request source during Dealer Portal-only release | Open — Product |
| TBD-13 | Customer-facing payment sequence relative to dealer acceptance and booking confirmation | Open — Product/Finance |
| TBD-14 | Refund timing and mode for refundable security deposit | Open — Finance/Operations |

## 11. Related documents

- `BUSINESS_WORKFLOWS.md` — lifecycle states and business transitions.
- `ARCHITECTURE.md` — services, dependencies and deployment principles.
- `DATABASE_DESIGN.md` — logical data model and integrity rules.
- `API_SPECIFICATION.md` — REST contract baseline.
- `AGENTS.md` — Codex engineering and documentation rules.
