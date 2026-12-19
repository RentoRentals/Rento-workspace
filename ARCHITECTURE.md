# RENTO — Architecture

> **Document status:** Approved two-service architecture; infrastructure proposals remain subject to review  
> **Product scope:** Dealer and Minimal Admin mobile experiences  
> **Last updated:** 2026-12-19

## 1. Architecture objectives

- Deliver Dealer and minimal Admin mobile experiences in React Native, backed by Java/Spring Boot microservices, PostgreSQL, REST APIs, and AWS.
- Use independently deployable microservices with clear domain ownership.
- Keep dealer, inventory, availability, booking, rental and payment responsibilities separated.
- Support the future customer-facing application without coupling it to dealer UI implementation.
- Make approved scope changes local, traceable and backward-compatible where practical.
- Avoid premature infrastructure and generic frameworks that add complexity without a present requirement.

## 2. Confirmed baseline vs decisions still open

| Area | Confirmed | Proposed / TBD |
|---|---|---|
| Client applications | React Native mobile experiences for Dealer and Admin | Proposed single role-aware app; TypeScript; exact RN/build versions recorded in `IMPLEMENTATION_APPROACH.md` |
| Backend | Java + Spring Boot | Java 25, Spring Boot 4.2.x and Maven approved; Maven Wrapper remains proposed |
| Architecture | Exactly two deployable microservices: `dealer-service` and `admin-service` | Approved; feature packages remain within these services |
| Data | PostgreSQL, Flyway migrations selected; one database with `dealer` and `admin` schemas approved | PostgreSQL 18 and AWS RDS remain proposed; Flyway auto-run is temporarily disabled |
| Cloud | AWS | ECS/Fargate, API Gateway, private networking, CloudWatch proposed |
| Integration | REST is the baseline | SQS standard queues + DLQs and outbox proposed |
| Security | Keycloak JWT validation and server-side authorization | Live realm setup is deferred; protected APIs remain fail-closed. Redirect URI and Admin MFA factor remain open |
| Storage | Bike images/documents needed | Private S3 + short-lived presigned URLs proposed; retention/scanning policy pending |
| Payments | Online and offline flows required | Razorpay adapter proposed, pending merchant and commercial approval |

## 3. Logical system context

```mermaid
flowchart LR
    Dealer[Dealer] --> DP[React Native Dealer mobile experience]
    Admin[Platform Admin] --> AP[React Native Admin mobile experience]
    DP --> EDGE[API Entry / Gateway]
    AP --> EDGE
    FutureCustomer[Future Customer mobile app, out of current MVP] -. later .-> EDGE
    EDGE --> ADMIN[admin-service]
    EDGE --> DEALER[dealer-service]
    ADMIN -->|authenticated internal REST| DEALER
```

The diagram shows the approved two-service application layout. API Gateway is still a proposed infrastructure choice pending approval. The proposed mobile client is one React Native app with role-gated navigation and separate Dealer/Admin modules. Backend permissions must protect every operation. A separate app package is a future option if release or security needs justify it. Choose based on repository and release needs; enforce authorization in backend services in either case.

## 4. Approved deployable service boundaries

The repository contains exactly two independently deployable Spring Boot services. Dealer owns dealer management, inventory, availability/booking, rental operations, payments/settlement, delivery and notifications. Admin owns dealer review, user management, platform configuration, commission management and platform monitoring. `backend-foundation` is a shared library, not a service. Feature packages are not deployable services.

| Service | Feature ownership | API interactions |
|---|---|---|
| `dealer-service` | Dealer management, inventory, availability/booking, rental operations, payments/settlement, notifications | Owns the dealer and operational data and rules. |
| `admin-service` | User/principal projection, dealer review API, Admin payment reconciliation and other platform-admin APIs | Calls Dealer's authenticated internal REST routes for Dealer-owned review and payment records. |

Admin configuration, commission and monitoring functionality must remain inside `admin-service`; implement only the documented capabilities and do not add another deployable service.

### 4.1 Boundary guidance

