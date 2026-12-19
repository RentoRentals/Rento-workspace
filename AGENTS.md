# AGENTS.md — Codex Instructions for RENTO

These instructions apply to all Codex work in this repository. They are intended to keep the project consistent, secure, testable and easy to evolve as RENTO's scope changes.

## 1. Product and technology context

- Product: RENTO two-wheeler rental platform.
- Current release scope: Dealer and Platform Admin mobile experiences (React Native). Customer self-service mobile app is outside this MVP.
- Initial launch geography: Tenkasi, Tamil Nadu, India. Never hardcode this as the permanent platform boundary.
- Confirmed baseline: React Native mobile client(s), Java + Spring Boot, PostgreSQL, AWS target, REST APIs, and exactly two independently deployable backend microservices: `dealer-service` and `admin-service`. They use one PostgreSQL database with only the `dealer` and `admin` schemas. `backend-foundation` is a shared library, not a service. The current MVP includes Dealer and Admin mobile experiences only. See `IMPLEMENTATION_APPROACH.md` for proposed defaults and unresolved approvals. `FRONTEND_AGENT_INSTRUCTIONS.md` and `BACKEND_AGENT_INSTRUCTIONS.md` are role-specific supplements to this file.
- Java 25, Spring Boot 4.2.x, Maven, Flyway, and Keycloak were approved. Flyway auto-run and live Keycloak setup are currently disabled/deferred by owner request; keep protected APIs fail-closed. Other proposals remain unapproved unless explicitly approved.
- Do not replace the confirmed stack with Angular, a modular monolith or another database unless the user explicitly changes the decision.

## 2. Source-of-truth documents

Before implementing a feature or changing architecture, read the relevant documents:

- `IMPLEMENTATION_APPROACH.md`
- `BACKEND_AGENT_INSTRUCTIONS.md` or `FRONTEND_AGENT_INSTRUCTIONS.md` for the relevant role
- `PROJECT_REQUIREMENTS.md`
- `BUSINESS_WORKFLOWS.md`
- `ARCHITECTURE.md`
- `DATABASE_DESIGN.md`
- `API_SPECIFICATION.md`
- This `AGENTS.md`

The documents are living specifications. Confirmed requirements are binding. Proposed recommendations are not approved decisions. `TBD` items must not be silently invented.

If code and documents disagree:
1. Inspect the implementation and tests to understand the current behaviour.
2. Identify whether the code is an intentional approved deviation, an undocumented change or a defect.
3. Do not blindly overwrite working code or silently rewrite the specification.
4. Report the discrepancy and recommend the smallest safe reconciliation. If the user has authorised implementation, update code and the affected documentation together.

## 3. Mandatory work approach

### 3.1 Inspect before editing

- Inspect repository structure, existing services, package/build files, migrations, tests, CI and deployment configuration before proposing changes.
- Identify which parts already exist and work. Reuse and extend good existing code.
- Do not recreate a service, table, component or endpoint just because it is not where you expected it to be.
- Check working-tree status and avoid overwriting unrelated user changes.

### 3.2 Plan before implementation

For any task affecting multiple files, services, APIs or database structures:
1. Summarise the requested behaviour and affected requirements.
2. Identify impacted services, APIs, events, tables, permissions, tests and documents.
3. List assumptions and unresolved decisions.
4. Propose a small implementation sequence.
5. Implement only the scope authorised by the user.

For analysis-only tasks, do not modify files. Explicitly report findings and evidence from the repository.

### 3.3 Implement incrementally

- Work in small, reviewable changes.
- Do not attempt to implement the whole platform in one prompt or one large change set.
- Complete one vertical slice/service capability at a time, with tests.
- Do not introduce unrelated refactors, broad renames or dependency upgrades during feature work.
- Preserve backward compatibility unless a breaking change is explicitly approved and planned.

## 4. Architecture and service boundaries

- Maintain exactly two deployable services: Dealer owns dealer management, inventory, availability/booking, rental, payments/settlement, delivery, and notification features; Admin owns dealer review, user, platform configuration, commission, and monitoring features. Feature packages are not services.
- Each service owns its tables, rules, and migrations in its own schema. Admin calls Dealer APIs for Dealer-owned records.
- Use the single PostgreSQL database only through the caller service's schema. No cross-schema SQL, joins, or foreign keys.
- Communicate through documented REST contracts or versioned domain events.
- Avoid creating tiny services without a domain or operational reason. Avoid merging service responsibilities just to reduce file count without documenting the trade-off.
- Keep controllers thin. Put business rules in application/domain services and persistence logic in repositories/adapters.
- Keep external provider integration behind adapters/interfaces so providers can be changed without rewriting domain logic.
- Do not make the frontend the source of truth for permissions, prices, availability or workflow transitions.

## 5. Extensibility and scope-change resilience

This is a core engineering requirement.

