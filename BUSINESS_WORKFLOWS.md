# RENTO — Business Workflows

> Dealer and Admin workflows are performed in React Native mobile experiences. Market-informed workflow defaults are proposed in `IMPLEMENTATION_APPROACH.md`; they require product-owner approval before implementation.

> **Document status:** Initial baseline — open decisions explicitly marked  
> **Scope:** Dealer and Minimal Admin mobile experiences  
> **Last updated:** 2026-12-07

## 1. Workflow principles

- Each workflow has one owning feature/domain inside `dealer-service` or `admin-service`. The frontend must not decide whether a transition is valid.
- A state transition must validate the current state, actor permissions, business rules and required data before committing.
- Persist the transition, actor, timestamp, reason and correlation ID where applicable.
- Use stable machine-readable state codes; display labels may change independently.
- Keep transition logic centralised in the owning domain. Avoid duplicating rules in controllers, React components or other services.
- Workflow definitions/configurations should be versionable. A running transaction must retain the workflow version under which it began where changing the rules could affect its outcome.
- New steps can be added through code and configuration where necessary. Do not assume every future workflow change can be delivered by configuration alone.

## 2. Dealer onboarding workflow

### 2.1 Actors

Dealer applicant and Platform Admin.

### 2.2 States

| State | Meaning | Allowed next states |
|---|---|---|
| `DRAFT` | Dealer has started but not submitted application | `SUBMITTED` |
| `SUBMITTED` | Application has been submitted and is awaiting review | `UNDER_REVIEW` |
| `UNDER_REVIEW` | Admin is reviewing the application | `APPROVED`, `REJECTED`, `CHANGES_REQUESTED` |
| `CHANGES_REQUESTED` | Admin has asked the dealer to correct or add information | `SUBMITTED` |
| `APPROVED` | Admin has approved the application; dealer can be activated | Terminal for onboarding version; later account suspension is a separate lifecycle |
| `REJECTED` | Application has been rejected | Re-application policy is TBD |

### 2.3 Flow

1. Dealer creates a draft application.
2. Dealer provides required details/documents and submits.
3. Backend validates completeness and moves the application to `SUBMITTED`.
4. Admin opens the application and begins review (`UNDER_REVIEW`).
5. Admin chooses one of:
   - **Approve:** record decision, reviewer and timestamp; activate dealer access.
   - **Reject:** record decision and reason; do not activate dealer access.
   - **Request changes:** record requested changes; return application to dealer for correction.
6. Dealer updates and resubmits a change-requested application. It re-enters the review queue.

### 2.4 Rules

- An unapproved dealer cannot publish bike listings or manage live bookings.
- Only an authorised admin can make the review decision.
- Application submission and each admin decision must be auditable.
- Exact dealer fields/documents, multiple-reviewer rules, rejection/re-application rules and resubmission limits are **TBD**.
- One branch and one dealer account are supported per dealer in this release. Enforce the limit in the backend/database, not just the UI.

**Current backend limitation:** Dealer persists onboarding drafts and review history; Admin exposes review APIs. Approval returns `422 ONBOARDING_DOCUMENT_POLICY_NOT_CONFIGURED` until the required document checklist and private upload/validation integration are defined. Profile and single-branch routes now require an active dealer record; no dealer is activated through the current onboarding API while this policy is unresolved. This is an implementation gap, not a change to the target workflow above.

## 3. Bike category and listing workflow

### 3.1 Domain distinction

- **Bike category:** the customer-selectable model/category (for example, a particular scooter model or motorcycle model).
- **Bike listing / physical bike:** an individual dealer-owned/rented physical unit with its own registration, documents, pricing and advance-payment configuration.
- A category can have multiple physical bike listings. A customer requests a category; the dealer selects one physical bike when accepting the request.

This distinction is required to support category booking without losing unit-level availability control.

### 3.2 Suggested listing states

| State | Meaning | Allowed next states |
|---|---|---|
| `DRAFT` | Listing is being entered | `ACTIVE`, `ARCHIVED` |
| `ACTIVE` | Listing is complete and can be considered for availability | `INACTIVE`, `MAINTENANCE`, `ARCHIVED` |
| `INACTIVE` | Dealer has temporarily withdrawn listing | `ACTIVE`, `ARCHIVED` |
| `MAINTENANCE` | Bike is unavailable for rental due to maintenance | `ACTIVE`, `ARCHIVED` |
| `ARCHIVED` | Listing is retired and cannot be used for new bookings | Terminal |

These codes are a **proposed baseline**; review before implementation. Admin approval of each bike is not part of the current scope.