- Keep Booking and Availability together initially because assigning a physical bike and reserving it must be atomic from the booking domain's perspective. Split only when operational or scaling evidence justifies it.
- Commission support belongs in Payments & Settlement, but its calculation base and settlement workflow remain deferred.
- Dealer review APIs belong to `admin-service`; Dealer owns onboarding records and applies changes through authenticated internal REST. Authentication is enforced at both service boundaries.
- Keep reporting/monitoring APIs inside `admin-service` or the owning service. The two-service count is fixed unless the product owner changes it.
- If the repository already contains working services, inspect them first. Preserve sound boundaries and document any deviation rather than replacing existing code without evidence.

## 5. Data ownership and database strategy

1. Each service owns its tables in the approved `dealer` or `admin` schema. A service is the only writer for its owned tables.
2. A service must not query another service's schema directly or create cross-schema foreign keys.
3. Cross-service references are IDs validated through APIs/events; projections/read models may store replicated display fields with clear ownership and refresh rules.
4. The approved deployment uses one PostgreSQL database with exactly two schemas: `dealer` and `admin`. Each service uses its own credentials and schema selection. This does not permit shared-table access.
5. The booking/availability feature in `dealer-service` is authoritative for reservations and overlapping-time prevention.
6. Use Flyway migrations per service; auto-run is temporarily disabled by owner request. Never rely on Hibernate auto-DDL in production.

## 6. Service communication

### 6.1 Synchronous

Use REST for user-driven request/response operations and validations requiring an immediate result. Internal APIs must have timeouts, bounded retries (only where safe), authentication and correlation IDs.

The Admin service forwards authorized review and payment-reconciliation operations to Dealer over internal REST APIs. Dealer feature packages call local application services and repositories inside the Dealer process. No service accesses tables from the other schema.

Avoid long synchronous chains. If multiple downstream actions are required, consider an event/outbox workflow.

### 6.2 Asynchronous

Use domain events for side effects and eventual-consistency workflows such as notifications, payment status updates, dealer activation coordination and reporting projections.

**Amazon SQS standard queues with dead-letter queues are proposed** for asynchronous work; assume at-least-once delivery, duplicates, and possible reordering, and make consumers idempotent. Keep event schemas independent of SQS. See `IMPLEMENTATION_APPROACH.md`; pending approval.

### 6.3 Event standards

Each event should include:

- `eventId`, `eventType`, `eventVersion`, `occurredAt`.
- `producer`, `correlationId`, `causationId`.
- Aggregate/business identifier and minimal payload needed by consumers.
- No secrets, payment credentials or unnecessary personal data.

Consumers must be idempotent. Use an outbox pattern for reliable publication of events resulting from database changes. Maintain backward compatibility or publish a new event version for breaking changes.

## 7. Critical domain design decisions

### 7.1 Category booking with physical-bike assignment

A customer requests a category and time window. The dealer selects a specific physical bike when accepting. The Dealer booking/availability feature owns the reservation operation and must atomically reject conflicting assignments. Use PostgreSQL range/exclusion constraints or an equivalent transactional locking design. Do not implement availability as “query then insert” without concurrency protection.

### 7.2 Time model

Persist timestamps as timezone-aware instants (PostgreSQL `timestamptz`) and store the applicable business timezone/configuration for display and business-calendar rules. India currently uses `Asia/Kolkata`, but do not scatter literal timezone assumptions through code. Proposed interval and duration rules are in `IMPLEMENTATION_APPROACH.md`; pending product sign-off.

### 7.3 Pricing snapshots

Pricing and policy changes apply to future transactions according to effective dates. A booking must snapshot applicable rental price, advance calculation, category security deposit, delivery charge, policy versions and commission basis (when defined). Later edits must not retroactively change an accepted booking.

### 7.4 Payment boundaries

The Dealer payments/settlement feature owns payment records and provider integration. Booking and rental features request obligations through internal APIs/events and consume status updates. Payment state remains separate from booking/rental state. Online success must be verified server-to-server or by authenticated provider webhook; browser redirects are not proof.

### 7.5 File/document storage

**Recommendation:** Store file bytes in private Amazon S3 and metadata/status in the owning Dealer feature package. Use short-lived presigned URLs for upload/download, validate file type/size, scan files where appropriate, and never expose public bucket objects by default. Exact retention, malware scanning and required document checklist are TBD.

