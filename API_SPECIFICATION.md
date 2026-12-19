# RENTO — API Specification

> **Client platform:** Current Dealer and Admin clients are React Native mobile experiences. The current MVP has no web frontend or customer app. Proposed provider and workflow defaults are in `IMPLEMENTATION_APPROACH.md`; approval status remains explicit there.

> **Document status:** Initial REST contract outline; endpoint details and schemas require implementation review  
> **Base path:** `/api/v1` (public Dealer/Admin APIs)  
> **Last updated:** 2026-12-19

## 1. API principles

- REST/JSON is the baseline for synchronous APIs.
- Public APIs are served by exactly two services: Dealer owns dealer/operational APIs; Admin owns Admin APIs. Admin calls Dealer over authenticated internal REST for Dealer-owned review/payment records.
- The feature/domain that owns a resource remains its source of truth.
- Use explicit request/response DTOs; never expose persistence entities directly.
- Use consistent validation and error formats.
- Apply backend authorization and dealer scoping to every dealer operation.
- Use pagination, filtering and sorting on collection endpoints.
- Use idempotency keys for operations that may be retried or create financial/booking side effects.
- Version public contracts; additive changes are preferred. Breaking changes require a new version or a documented migration/deprecation period.
- Publish OpenAPI specifications and contract tests for every service.

## 2. Common conventions

### 2.1 Headers

| Header | Purpose |
|---|---|
| `Authorization: Bearer <token>` | Keycloak access token; backend validates issuer, audience, signature and timestamps, then authorizes the Keycloak realm roles |
| `Content-Type: application/json` | JSON request body |
| `X-Correlation-ID` | End-to-end trace/correlation; generate if absent |
| `Idempotency-Key` | Required on designated create/financial/decision operations |
| `If-Match` / version field | Optional optimistic concurrency on mutable resources |

Do not accept a dealer ID as proof of identity. Derive dealer scope from the authenticated principal and verify resource ownership in the service.

### 2.2 Success response pattern

Use the resource itself for simple operations. For paged collections, use a consistent shape such as:

```json
{
  "items": [],
  "page": 0,
  "size": 20,
  "totalItems": 0,
  "totalPages": 0
}
```

### 2.3 Error response pattern

```json
{
  "type": "https://rento.example/errors/validation-failed",
  "title": "Validation failed",
  "status": 400,
  "code": "VALIDATION_FAILED",
  "detail": "One or more fields are invalid.",
  "correlationId": "2f7c...",
  "fieldErrors": [
    { "field": "dailyRate", "code": "MUST_BE_POSITIVE", "message": "Daily rate must be greater than zero." }
  ]
}
```

The domain name in `type` is illustrative and must be replaced before release. Do not return stack traces, SQL, secrets or internal service topology.

### 2.4 Common status codes

- `200` successful read/update/action with response.
- `201` resource created.
- `202` accepted for asynchronous processing.
- `204` successful operation with no response body.
- `400` malformed/invalid request.
- `401` unauthenticated.
- `403` authenticated but not authorised.
- `404` resource does not exist or is not visible to caller.
- `409` state conflict, duplicate or availability conflict.
- `422` semantically invalid business request, if adopted consistently.
- `429` rate limited.
- `500` unexpected server failure.
- `502`/`503` downstream dependency unavailable.

## 3. Authentication and account APIs

Keycloak is selected as the OIDC identity provider; live realm setup is currently deferred, and protected APIs remain fail-closed. Native clients use Authorization Code + PKCE S256 through the system browser; no embedded client secret, implicit flow, password grant, or WebView sign-in is used. The backend is a JWT resource server and does not proxy login, refresh, or logout. The realm template defines `DEALER` and `PLATFORM_ADMIN` roles and an API-audience client scope. A role-conditioned MFA requirement applies to `PLATFORM_ADMIN`, but its factor is pending selection. Account provisioning/recovery and token/session lifetimes remain open. Realm roles are read from `realm_access.roles`; only the authenticated token subject establishes the caller identity.

