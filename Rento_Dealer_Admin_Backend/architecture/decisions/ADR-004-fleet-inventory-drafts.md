# ADR-004: Fleet & Inventory draft slice and dealer eligibility

- **Status:** Accepted
- **Date:** 2026-12-19
- **Decision owner:** Product owner

## Context

The MVP architecture assigns physical bike listings, documents, pricing, and category policies to Fleet & Inventory. Category ownership/content, exact category-specific fields, bike document requirements/storage, and activation rules remain undecided. Dealer approval is also blocked on its separate onboarding document policy. Fleet must preserve service database ownership and enforce dealer isolation.

## Decision

- Implement Fleet & Inventory as an independently runnable Spring Boot service with its own PostgreSQL connection and Flyway migrations.
- Implement only listing draft create/read/list/update in the first slice. Use contract-defined base fields and exact decimal Java/PostgreSQL types. Keep custom category attributes, categories, document upload/validation, activation, deposit policies, and maintenance transitions blocked until their policies are approved.
- Return an empty category page while no catalogue is configured. Do not seed/fabricate categories.
- Resolve the authenticated Dealer to the active Dealer Management UUID through the documented internal `GET /internal/v1/dealer-eligibility/me` REST contract. Relay the validated caller access token. Do not query Dealer Management tables or accept dealer identity from the mobile request.
- Store the resolved dealer UUID as an external reference, without a cross-service FK, and also scope records by the Keycloak subject.
- Perform the eligibility HTTP request before starting Fleet's local transaction. Fail closed with `403` for inactive dealers and `503` when the Dealer Management dependency is unavailable.
- Preserve category and optional branch UUIDs as external references in draft listings; verify them through approved service contracts before activation.
- Do not constrain registration number uniqueness until its scope is decided.

## Consequences

- Dealers with an active profile can prepare draft listings. Applicants or suspended dealers cannot access draft operations through Fleet.
- The category list is not yet useful for populating mobile selectors, and no draft can become active.
- The current onboarding approval blocker means no new real dealer can become eligible until onboarding documents and upload/validation are decided and implemented.
- Fleet availability, booking, rental, and reservation logic cannot use drafts as inventory.

## Rollout and rollback

Deploy Dealer Management's eligibility endpoint before Fleet and configure `RENTO_DEALER_MANAGEMENT_URL`. Give each service its own database credentials. Apply only the Fleet-owned `V1__bike_listing_drafts.sql` migration to the Fleet database. Roll back by taking Fleet offline and restoring its service-owned database backup; no other service tables are modified.