- Avoid hardcoding location names, city boundaries, rental prices, commission values, deposit amounts, delivery zones, notification text, payment providers or business thresholds.
- Separate business policy from orchestration and persistence. Use explicit policy interfaces/strategies for genuinely variable calculations.
- Store configurable values as typed, validated, versioned configuration with effective dates and audit history where appropriate.
- Keep configuration owned by the domain service that uses it. Do not create a shared database table that every service reads directly.
- Snapshot the configuration/pricing terms used by an accepted booking. Later configuration updates must not rewrite historical transactions.
- Centralise workflow transition validation within the owning service. Do not scatter status comparisons across controllers, React components and unrelated services.
- Support versioned workflow/configuration definitions for safe, approved variations. Configuration may select only implemented and validated guards/actions; never execute arbitrary code or raw scripts from configuration.
- Do not build a generic BPM engine, rules engine or plugin framework unless an approved requirement justifies it.
- Design new endpoints and events for additive evolution. Do not overload existing fields with new meanings.
- Prefer feature flags for controlled rollout, but never use a feature flag as a substitute for authorization, data migration or correct domain modelling.

When implementing a scope change, provide a change-impact summary covering: requirements, workflows, service ownership, REST/events, database/migrations, authorization, UI, tests, deployment/rollback and affected documents.

## 6. Domain-specific invariants

### 6.1 Dealer onboarding

- Dealer self-registration is allowed, but dealer operational access requires Admin approval.
- Admin can approve, reject or request changes.
- Record reviewer, decision, timestamp and reason/history.
- Initial limit: one branch and one dealer account per dealer. Enforce server-side and in the owning database.

### 6.2 Bike listings and inventory

- Customers request a bike category; a dealer assigns a specific physical bike when accepting the booking.
- Each physical bike listing has its own details/documents and advance-payment configuration.
- Mandatory applicable documents must be present before the listing becomes active.
- No Admin approval is required for an individual bike listing in the current release.
- Security deposit is configured per dealer/category.
- Never assume the category catalogue, exact document checklist or category display-price rule; these are TBD until decided.

### 6.3 Availability and bookings

- The Booking & Availability domain is authoritative for reservations.
- Dealer acceptance must assign a physical bike immediately and atomically reserve it.
- Prevent overlapping active reservations in the database/transaction boundary. A UI availability check alone is insufficient.
- Make accept/reject/reservation operations idempotent or safely reject duplicates.
- Persist a snapshot of accepted price, advance, deposit, delivery charge, time window and relevant configuration/workflow versions.
- Do not treat a pending category request as a confirmed physical-bike reservation unless an approved hold policy is implemented.
- Rental interval boundary and turnaround buffer rules are TBD; do not invent them.

### 6.4 Payments

- Support online and offline modes for advance, security deposit and remaining rental payment.
- Advance is fixed or percentage, configured per physical bike listing.
- Refundable deposit is configured per category and collected at booking; exact interpretation of booking-payment timing must be resolved before final payment sequencing is implemented.
- Remaining rental payment becomes due after dealer-confirmed return.
- Payment state is separate from booking/rental state.
- Verify online payment server-side through trusted provider API/webhook. Never trust browser redirect alone.
- Use idempotency for payment initiation, callbacks and refunds.
- Do not invent the commission calculation base, tax rules, refund timing, payout schedule or gateway provider.
- Never store raw card credentials or secrets.

### 6.5 Rental and delivery

- Support both customer pickup and dealer delivery.
- Dealer configures delivery charges and serviceable areas; calculation details remain TBD.
- Do not add handover/return condition, odometer, fuel, damage or late-charge collection in this release unless separately approved.
- Dealer return confirmation triggers the remaining rental amount to become due/collectable.

### 6.6 Notifications

- Supported channels: in-app, SMS and WhatsApp.
- Use asynchronous delivery with retry and delivery-attempt recording.
- Do not call channel providers from core booking/payment database transactions.
- Provider, template, consent and retry details are TBD.

## 7. Backend coding standards

- Follow the repository's established Java formatting, package layout and build conventions unless they conflict with security or maintainability.
- Use constructor injection; avoid field injection.
- Keep controllers focused on HTTP mapping, validation and response codes.
- Put business operations in application/domain services; do not put business logic in repositories or entity lifecycle callbacks.
- Use explicit request/response DTOs and mapping. Do not expose JPA entities in APIs.
- Validate inputs at boundaries and re-check invariants in domain logic.
- Use transactions around local database invariants only. Do not hold a database transaction open while making network calls.
- Use optimistic locking or another explicit concurrency control for concurrently edited records.
- Use structured logs with correlation IDs. Never log secrets, tokens, full personal documents or payment credentials.
- Return consistent error responses and map known domain conflicts (for example, availability conflict) to clear HTTP status/code.
- Use migrations for schema changes. Do not use automatic schema creation/update in production.
- Avoid unnecessary abstraction, speculative generic frameworks and duplicate utilities.

## 8. Frontend coding standards