**Current backend slice:** active dealers can create, list, read, and update `DRAFT` listings. The inventory feature verifies active dealer identity within `dealer-service` and scopes each query to the dealer UUID and Keycloak subject. The category endpoint is empty while catalogue ownership is open. Submission/activation fails explicitly until category and mandatory document policies plus private storage/validation are configured. This does not add a new bike workflow or approve any proposed status transitions.

### 3.3 Flow and rules

1. Dealer creates a draft physical bike listing with a category reference. The catalogue is not configured yet; the current API stores the supplied category UUID as an external reference without validating it. Category selection/creation must be completed after catalogue ownership and contents are approved.
2. Dealer enters bike attributes, rental rates and advance rule (fixed amount or percentage).
3. Dealer uploads every document required by the applicable document checklist.
4. Backend validates the listing and required document completeness.
5. On successful submission, listing becomes active without an admin approval step.
6. Dealer may deactivate, place into maintenance or archive a listing, subject to existing reservations.

Rules:
- Document types and applicability are configurable; the exact mandatory checklist is **TBD**.
- A document that has expired or is invalid should make the bike unavailable according to a configurable policy; that policy is **TBD**.
- Pricing and advance configuration changes must be versioned. Existing accepted bookings retain their snapshots.
- A listing with an accepted/active rental cannot be archived or made unavailable in a way that breaks the rental.

## 4. Availability and category-based booking workflow

**Current backend slice:** Booking & Availability accepts dealer-entered requests into `REQUESTED`, provides dealer-scoped list/read, and supports idempotent rejection. It validates only that `endAt` is later than `startAt`. Search returns `422 AVAILABILITY_POLICY_NOT_CONFIGURED`; acceptance returns `422 BOOKING_ACCEPTANCE_POLICY_NOT_CONFIGURED`. The Dealer service does not reserve bikes, estimate prices, create payment holds, or make booking snapshots until active inventory and the open business policies are configured. The calendar is currently empty because no request can be accepted into a reservation.

### 4.1 Customer request (channel-neutral)

The current release does not include a customer-facing UI. A future customer application or another approved channel can use the same API contract.

1. Customer/channel requests a category, rental start/end, rental duration mode and pickup/delivery mode.
2. Backend validates the requested period and returns eligible category availability/pricing information according to the configured rules.
3. A booking request is created for the category. At this point, it is a request awaiting dealer decision; do not describe it as a confirmed bike reservation.
4. Dealer reviews the request and selects one physical bike in that category.
5. The Booking/Availability domain atomically checks and reserves the selected physical bike.
6. If the reservation succeeds, the booking can proceed to accepted/awaiting payment confirmation according to the approved payment sequence. If it fails, the dealer must select another available bike or the request remains unresolved/rejected.

### 4.2 Suggested booking states

| State | Meaning | Allowed next states |
|---|---|---|
| `REQUESTED` | Category request created; dealer decision pending | `ACCEPTED_PENDING_PAYMENT`, `REJECTED`, `CANCELLED`, `EXPIRED` |
| `ACCEPTED_PENDING_PAYMENT` | Dealer accepted and assigned a bike; required booking-stage payments/confirmation are not complete | `CONFIRMED`, `PAYMENT_FAILED`, `CANCELLED`, `EXPIRED` |
| `PAYMENT_FAILED` | A required online payment attempt failed or confirmation is pending resolution | `ACCEPTED_PENDING_PAYMENT`, `CANCELLED`, `EXPIRED` |
| `CONFIRMED` | Booking is confirmed under the selected payment/offline-recording rules | `READY_FOR_HANDOVER`, `CANCELLED` (subject to policy) |
| `REJECTED` | Dealer rejected the request | Terminal |
| `CANCELLED` | Booking cancelled under an allowed policy | Terminal for this booking; refund workflow may remain open |
| `EXPIRED` | Booking request/hold expired under configured policy | Terminal |
| `READY_FOR_HANDOVER` | Booking is confirmed and approaching the rental start | `ACTIVE`, `CANCELLED` (subject to policy) |

The proposed state sequence is in `IMPLEMENTATION_APPROACH.md`: assignment creates a 15-minute provisional reservation, and advance plus deposit are collected before confirmation. This remains proposed pending product/finance approval. In particular, product/finance must decide whether the customer pays advance and security deposit before dealer acceptance, after dealer acceptance, or at another explicit confirmation point. The security deposit is required to be collected at booking; the implementation must clarify whether “booking” means request submission or accepted booking confirmation before enabling payment collection.

### 4.3 Booking rules

