# ADR-006: Rental Operations lifecycle slice

- **Status:** Accepted for the current implementation slice
- **Date:** 2026-12-19
- **Decision owner:** Engineering implementation under existing product constraints

## Decision

- Implement Rental Operations as a separate Spring Boot service with its own PostgreSQL database and Flyway migration.
- Provision a scheduled rental only through an internal endpoint requiring the `BOOKING_SERVICE` realm role. Booking, dealer, and bike IDs remain external references without cross-service foreign keys.
- Permit the owning active dealer to list/read rentals, record handover, and confirm return. Use server timestamps, authenticated Keycloak subjects, row locks, state checks, and idempotency records.
- Do not create return charges or change payment state. That requires the accepted booking snapshot and Payments integration.
- Do not capture condition, odometer, fuel, damage, or late-charge data.

## Consequences and rollout

- Deploy Dealer Management before Rental Operations and configure the dealer base URL.
- Assign `BOOKING_SERVICE` only to the private service account. Booking currently cannot accept requests, so no real rental can yet be provisioned through the end-to-end product flow.
- Remaining balance obligation creation and payment confirmation remain owned by Payments & Settlement.
