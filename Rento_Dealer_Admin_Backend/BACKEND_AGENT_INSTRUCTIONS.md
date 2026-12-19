# RENTO Backend Agent Instructions

Read `AGENTS.md`, `PROJECT_REQUIREMENTS.md`, `BUSINESS_WORKFLOWS.md`, `ARCHITECTURE.md`, `DATABASE_DESIGN.md`, `API_SPECIFICATION.md`, and `IMPLEMENTATION_APPROACH.md` before backend work. The core project rules remain in `AGENTS.md`; this file adds backend-specific instructions.

## Confirmed stack and proposed defaults

- Confirmed: Java + Spring Boot, exactly two microservices (`dealer-service`, `admin-service`), one PostgreSQL database with `dealer` and `admin` schemas, AWS target, REST API, and React Native mobile clients. `backend-foundation` is a shared library only.
- Approved on 2026-12-19: Java 25, Spring Boot 4.2.x, Keycloak backend JWT validation, Maven, and Flyway. Flyway auto-run and live Keycloak realm setup are currently disabled/deferred; keep authorization fail-closed. Still proposed: Maven Wrapper, PostgreSQL 18, AWS ECS/Fargate, RDS PostgreSQL, SQS, and private S3. Treat remaining proposals in `IMPLEMENTATION_APPROACH.md` as unapproved until the product owner signs them off.

## Service ownership

- Keep Dealer management, inventory, availability/booking, rental, payments/settlement, delivery and notification packages in `dealer-service`; keep dealer review, user management, platform configuration, commission and monitoring packages in `admin-service`. Do not create feature-level microservices.
- Each service owns its schema, migrations, constraints and rules. No cross-schema SQL, shared entity models or foreign keys. Admin accesses Dealer-owned records through authenticated REST APIs.
- Use explicit request/response DTOs, constructor injection, thin controllers, application/domain services, repositories/adapters, and consistent error responses.

## Security and consistency

- Validate Keycloak JWTs server-side. Derive user and role from the validated principal and resolve dealer ownership from service-owned data; never trust client-supplied dealer IDs. Enforce resource ownership and Admin permissions on every endpoint.
- Keep dealer-isolation and Admin-denial tests. Never rely on React Native navigation visibility for authorization.
- Use database constraints and transactions for one account/branch limits and physical-bike reservation overlap. Reservation assignment must be atomic, conflict-safe, and idempotent.
- Store monetary values as exact decimals with an explicit currency. Keep payment, booking, and rental states separate. Verify online payment through provider API/webhook; never trust app callback alone.
- Do not call payment, notification, object storage, or other network providers inside database transactions. Use outbox/inbox patterns; make consumers idempotent.
- Redact credentials, tokens, private documents, and payment data from logs. Use correlation IDs and audit sensitive decisions.

## APIs, files, and operations

- Follow `API_SPECIFICATION.md`; publish OpenAPI and contract tests. Validate all inputs and use `409` for reservation/state conflicts. Add idempotency to decision, reservation, payment, callback, and refund operations.
- If AWS providers are approved, isolate them behind adapters. Keep S3 private; use short-lived presigned URLs with type/size/ownership checks. Store only metadata and object keys.
- Keep migrations with their service and schema. Flyway auto-run is currently disabled; do not use production Hibernate auto-DDL. Test upgrades from prior schema with representative data.
- Add health/readiness endpoints, structured logs, metrics, alarms, and safe dependency-failure behavior.

## Required tests and documentation

For every capability, add unit, integration, API/security, contract, concurrency, and idempotency tests appropriate to the change. Test PostgreSQL-specific constraints against PostgreSQL. Update API, workflow, architecture, data, and requirement docs whenever those contracts change. Report exact commands and actual results; never claim unrun tests passed.

## Do not decide silently

Do not implement a product policy from the proposed approach until approved. In particular, exact legal/KYC documents, booking payment/expiry rules, rental rounding/buffer, cancellations, delivery pricing, refunds, taxes, commission, notification consent, and provider contracts need explicit status in the decision register.