- The requested unit is a category; the assigned unit is a specific physical bike listing.
- Dealer acceptance must assign a physical bike immediately, as confirmed by Product.
- The selected bike must belong to the requested category and the dealer's inventory.
- The system must prevent overlapping accepted reservations for the same bike. Use a database-backed atomic reservation operation, not a read-then-write check in the UI.
- Use half-open time intervals `[start, end)` so one booking ending exactly when another starts does not overlap, unless a configured turnaround buffer applies.
- Turnaround/preparation buffer is **TBD** and must not be silently assumed.
- Pending category requests do not guarantee unit reservation until the dealer selects a bike and the reservation operation succeeds. Pending requests do not reserve category capacity under the proposed policy; the selected bike is atomically reserved only on dealer acceptance. This remains proposed pending approval.
- A rejected request must not retain an active bike reservation.
- Repeated accept/reject calls must be idempotent or return a conflict without duplicating side effects.
- Store accepted bike ID, category, price, advance rule/result, deposit, period, delivery selection and configuration versions as booking snapshots.

## 5. Advance, security deposit and payment workflow

### 5.1 Configurations

- **Advance:** configured per physical bike listing as either a fixed amount or percentage.
- **Security deposit:** configured per bike category as a refundable amount.
- **Payment modes:** online and offline are supported for advance, deposit and final balance.
- **Final balance:** becomes due after the dealer confirms return.
- **Commission:** support either fixed amount or percentage at a future policy level; calculation/settlement details remain deferred.

### 5.2 Payment components

Track these separately:

1. Advance payment.
2. Refundable security deposit.
3. Remaining rental balance.
4. Security-deposit refund.
5. Future commission and dealer settlement entries.

A payment component has its own amount, mode, status, timestamps and references. Do not overload booking status or rental status to represent payment state.

### 5.3 Suggested payment states

`CREATED` → `PENDING` → `SUCCEEDED` / `FAILED` / `CANCELLED` / `EXPIRED`; successful payments may later be `PARTIALLY_REFUNDED` or `REFUNDED` through a separate refund record. Offline payments need a recorded receipt/reference and an authorised actor. Exact offline evidence and verification rules are **TBD**.

### 5.4 Flow

1. Calculate advance using the listing's effective configuration and snapshot the result.
2. Calculate security deposit using the category's effective configuration and snapshot the result.
3. Collect/record both at the agreed booking stage using online or offline mode.
4. For online mode, confirm payment server-side using the provider's trusted callback/API and idempotency controls.
5. After dealer confirms bike return, calculate remaining rental balance using the accepted booking snapshot and any explicitly approved adjustments.
6. Collect/record the final balance online or offline.
7. Process the refundable security-deposit refund according to the configured refund procedure. Damage/late charges are out of scope, so do not add deduction logic in this release.

**Open:** exact payment sequence relative to dealer acceptance; provider; refund initiation/timing; tax treatment; what happens if online payment succeeds but the client times out; offline receipt requirements; commission calculation and settlement model.

## 6. Pickup and delivery workflow

### 6.1 Customer pickup

1. Booking records `CUSTOMER_PICKUP` as the fulfilment mode.
2. Dealer sees pickup details and prepares the assigned bike.
3. Dealer records handover/start of rental.
4. Rental becomes active.

### 6.2 Dealer delivery

1. Booking records `DEALER_DELIVERY`, delivery address/area and quoted delivery charge.
2. Backend validates the address against dealer's configured service areas and calculates the charge using the effective delivery configuration.
3. Dealer arranges delivery and records handover/start of rental.
4. Rental becomes active.

Delivery charges and serviceable areas are dealer-configurable. PIN-code/zone areas with flat fees are proposed in `IMPLEMENTATION_APPROACH.md`, pending approval. Scheduling/proof-of-delivery details remain open. Live vehicle tracking is out of scope.

## 7. Rental lifecycle workflow

**Current backend slice:** a trusted Booking service can provision a `SCHEDULED` rental idempotently. The dealer can list/read its rentals, record handover (`SCHEDULED` or `HANDOVER_PENDING` → `ACTIVE`), and confirm return (`ACTIVE` or `RETURN_PENDING_CONFIRMATION` → `COMPLETED`). The service records the authenticated actor and server time. It does not enforce early/late handover timing, capture condition/odometer/fuel/damage, or create payment state. Rental provisioning remains unavailable through normal flow until Booking acceptance is implemented.

### 7.1 Suggested states

