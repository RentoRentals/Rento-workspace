# ADR-003: Keycloak realm bootstrap and native mobile OIDC

- **Status:** Accepted with deployment inputs pending
- **Date:** 2026-12-19
- **Decision owner:** Product owner

## Context

The backend already validates Keycloak access-token JWTs and maps `DEALER` / `PLATFORM_ADMIN` realm roles. Realm roles, audience claims, mobile sign-in, and Admin MFA were not yet operationally defined. The product owner asked to configure those foundations.

## Decision

- Maintain a versioned Keycloak realm bootstrap template in `keycloak/rento-realm.template.json`.
- Create the `DEALER` and `PLATFORM_ADMIN` realm roles and corresponding membership groups. Group membership is controlled through the Keycloak Admin Console until an account-provisioning owner and integration are approved.
- Use a native public OIDC client with Authorization Code + PKCE S256 in the system browser. Disable implicit flow, password/direct-access grants, and client secrets.
- Add the configured RENTO API audience to access tokens through a dedicated audience mapper/client scope.
- Disable self-registration and password reset until account creation, identity proofing, and recovery policies are approved.
- Keep realm name, mobile client ID, native redirect URI, and API audience as deployment inputs. Do not use wildcard redirects or embed secrets in the mobile app.
- Require an Admin-only, role-conditioned MFA flow before production. The factor (TOTP, WebAuthn/passkey, or both) is unresolved, so the MFA flow is documented but not included as an asserted, import-ready configuration.
- Mobile token handling uses platform secure storage; the backend accepts access tokens only and does not issue/refresh them.

## Consequences

- The realm file is a new-realm bootstrap template, not a live realm configuration. It must be tested with the deployed Keycloak version in a non-production realm and then exported/reviewed before promotion.
- React Native callback wiring cannot be completed until the app's URI scheme/bundle identifiers exist.
- Dealer group membership grants the `DEALER` API role but does not imply dealer operational approval; Dealer Management state remains authoritative.
- The Admin authorization role is established, but stronger Admin assurance is incomplete until the MFA factor and recovery path are selected and tested.

## Rollout and rollback

Import as a new realm or apply through reviewed Admin Console operations. Startup import skips an already existing realm; it does not update it. Do not overwrite a live realm as a deployment shortcut. Test login, callback, role/audience claims, API authorization, role removal, logout, and Admin MFA before production. Roll back by reverting realm changes through the versioned realm export and the operator's approved change procedure.