| Method | Endpoint | Purpose | Access |
|---|---|---|---|
| `GET` | `/api/v1/me` | Current token subject and recognized roles; granular permissions and Dealer context are currently empty | Authenticated |

The Keycloak mobile client obtains tokens directly from the identity provider and stores them in platform secure storage. The API does not issue or refresh credentials. The Admin service currently returns no Dealer ID or application status; that context needs an approved Dealer API/projection before it can be added. The exact app redirect URI must be registered in the realm and React Native app before login can be end-to-end tested.

## 4. Dealer Management APIs

### 4.1 Dealer application — Dealer role

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/dealer-applications/me` | Create a draft for the authenticated applicant |
| `GET` | `/dealer-applications/me` | Get current dealer user's application |
| `PATCH` | `/dealer-applications/me` | Update draft/change-requested application |
| `POST` | `/dealer-applications/me/submit` | Submit application for review |
| `GET` | `/dealers/me` | Get approved dealer profile |
| `PATCH` | `/dealers/me` | Update permitted dealer profile fields |
| `GET` | `/dealers/me/branch` | Get the dealer's single branch |
| `PUT` | `/dealers/me/branch` | Create/update the single branch |

### 4.2 Dealer application review — Admin role

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/admin/dealer-applications` | List/filter review queue |
| `GET` | `/admin/dealer-applications/{applicationId}` | Get application and review history |
| `POST` | `/admin/dealer-applications/{applicationId}/start-review` | Move submitted application into review |
| `POST` | `/admin/dealer-applications/{applicationId}/approve` | Approve and activate dealer |
| `POST` | `/admin/dealer-applications/{applicationId}/reject` | Reject with reason |
| `POST` | `/admin/dealer-applications/{applicationId}/request-changes` | Request changes with details |

All admin review operations must be audited and idempotent where appropriate. A repeat decision against a terminal/currently changed state should return `409` rather than silently overriding history.

The Dealer service persists onboarding records; the Admin service exposes review APIs and forwards decisions to Dealer. Final approval currently returns `422 ONBOARDING_DOCUMENT_POLICY_NOT_CONFIGURED`: the required onboarding document checklist and private upload integration are not yet defined, so the service must not activate a dealer without them. Dealer profile and single-branch APIs are implemented for already-activated Dealer records; new activation remains blocked until that onboarding policy is configured.

Dealer feature packages use active dealer state from the owning Dealer service. The internal contract remains at `Rento_Dealer_Admin_Backend/dealer-service/src/main/resources/contracts/dealer-eligibility.openapi.yaml`; it is not part of the mobile API. Admin review and payment reconciliation use Dealer's authenticated internal APIs while preserving the Admin public routes.

Dealer profile and branch routes derive their owner from the Keycloak subject and require an active Dealer Management record. Profile/branch `GET` responses return a strong `ETag` containing the record version. `If-Match` is optional on writes; when supplied, a stale version returns `412`. `PUT /dealers/me/branch` creates the one branch (`201`) or replaces it (`200`). A database uniqueness constraint on `dealer_branch.dealer_id` remains the final one-branch guard. Null values in a profile merge-patch are treated as omitted; fields cannot currently be cleared to null.

## 5. Fleet & Inventory APIs

| Method | Endpoint | Purpose | Access |
|---|---|---|---|
| `GET` | `/bike-categories` | Read active categories | Authenticated/future customer |
| `GET` | `/dealer/bikes` | List dealer's physical bike listings | Dealer |
| `POST` | `/dealer/bikes` | Create draft listing | Dealer |
| `GET` | `/dealer/bikes/{bikeId}` | Get listing | Owning dealer |
| `PATCH` | `/dealer/bikes/{bikeId}` | Update draft/listing | Owning dealer |
| `POST` | `/dealer/bikes/{bikeId}/documents` | Create document-upload metadata / initiate upload | Owning dealer |
| `POST` | `/dealer/bikes/{bikeId}/submit` | Validate mandatory details/documents and activate | Owning dealer |
| `POST` | `/dealer/bikes/{bikeId}/deactivate` | Deactivate listing | Owning dealer |
| `POST` | `/dealer/bikes/{bikeId}/maintenance` | Mark unavailable for maintenance | Owning dealer |
| `GET` | `/dealer/bike-categories/{categoryId}/rental-policy` | Get category deposit policy | Owning dealer |
| `PUT` | `/dealer/bike-categories/{categoryId}/rental-policy` | Configure category security deposit | Owning dealer |