| State | Meaning | Allowed next states |
|---|---|---|
| `SCHEDULED` | Confirmed booking awaiting the rental start/handover | `HANDOVER_PENDING`, `CANCELLED` (policy-controlled) |
| `HANDOVER_PENDING` | Pickup/delivery handover is being arranged | `ACTIVE`, `CANCELLED` (policy-controlled) |
| `ACTIVE` | Rental has started | `RETURN_PENDING_CONFIRMATION` |
| `RETURN_PENDING_CONFIRMATION` | Customer has returned/reported return; dealer confirmation is pending | `COMPLETED` |
| `COMPLETED` | Dealer has confirmed return; rental is complete | Terminal |

The exact events for customer pickup and dealer delivery may differ, but both must resolve to the same rental lifecycle contract. Do not implement vehicle condition, odometer, fuel, damage or late-charge capture in this release.

### 7.2 Flow

1. On/near the scheduled start, dealer marks handover completed and rental active.
2. Customer returns the bike through the agreed return process.
3. Rental enters return-pending state if a separate return event is required.
4. Dealer confirms return.
5. On confirmation, the rental becomes completed and the remaining rental balance becomes due/collectable.
6. The refundable deposit enters the refund-eligible process. Refund timing and mode are **TBD**.

### 7.3 Invariants

- A bike with an active rental cannot be assigned to another overlapping rental.
- Dealer return confirmation must be authorised and auditable.
- Duplicate return confirmation must not create duplicate balance invoices or refunds.
- Payment completion and rental completion are separate states. The rental may be operationally complete while a final payment is outstanding; this policy is **TBD** and must be explicit in implementation.

## 8. Notification workflow

The current backend slice supports idempotent in-app notification creation through a service-role-only endpoint, a recipient-scoped dealer inbox, and read state. It records in-app delivery as completed when persisted. SMS/WhatsApp dispatch, provider retries, consent, approved templates, and event transport remain open and are not claimed as implemented.

Generate domain events for significant actions, including:

- Dealer application submitted, changes requested, approved or rejected.
- Bike listing activated/deactivated (where notification is useful).
- Booking request received, accepted, rejected, confirmed or cancelled.
- Payment success/failure/recorded and refund status changed.
- Rental ready for handover, active, return confirmation and completion.

Notification service should enqueue channel deliveries for in-app, SMS and WhatsApp. Use templates and channel preferences/configuration. Persist delivery attempts and failures. Provider selection, message content, languages, consent and retry/fallback rules follow proposed defaults in `IMPLEMENTATION_APPROACH.md`; approval and operational registration are still required.

## 9. Workflow configurability and versioning

- Each owning feature defines its workflow (state codes, transition guards and side effects) in one place within the two-service layout.
- Where transitions/thresholds are safe to configure, store a versioned definition with `DRAFT`, `ACTIVE`, `RETIRED` lifecycle, effective dates and audit metadata.
- New transactions bind to the effective workflow/config version. In-flight transactions continue on their pinned version unless an explicit migration is approved.
- Configuration may choose among already implemented actions/guards; it must not execute arbitrary code or unsafe expressions.
- A genuinely new process step with new side effects requires a code change, database/API/event changes as applicable, tests and a migration plan. Keep the change bounded to the owning domain.
- Do not implement an unrestricted workflow designer/BPM engine in the first release without a separate approved scope.

## 10. Cross-workflow failure handling

- Use idempotency keys for booking acceptance, bike reservation, payment creation/callback, return confirmation and refunds.
- If a downstream action fails after a state transition, use an outbox/event retry or an explicit compensating action; do not leave partial state silently.
- Do not hold a database transaction open while calling a payment provider, SMS provider or WhatsApp provider.
- Record event IDs, correlation IDs and causation IDs where services communicate asynchronously.
- Define timeout, retry, dead-letter and manual-recovery behaviour before production deployment.

## 11. Open workflow decisions

Each item has a proposed default in `IMPLEMENTATION_APPROACH.md`; it remains unapproved until the product owner confirms it.

| ID | Decision | Status |
|---|---|---|
| WF-TBD-01 | Is advance/deposit paid before dealer decision or after acceptance? | Open |
| WF-TBD-02 | What exactly defines “booking time” for security-deposit collection? | Open |
| WF-TBD-03 | Does a pending request reserve category capacity, and for how long? | Open |
| WF-TBD-04 | Booking expiry, cancellation, reschedule, extension and no-show transitions | Open |
| WF-TBD-05 | Rental time rounding, grace period and turnaround buffer | Open |
| WF-TBD-06 | Offline payment receipt and verification process | Open |
| WF-TBD-07 | Deposit refund initiation, timing, mode and failure recovery | Open |
| WF-TBD-08 | When is rental marked complete if final balance is unpaid? | Open |
| WF-TBD-09 | Delivery scheduling, failed delivery and proof of handover | Open |

