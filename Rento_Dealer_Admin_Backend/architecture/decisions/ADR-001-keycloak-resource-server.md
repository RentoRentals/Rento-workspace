# ADR-001: Keycloak for backend authentication

- **Status:** Accepted
- **Date:** 2026-12-19
- **Decision owner:** Product owner

## Context

RENTО requires server-side authentication and Dealer/Admin authorization. The prior specification left the identity provider open. The product owner selected Keycloak and asked to continue backend implementation. This decision originally covered API token validation and role mapping; ADR-003 adds the native mobile OIDC flow and realm bootstrap template. Admin MFA factor, account lifecycle, native redirect URI, and token/session policy remain open.

## Decision

- The Spring Boot API acts as an OAuth 2.0 resource server and accepts Keycloak signed access-token JWTs.
- Runtime configuration supplies `KEYCLOAK_ISSUER_URI`, `KEYCLOAK_JWK_SET_URI`, and `KEYCLOAK_API_AUDIENCE`. No issuer, audience, realm, user, or secret is hardcoded.
- The backend validates issuer, audience, signature, and token time claims before accepting a JWT.
- Keycloak realm roles in `realm_access.roles` map only `DEALER` and `PLATFORM_ADMIN` to application authorities. Unknown roles do not grant access.
- `/api/v1/admin/**` requires `PLATFORM_ADMIN`; dealer application/profile/inventory/booking/rental routes require `DEALER`; all other API routes require authentication unless explicitly allowlisted.
- `/api/v1/me` returns the authenticated token subject, recognized roles, and OAuth scopes. Dealer ID and application status remain null until Dealer Management supplies a persisted identity-to-dealer mapping.
- The API does not issue, refresh, or revoke Keycloak credentials. The mobile client obtains tokens from Keycloak directly.
- Realm bootstrap configuration and the native mobile client contract are maintained in `keycloak/`; deployment values are not hardcoded.

## Alternatives considered

- Amazon Cognito was previously proposed but was not selected.
- Local username/password authentication would duplicate credential lifecycle and was not requested.

## Consequences

- The Keycloak realm must add the API audience to access tokens and assign realm roles using the names above before protected API use.
- A valid token with no recognized RENTO role is authenticated but cannot access role-restricted Dealer/Admin routes.
- The application fails to start when required issuer/JWKS/audience configuration is absent. This is intentional fail-closed behavior.
- The Admin MFA factor, account provisioning/recovery, token/session policy, and exact role-grant/revocation operations remain open. Basic role groups are defined in the realm template; an operator still controls group membership.
- Keycloak service accounts/admin APIs are not used by this backend.

## Migration and rollback

No customer data or database schema migration is required. Configure a Keycloak realm and API audience, then deploy the resource-server configuration. Rollback consists of reverting this application/configuration change and restoring the previous approved provider integration; no tokens are persisted by this service.

## Local configuration

Set the three required environment variables to the selected realm issuer, realm JWKS endpoint, and API audience. Do not commit access tokens or client secrets. Test configuration uses a fake issuer/JWKS URI and mock authenticated requests; it does not connect to a Keycloak server.