The current Fleet & Inventory module implements dealer-scoped bike draft creation, read/list, and draft update. Bike creation is idempotent. It accepts the contract's base attributes, stores rates as `NUMERIC(19,4)`/`BigDecimal`, and rejects non-empty category-specific `attributes` until an approved category field policy exists. Dealer identity is resolved through the Dealer feature’s internal API using the validated caller token. Inventory scopes records by dealer UUID and token subject within `dealer-service`.

The active category catalogue is not configured and `/bike-categories` currently returns an empty page. Draft listing records store `categoryId` and optional `branchId` as external UUID references without cross-service foreign keys; category/branch ownership must be verified before activation. Bike submit returns `422 BIKE_ACTIVATION_POLICY_NOT_CONFIGURED`; checklist lookup returns `422 BIKE_DOCUMENT_CHECKLIST_NOT_CONFIGURED`; document upload/completion returns `422 PRIVATE_BIKE_DOCUMENT_UPLOAD_NOT_CONFIGURED`. No files or fake upload URLs are created. Rental policy and maintenance routes remain blocked by explicit `422` responses until the catalogue, deposit policy, and maintenance/reservation rules are approved.

### 5.1 Example bike listing request

```json
{
  "categoryId": "8f3a...",
  "registrationNumber": "TNXX0000",
  "manufactureYear": 2025,
  "fuelType": "PETROL",
  "transmission": "AUTOMATIC",
  "hourlyRate": 120.00,
  "dailyRate": 650.00,
  "currency": "INR",
  "advancePayment": {
    "type": "PERCENTAGE",
    "value": 20
  }
}
```

Example values are illustrative only. Exact bike fields, document checklist and pricing rules remain TBD. Submission must fail if the applicable mandatory documents are missing or invalid. There is no admin approval step for an individual bike listing.

## 6. Availability and Booking APIs

