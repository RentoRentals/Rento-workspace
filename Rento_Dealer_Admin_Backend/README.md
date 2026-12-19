# RENTO Dealer/Admin Backend

Maven multi-module Spring Boot backend for the Dealer and Platform Admin mobile MVP. The aggregate contract is `RENTO_MVP_API_CONTRACT.yaml`.

Java 25, Spring Boot 4.2.x, Maven, Flyway, and Keycloak backend JWT validation were approved on 2026-12-19. Native OIDC Authorization Code + PKCE S256 was selected on 2026-12-19. Flyway auto-run and live Keycloak realm setup are deferred by request while feature work is prioritized. The realm template and setup guide remain in `keycloak/`; redirect URI and Admin MFA factor are deployment decisions. Maven Wrapper remains proposed. AWS hosting, gateway, payment provider, token/session lifetimes, account recovery, and automated account provisioning remain open.

## Services and current slices

- `dealer-service`: the single Dealer deployable containing `dealermanagement`, `inventorymanagement`, `bookingmanagement`, `rentalmanagement`, `paymentssettlement`, and `notificationmanagement` features. It retains the existing onboarding/profile/branch, bike draft, booking request, rental, payment, and in-app notification APIs and their owning data/migrations.
- `admin-service`: the single Admin deployable containing user/principal and Admin-facing APIs. Dealer review and offline-payment reconciliation forward the caller's bearer token and idempotency key to Dealer internal APIs. Refunds continue to return the documented `422 REFUND_POLICY_NOT_CONFIGURED` response.
- `backend-foundation`: shared API errors, correlation IDs, and Keycloak JWT role mapping/security configuration; not independently deployable and owns no business tables.

Maven includes only `backend-foundation`, `dealer-service`, and `admin-service`. The old per-feature service directories have been removed after migrating their code and migrations into Dealer. Dealer listens on port 8080 by default and Admin on 8081; override with `RENTO_DEALER_PORT` and `RENTO_ADMIN_PORT`.

Keycloak realm role `DEALER` is required for `/api/v1/dealer-applications/me`; `PLATFORM_ADMIN` is required for `/api/v1/admin/**`. All other endpoints require a valid token unless explicitly allowlisted. The authenticated token subject scopes dealer application reads and writes.

The Rental Operations internal provisioning endpoint requires `ROLE_BOOKING_SERVICE`. The realm template defines this role and a confidential service-account client placeholder. Assign the role only to the trusted Booking service account and store its generated client secret in the deployment secret store. Do not grant this role to mobile or dealer users.

Payments internal obligation creation requires `ROLE_BOOKING_SERVICE` or `ROLE_RENTAL_SERVICE`; notification publishing requires `ROLE_NOTIFICATION_PUBLISHER`. The realm template includes these service roles and confidential client placeholders. Give each workload only its required role, and store generated client secrets outside source control.

Dealer approval returns `422 ONBOARDING_DOCUMENT_POLICY_NOT_CONFIGURED` until Product/Operations approves the document checklist and a private upload integration is selected and implemented. Profile/branch APIs require an active Dealer Management record, but the blocked approval flow currently cannot create one. The current `/api/v1/me` permissions array is empty; no granular permission catalogue has been approved.

Fleet currently accepts operations only after Dealer Management confirms the token subject has an active profile. It supports draft bike records only. Category reads return an empty page; category-specific fields, documents, uploads, listing activation, deposit policies, maintenance, and branch ownership verification remain blocked by unresolved policy/integration choices. Fleet does not treat a draft listing as rentable inventory.

Dealer application state, review history, requested changes, and idempotency records are stored in the Dealer Management database. The schema uses optimistic version checks. Application submissions require an idempotency key and replay returns the current stored application state.

## Deferred Keycloak setup and database schemas

Keycloak realm setup is deferred. The existing authorization layer remains fail-closed and requires a configured issuer/JWKS endpoint before authenticated API calls can succeed. No live Keycloak instance or Admin MFA factor is configured; local defaults point to `localhost:8081` and do not bypass authorization.

```sh
KEYCLOAK_ISSUER_URI=https://<keycloak-host>/realms/<realm>
KEYCLOAK_JWK_SET_URI=https://<keycloak-host>/realms/<realm>/protocol/openid-connect/certs
KEYCLOAK_API_AUDIENCE=<api-audience-configured-in-keycloak>
```

Both services connect to the same PostgreSQL database URL and use separate schemas (`dealer`, `admin`) and credentials. Flyway auto-run is disabled for now; create the schemas first using `database/create-schemas.sql`. Set:

```sh
RENTO_DATABASE_URL=jdbc:postgresql://<host>:5432/<database>
RENTO_DEALER_DB_USERNAME=<service-database-user>
RENTO_DEALER_DB_PASSWORD=<secret-from-local-secret-store>
RENTO_ADMIN_DB_USERNAME=<admin-schema-user>
RENTO_ADMIN_DB_PASSWORD=<secret-from-local-secret-store>
```

Use `RENTO_DEALER_DB_USERNAME`/`RENTO_DEALER_DB_PASSWORD` for Dealer and `RENTO_ADMIN_DB_USERNAME`/`RENTO_ADMIN_DB_PASSWORD` for Admin. The application selects its schema (`dealer` or `admin`) through its connection pool. Use the configured Keycloak variables when auth is ready.

The Keycloak access token must include the configured audience and `realm_access.roles` with the applicable RENTO role. The app validates issuer, audience, signature, and token timestamps. Do not commit real credentials or tokens.

## Build, test, and run

Requirements: JDK 25 and Maven 3.6.3 or newer. From this directory:

```sh
mvn test
mvn -pl dealer-service -am spring-boot:run
mvn -pl admin-service -am spring-boot:run
```

Tests use H2 for JDBC/API coverage; PostgreSQL schema provisioning and migration behavior still need verification against PostgreSQL. Flyway is currently disabled in both service configurations.

## Next slices

1. Resolve the mobile redirect URI and Admin MFA factor, then import and verify the Keycloak realm/client configuration in a non-production realm.
2. Define the authorized account provisioning, recovery, token/session lifetime, revocation, and offboarding operations.
3. Approve onboarding document types and validation; implement private upload/validation and unblock approval/activation.
4. Approve category catalogue ownership/contents, bike-specific document checklist, and category field policy; finish listing activation, documents, deposit policy, maintenance, and branch-reference validation.
5. Approve active inventory integration, booking interval/buffer, pricing, payment-hold, and customer contact/consent policies; then implement atomic reservation and accepted-terms snapshots.
6. Connect Booking acceptance to the trusted rental provisioning API, then implement payment obligation creation from accepted booking snapshots.
7. Approve delivery-area/pricing rules before implementing delivery configuration and quotes.
8. Select and configure the online payment provider, Finance reconciliation/refund policy, and trusted webhook verification before enabling online payment/refunds.
9. Select notification providers, consent, content, retry, and event transport policies before SMS/WhatsApp dispatch; connect domain events to the in-app publisher.
10. Wire an approved audit event source/projection before exposing Admin audit search.

Booking acceptance remains blocked, so payment obligations cannot yet be produced from an accepted booking; Rental return also does not yet call Payments to create the final balance obligation. Complete end-to-end payment workflows after those service integrations and the unresolved policies are approved.