## 8. Configurability and workflow evolution

This architecture must be easy to evolve when the scope or process changes.

- Business configuration is owned by the service whose domain uses it; avoid a central shared database that every service reads directly.
- Store configuration as typed, validated, versioned records with lifecycle (`DRAFT`, `ACTIVE`, `RETIRED`), effective dates and audit history.
- Admin Portal configuration actions must call owning-service APIs. Do not allow the UI to write configuration tables directly.
- Use policy interfaces/strategies for variable rules such as advance calculation, delivery fee calculation and future commission calculation. Implement only approved strategies; avoid arbitrary code execution or user-provided expressions.
- Keep workflow transition decisions in a central workflow component in each service. A small versioned transition/configuration model can enable safe variations; do not scatter `if` statements and status strings across the codebase.
- Pin workflow/config versions to in-flight transactions where changing a rule could change their meaning.
- Do not add a generic BPMN/workflow engine unless approved requirements justify it. New steps with new side effects may need code and migrations; the goal is bounded change, not “zero code changes for every future feature.”
- Use feature flags for controlled rollout of optional capabilities. Feature flags do not replace authorization or data migrations.

## 9. Security architecture

- Authenticate all dealer/admin users. Keycloak is selected as the OIDC issuer. Spring Security validates issuer, audience, signature and token timestamps; `realm_access.roles` maps to the supported Dealer/Admin authorities. The mobile client uses Authorization Code + PKCE S256 in the system browser and stores tokens in platform secure storage. The Admin role must be gated by a role-conditioned MFA flow; the factor remains open. See `IMPLEMENTATION_APPROACH.md`, ADR-001 and ADR-003.
- Enforce role- and dealer-scoped access in backend services. Never trust a `dealerId` submitted by the browser as the caller's identity.
- Admin actions must be separately authorised and audited.
- Use least-privilege service identities and AWS IAM roles; do not embed cloud credentials in source or frontend bundles.
- Store secrets in a managed secret store; redact tokens, personal data and payment identifiers from logs.
- Validate all input and uploaded files. Apply request size/rate limits at the edge.
- Encrypt data in transit and at rest. Define retention and deletion policies before production.
- Keep payment card/bank credentials with the payment provider; store provider references and permitted metadata only.

### Dealer inventory feature

The inventory feature package owns bike listing drafts in the `dealer` schema. It scopes reads and writes by active dealer ID and validated Keycloak subject. Dealer features share one service boundary; neither service accesses the other schema.

The first implemented slice supports listing draft create/read/list/update. It does not activate bikes. Category and branch IDs remain external UUID references without cross-service FKs, and the category endpoint stays empty until catalogue ownership/contents are approved. Bike activation, documents, category deposit policy, maintenance, and booking conflict rules remain blocked by unresolved policy/provider decisions.

### Dealer booking/availability feature

The booking/availability feature package owns its request tables in the Dealer schema and resolves active dealer identity within `dealer-service`. The implemented slice stores dealer-entered requests, list/read access, and idempotent rejection. It does not query another service's tables. Availability search and acceptance remain blocked because Fleet has no active inventory/catalogue and the interval, pricing, and payment-hold policies are unresolved. The current calendar has no accepted reservations and returns an empty block list.

### Dealer rental feature

The rental feature package owns its tables in the Dealer schema. Only the authenticated `BOOKING_SERVICE` role can provision a scheduled rental from an accepted booking payload; dealer IDs and bike IDs remain external references. Dealer operations resolve the caller's active dealer within `dealer-service` and are scoped to that dealer. Handover and return confirmation lock and update one rental row and use persisted idempotency keys. Return completion does not mark payment successful or create a balance amount; the Booking snapshot and Payments integration are not available yet.

## 10. AWS deployment target

AWS is confirmed as the target cloud. ECS/Fargate, API Gateway, RDS, S3, Secrets Manager, and CloudWatch are proposed; see `IMPLEMENTATION_APPROACH.md`.