### 6.1 Availability

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/availability/categories` | Search category availability for a period and fulfilment option |
| `GET` | `/availability/bikes` | Dealer-side view of physical bike availability |
| `GET` | `/dealer/availability/calendar` | Dealer availability calendar/filter |

Query parameters should include `categoryId`, `startAt`, `endAt`, `durationType`, `fulfilmentMode` and relevant location/address input. Exact response price aggregation and availability semantics are TBD.

**Current backend slice:** the Dealer service booking/availability feature owns these records and migrations in the `dealer` schema. Dealer users can create idempotent `REQUESTED` records, list/read their own requests, and reject a request with an idempotent decision. Time windows must have `endAt > startAt`; no rental duration, boundary, turnaround, price, or payment rule is inferred. Dealer identity is resolved within the Dealer service. The availability search returns `422 AVAILABILITY_POLICY_NOT_CONFIGURED` because the Dealer inventory feature has no active inventory/catalogue. The calendar returns an empty block list because this slice cannot accept or reserve a bike. Acceptance returns `422 BOOKING_ACCEPTANCE_POLICY_NOT_CONFIGURED` until active inventory, interval, pricing, and payment-hold policies are approved. No booking reservation or accepted-terms snapshot is created in this slice.

### 6.2 Booking requests and dealer decisions

| Method | Endpoint | Purpose | Access |
|---|---|---|---|
| `POST` | `/dealer/booking-requests` | Create dealer-entered category-based request | Dealer |
| `GET` | `/dealer/booking-requests` | List dealer booking requests | Dealer |
| `GET` | `/dealer/booking-requests/{bookingId}` | Booking details | Owning dealer |
| `POST` | `/dealer/booking-requests/{bookingId}/accept` | Accept and assign a specific bike immediately | Owning dealer |
| `POST` | `/dealer/booking-requests/{bookingId}/reject` | Reject with optional reason | Owning dealer |
| `GET` | `/dealer/bookings/{bookingId}` | Get permitted booking details | Owning dealer |

### 6.3 Planned accept request

```json
{
  "bikeListingId": "7b21...",
  "expectedVersion": 3
}
```

The Dealer service booking feature must atomically validate the bike and interval, create the reservation, and update the booking decision in one transaction. If a concurrent request has already reserved the bike, return `409 AVAILABILITY_CONFLICT` and do not partially accept the booking. This behavior is not implemented until the required inventory and policy decisions are approved.

### 6.4 Example category booking request

```json
{
  "categoryId": "8f3a...",
  "startAt": "2027-01-10T09:00:00+05:30",
  "endAt": "2027-01-10T18:00:00+05:30",
  "durationType": "HOURLY",
  "fulfilmentMode": "DEALER_DELIVERY",
  "customer": {"displayName": "Example Customer", "contactPhone": "+919876543210"}
}
```

The API does not accept a dealer ID; it derives the dealer from the authenticated token. Customer self-service is outside the current release. Customer contact and consent retention policy remains pending product approval.

## 7. Rental Operations APIs

Rental Operations is a Dealer feature package with tables in the `dealer` schema. The current implementation provisions a `SCHEDULED` rental only through its internal endpoint, requires a `BOOKING_SERVICE` token role, and accepts Booking/Dealer/Bike IDs as external references. Dealer apps can list/read their own rentals, record handover to start an `ACTIVE` rental, and confirm return to complete it. Handover and return are idempotent and record the authenticated Keycloak subject and server timestamp. Dealer identity is resolved within the Dealer service before local database work.

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/dealer/rentals` | List dealer rentals |
| `GET` | `/dealer/rentals/{rentalId}` | Rental detail |
| `POST` | `/dealer/rentals/{rentalId}/handover` | Record handover and activate rental |
| `POST` | `/dealer/rentals/{rentalId}/confirm-return` | Confirm return and complete rental |

Request bodies must include idempotency keys where duplicate execution could create financial or operational side effects. Return confirmation does not set payment state or create a balance obligation; that integration awaits an accepted booking snapshot and Payments service. No condition/odometer/fuel/damage/late-charge fields are accepted or captured in the current release.

## 8. Payments & Settlement APIs

Implemented routes are under `/api/v1` or the service-only `/internal/v1` prefix. The internal obligation endpoint accepts only `BOOKING_SERVICE` or `RENTAL_SERVICE`. Dealer offline records remain `RECORDED_UNVERIFIED` until the `PLATFORM_ADMIN` reconciliation endpoint verifies or rejects the claim. Online attempt, provider callback and refund endpoints currently return `422` with an explicit configuration/policy error and create no payment state. See `Rento_Dealer_Admin_Backend/RENTO_MVP_API_CONTRACT.yaml` for the exact request and response shapes.

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/payment-obligations` | Create an obligation from an authorised domain-service request |
| `GET` | `/bookings/{bookingId}/payment-summary` | Read advance/deposit/balance summary for authorised party |
| `POST` | `/payment-obligations/{obligationId}/online-attempts` | Initiate online payment |
| `POST` | `/payment-obligations/{obligationId}/offline-records` | Record offline payment with reference/actor/evidence as defined |
| `POST` | `/payments/provider-callbacks/{provider}` | Receive authenticated provider webhook/callback |
| `POST` | `/refunds` | Initiate authorised refund |
| `GET` | `/dealer/payments` | Dealer payment transaction history |

The exact public/customer payment endpoints and provider model depend on the chosen payment gateway. Internal service-to-service payment obligation APIs must not be exposed as unrestricted public APIs.

### 8.1 Example offline payment record

```json
{
  "amount": 2500.00,
  "currency": "INR",
  "componentType": "ADVANCE",
  "paymentMode": "OFFLINE",
  "offlineReference": "RECEIPT-12345",
  "notes": "Payment recorded at dealer counter"
}
```

The example does not define who may verify an offline payment or what evidence is mandatory; those rules remain TBD. Use `Idempotency-Key` and record the authenticated actor.

### 8.2 Commission configuration

Future admin-only routes may manage a fixed or percentage commission policy. Do not expose commission configuration or settlement endpoints until the calculation base, permissions, effective dates and settlement workflow are approved.

## 9. Delivery configuration APIs

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/dealer/delivery-configuration` | Read current delivery areas and charges |
| `PUT` | `/dealer/delivery-configuration` | Create a new version of delivery configuration |
| `POST` | `/delivery/quote` | Validate service area and calculate a delivery quote |

