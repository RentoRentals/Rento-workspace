# ADR-007: Two deployable backend services

- **Status:** Accepted
- **Date:** 2026-12-19

## Context

The product owner requested exactly two independently deployable Spring Boot services: Dealer and Admin. Existing feature services were implemented as separate Maven modules. The owner approved a single relational database with only two schemas, one for Dealer and one for Admin, and asked to defer Keycloak and Flyway setup while prioritizing business functionality.

## Decision

- `dealer-service` contains dealer management, inventory, booking/availability, rental operations, payments/settlement, and notifications feature packages.
- `admin-service` contains user/principal and Admin APIs. Dealer review and payment reconciliation are forwarded through authenticated internal REST endpoints to Dealer, which remains the owner of those records.
- `backend-foundation` remains a non-deployable shared library with no business tables.
- Both services use the same PostgreSQL database URL with separate `dealer` and `admin` schemas and service-specific database credentials. No cross-schema foreign keys or direct cross-schema queries are introduced.
- Flyway auto-run is disabled in the service configurations for now. Keycloak realm setup is deferred; existing backend authorization integration remains fail-closed until an issuer is configured.

## Consequences

- Feature data remains owned by Dealer; Admin operations that read or change that data use the Dealer API.
- The Admin schema currently has no owned business tables because the existing Admin functions are a principal projection and proxies. Add migrations there when Admin-owned configuration, audit, or user records are implemented.
- Database schemas must be provisioned before services connect. Migrations remain available but are not applied automatically while Flyway is disabled.
- A single PostgreSQL database is an owner-approved deployment choice; the two service processes still have separate schema access and credentials.

## Migration and rollback

Feature sources and migrations were moved into the two service modules. Existing business endpoints remain available at their public paths; Admin routes proxy to Dealer internal routes. Rollback requires restoring the previous Maven modules and service deployments together with any schema/data move performed by the operator.
