# ADR-005: Booking request slice before reservation policy approval

- **Status:** Accepted for the current implementation slice
- **Date:** 2026-12-19
- **Decision owner:** Engineering implementation under existing product constraints

## Decision

- Implement Booking & Availability as a separately deployable service with its own PostgreSQL database and Flyway migration.
- Support dealer-scoped request create/list/read and idempotent rejection. The persisted states in this slice are `REQUESTED` and `REJECTED`.
- Resolve the active dealer through Dealer Management's authenticated internal REST endpoint; store the returned dealer UUID as an external reference and scope requests by dealer UUID and Keycloak subject.
- Do not accept a request into a booking or reserve a bike until active Fleet inventory and the rental interval, pricing, and payment-hold policies are approved.
- Return an explicit 422 for availability search and acceptance while these inputs are unavailable. Return an empty calendar because no bike can currently be accepted/reserved.
- Validate only that the end instant is later than the start instant. Do not implement duration rounding, turnaround buffers, expiry, cancellation, pricing, or payment behavior.

## Consequences

- A dealer can record and reject a request without a physical-bike reservation.
- Rejection stores the actor subject, timestamp, and optional reason.
- Request creation stores customer contact fields from the API contract. Retention, consent, and contact-use policies remain unresolved and must be approved before broad rollout.
- The schema contains no assignment, reservation exclusion constraint, or accepted-terms snapshot yet. Those require the approved policy and PostgreSQL concurrency tests.