PIN-code/zone service areas and flat fees per area are proposed. See `IMPLEMENTATION_APPROACH.md`; pending product approval. Updates should create a new version/effective period instead of silently rewriting an existing booking's delivery charge.

## 10. Notifications APIs

Implemented routes: `POST /internal/v1/notifications` (requires `NOTIFICATION_PUBLISHER` and an idempotency key), `GET /api/v1/dealer/notifications`, and `POST /api/v1/dealer/notifications/{notificationId}/read`. Recipients are scoped to the authenticated Keycloak subject. This slice persists in-app notifications only; SMS/WhatsApp delivery and domain-event wiring are not enabled.

Notification creation should normally be triggered by internal domain events. Admin/test operations may use protected internal endpoints, but the UI should not directly call SMS/WhatsApp providers.

Potential read route:

`GET /dealer/notifications` — list current dealer's in-app notifications with pagination and read status.

SMS and WhatsApp providers are selected behind Notification Service adapters. Provider webhooks and delivery receipts must be authenticated and idempotent.

## 11. API security requirements

- Dealer endpoints scope every resource to the authenticated dealer on the server.
- Admin endpoints require an explicit platform-admin permission.
- Service-to-service APIs use authenticated service identities; do not reuse dealer tokens as internal credentials.
- Validate body, path, query and uploaded-file metadata.
- Apply rate limits to login, public/future booking, upload initiation and payment endpoints.
- Use short-lived signed upload/download URLs; do not accept arbitrary object keys from clients without ownership validation.
- Never log authorization headers, secrets, full payment data or sensitive document contents.

## 12. Contract evolution

- Keep OpenAPI files under version control, ideally near the owning service or in a contracts directory.
- Add optional response fields without breaking existing consumers.
- For a breaking change, introduce a new API version or a documented compatibility window and migration plan.
- Avoid reusing a field for a different meaning.
- Version asynchronous event schemas separately from REST APIs.
- Generate or validate clients from OpenAPI where useful, but keep generated code clearly separated from hand-maintained code.
- Contract changes must update API docs, consumer tests and relevant `AGENTS.md`/architecture decisions.

## 13. Open API decisions

Recommended defaults are consolidated in `IMPLEMENTATION_APPROACH.md`. The decisions below remain pending until approved; do not infer final contracts from examples.

| ID | Decision | Status |
|---|---|---|
| API-TBD-01 | Authentication/login protocol and token headers | Keycloak bearer JWT validation, realm role claim, and native Authorization Code + PKCE S256 flow resolved; native redirect URI, Admin MFA factor, account provisioning and recovery remain open |
| API-TBD-02 | Booking request source for current release | Open |
| API-TBD-03 | Exact bike fields and document upload protocol | Open |
| API-TBD-04 | Availability query response and category display price | Open |
| API-TBD-05 | Booking payment sequence and confirmation criteria | Open |
| API-TBD-06 | Payment gateway routes, callbacks and provider fields | Open |
| API-TBD-07 | Offline payment verification/evidence contract | Open |
| API-TBD-08 | Delivery quote calculation and area representation | Open |
| API-TBD-09 | Cancellation, extension and refund endpoints/policies | Open |
| API-TBD-10 | Commission/settlement APIs after finance rules are defined | Deferred |

