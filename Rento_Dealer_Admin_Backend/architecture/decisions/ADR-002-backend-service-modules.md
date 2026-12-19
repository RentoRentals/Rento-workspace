# ADR-002: Initial backend service modules

- **Status:** Superseded by ADR-007
- **Date:** 2026-12-19

## Context

The repository started without backend code. The architecture requires microservices with domain-owned persistence and independent service deployment. Authentication was selected as an external Keycloak provider; dealer onboarding belongs to Dealer Management.

## Decision

- Build the backend as a Maven reactor with distinct executable `identity-access-service` and `dealer-management-service` modules.
- `identity-access-service` owns the `/api/v1/me` identity projection and has no application database.
- `dealer-management-service` owns dealer onboarding, review history, idempotency records, and its Flyway migrations/database connection.
- `backend-foundation` is a shared Java library for security configuration, API errors, correlation IDs, and health response only. It owns no schema, runtime database, or domain workflow.
- Keep Fleet, Booking, Rental, Payments, and Notifications as separate ownership boundaries. Fleet, Booking, and Rental have since been implemented as independent service modules in ADR-004, ADR-005, and ADR-006.

## Consequences

- Service processes can be built and deployed independently while sharing source code for cross-cutting behavior.
- Dealer Management receives a dedicated `RENTO_DEALER_DB_URL`, username, and password; no other service reads those tables.
- Identity subject is the external Keycloak `sub`; profile and operational dealer status require Dealer Management data and are not stored in Identity & Access.
- A public gateway and deployment topology remain unselected.

## Migration and rollback

This decision introduces no schema sharing or cross-service foreign keys. Each service can be deployed or rolled back separately; the current backend repository is not yet deployed.