**Candidate deployment baseline (recommendation):**
- Containerise Spring Boot services; distribute the React Native client through Android and iOS application channels.
- Evaluate Amazon ECS with Fargate for a lower-operations starting point; compare with EKS only if Kubernetes-specific needs or team capability justify it.
- Evaluate Amazon RDS for PostgreSQL.
- Use private S3 buckets for bike images and documents.
- Use an Application Load Balancer or API Gateway as the public entry point based on routing, throttling, auth and operational needs.
- Use CloudWatch for initial logs/metrics; define distributed tracing and alerting requirements.
- Use AWS-native messaging or RabbitMQ after the messaging decision is made.
- Separate development, test/staging and production environments; keep infrastructure configuration version-controlled.

These are recommendations, not implementation instructions until deployment choices are approved.

## 11. Frontend architecture

- React Native app with separate Dealer and Admin navigation/modules (single role-aware app proposed; approval status is in `IMPLEMENTATION_APPROACH.md`).
- Share the design system, typed API client, form validation and auth handling; keep role-specific modules separate.
- Backend is authoritative for permissions, workflow transitions, pricing and availability.
- Use server-provided states and permitted actions; do not duplicate workflow rules in screens.
- Keep API calls behind typed client/service modules; never embed provider secrets or business rules in components.
- TypeScript is the proposed language; confirm pinned versions and native build workflow at project setup.
- Dealer requests must not expose another dealer's records, even if route IDs or API payloads are manipulated.

## 12. Observability and reliability

- Structured application logs with service name, environment, trace/correlation ID and safe business identifiers.
- Distributed traces across synchronous calls and event consumers.
- Health/readiness endpoints and metrics for request latency, error rates, DB pools, queue depth, notification failures and payment callback failures.
- Use retries with backoff and dead-letter/manual recovery for asynchronous processing.
- Apply idempotency to booking acceptance/reservation, payment creation/callbacks, refunds and rental return confirmation.
- Do not keep DB transactions open while calling external providers.

## 13. Testing strategy

- Unit tests for domain rules and workflow transitions.
- Integration tests with real PostgreSQL behaviour for migrations, transaction boundaries and reservation overlap constraints.
- API/contract tests for service-to-service REST and events.
- Security tests for role and dealer data isolation.
- End-to-end tests for onboarding, listing, booking, payment, pickup/delivery and return.
- Concurrency tests for simultaneous assignment of the same physical bike.
- Failure/retry tests for payment webhooks and notification delivery.

## 14. Architecture decision records

Maintain an `architecture/decisions/` directory (or equivalent) for ADRs. Each ADR should include: title, status, context, decision, alternatives, consequences, migration/rollback approach and date. Record decisions such as service boundaries, messaging technology, gateway, auth, database topology, payment provider and deployment platform.

## 15. Open architecture decisions

The recommendation register is in `IMPLEMENTATION_APPROACH.md`; status is proposed, not approved, unless explicitly marked confirmed.

| ID | Decision | Current status |
|---|---|---|
| ADR-TBD-01 | Exact service boundaries after repository inspection | Resolved by the approved two-service layout; see ADR-007 |
| ADR-TBD-02 | Authentication provider and JWT/OIDC/session details | Provider, backend validation, and mobile OIDC flow resolved by ADR-001/ADR-003; redirect URI, Admin MFA factor, token/session lifetimes, provisioning, and recovery remain open |
| ADR-TBD-03 | API gateway / ingress product | Open |
| ADR-TBD-04 | Messaging product and event delivery semantics | Open |
| ADR-TBD-05 | AWS compute: ECS/Fargate vs EKS | Open |
| ADR-TBD-06 | PostgreSQL hosting and service database/schema topology | One database and two schemas (`dealer`, `admin`) approved; hosting remains open |
| ADR-TBD-07 | Migration tool and Java build tool | Maven and Flyway selected; Flyway auto-run temporarily disabled |
| ADR-TBD-08 | S3 upload scanning, retention and access design | Open |
| ADR-TBD-09 | Payment gateway and payment callback model | Open |
| ADR-TBD-10 | Frontend TypeScript and state/data-fetching libraries | Open |