- Use React Native mobile conventions for the current Dealer and Admin experiences. There is no web frontend in the current MVP unless the product owner changes scope.
- TypeScript is recommended but must not be introduced into an existing JavaScript project as a broad migration without approval.
- Keep Dealer and Admin route/layout/module boundaries clear.
- Use a shared, typed API client/service layer; do not scatter raw fetch/HTTP calls throughout components.
- Treat backend response state/actions as authoritative. UI state is for presentation, not enforcement.
- Implement loading, empty, validation, error, forbidden and retry states.
- Keep secrets and private provider credentials out of browser code.
- Do not rely on hidden UI controls to enforce roles or dealer data isolation.
- Make forms accessible and show field-specific validation messages.

## 9. Database and migration standards

- Follow `DATABASE_DESIGN.md` and service ownership.
- Use UUID or the established repository ID convention consistently.
- Use `timestamptz` for instants; persist currency and decimal monetary values explicitly.
- Add indexes based on query patterns and foreign keys owned by the service.
- Add database constraints for critical invariants, especially reservation overlap and one-branch/one-account release limits.
- Do not use floating point for currency.
- Do not add cross-schema foreign keys, joins, or direct cross-schema queries.
- Prefer expand-and-contract migrations for rolling deployments.
- Test migrations from the previous schema version using representative data.
- Do not drop/rename columns while old application versions may still be running.

## 10. API and event standards

- Follow `API_SPECIFICATION.md` and the service's OpenAPI contract.
- Keep DTOs explicit and validate every incoming field.
- Use pagination for potentially large list endpoints.
- Use `409 Conflict` for stale workflow state or resource availability conflicts where appropriate.
- Use idempotency keys on booking acceptance/reservation, payment attempts/callbacks and refund operations.
- Additive contract changes are preferred. Breaking changes require versioning/deprecation and a migration plan.
- Events must carry event ID/type/version, occurrence time, producer, correlation/causation IDs and minimal payload.
- Use an outbox or equivalent reliability mechanism when publishing events resulting from database commits.
- Consumers must be idempotent and tolerate duplicate or delayed events.

## 11. Security requirements

- Enforce authorization in backend services on every request.
- Derive dealer identity from the authenticated principal; never trust client-supplied dealer IDs for access control.
- Test horizontal access isolation between two dealers.
- Protect Admin APIs with explicit platform-admin permissions and audit sensitive actions.
- Validate file size/type and ownership; use private object storage and short-lived presigned URLs where adopted.
- Use managed secret storage and least-privilege service identities in AWS.
- Do not commit `.env` secrets, certificates, credentials, private keys or real customer data.
- Apply safe logging and error responses.

## 12. Testing requirements

Every feature change must include appropriate tests.

- Unit tests for business policies, calculations, state transitions and validation.
- Integration tests for repositories, migrations, transaction boundaries and PostgreSQL-specific constraints.
- API tests for validation, authorization and error responses.
- Contract tests for service-to-service REST and events.
- UI tests for important forms and workflow paths.
- End-to-end tests for critical flows where the test environment supports them.
- Concurrency tests for simultaneous assignment of the same physical bike.
- Idempotency tests for payment callbacks, booking decisions and return confirmation.
- Security tests proving one dealer cannot read/update another dealer's records and a dealer cannot access Admin APIs.

Do not claim tests passed unless they were actually run. Report commands and results. If a test cannot be run, state why and what remains unverified.

## 13. Documentation maintenance

When a change affects behaviour, update the relevant documents in the same change set:

- Requirements change → `PROJECT_REQUIREMENTS.md`.
- State/transition/operational flow change → `BUSINESS_WORKFLOWS.md`.
- Service boundary, dependencies, deployment or security architecture change → `ARCHITECTURE.md` and an ADR where appropriate.
- Tables, constraints, indexes or migrations → `DATABASE_DESIGN.md`.
- Endpoints, payloads, errors or events → `API_SPECIFICATION.md` and OpenAPI files.
- New project-wide coding rule → this `AGENTS.md`.

Use stable requirement/decision IDs. Mark obsolete requirements as deprecated rather than deleting history. Keep a concise change log or ADR for material deviations.

## 14. Codex response format for engineering tasks

For non-trivial tasks, report:

1. **Findings:** relevant existing code and constraints discovered.
2. **Plan:** files/services to change and why.
3. **Assumptions/TBD:** anything not specified by the documents.
4. **Changes:** concise list of implementation changes.
5. **Tests:** exact commands and pass/fail/not-run status.
6. **Documentation:** which specification files were updated.
7. **Risks/next decisions:** remaining gaps or migration/deployment concerns.

Do not state that code is production-ready merely because it compiles. Be explicit about untested integrations, security assumptions and unresolved product decisions.

## 15. Prohibited shortcuts

- Do not invent requirements or silently decide a `TBD` item.
- Do not rewrite the architecture or replace existing working modules without inspection and an explicit rationale.
- Do not add a new framework, broker, gateway, database or cloud product without approval or an explicit task to evaluate options.
- Do not let either service access the other schema. The approved shared PostgreSQL instance has only the `dealer` and `admin` schemas; service code and credentials remain isolated.
- Do not rely on frontend-only validation/authorization.
- Do not use arbitrary dynamic code/configuration execution.
- Do not fake payment success, availability, test results or integration behaviour.
- Do not perform unrelated refactors or mass dependency upgrades as part of a narrow feature request.
