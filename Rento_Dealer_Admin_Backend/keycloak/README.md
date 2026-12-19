# Keycloak realm setup

This folder contains the first versioned realm bootstrap template for RENTO. Keycloak remains an independently operated identity provider; no Keycloak server, administrator credential, or production realm was available in this workspace, so this configuration has not been applied to a live instance.

## Realm template

`rento-realm.template.json` configures:

- Realm roles `DEALER`, `PLATFORM_ADMIN`, `BOOKING_SERVICE`, `RENTAL_SERVICE`, and `NOTIFICATION_PUBLISHER`, which match backend authorization.
- Role assignment groups `rento-dealers` and `rento-platform-admins`.
- A public React Native OIDC client using Authorization Code, PKCE S256, and no client secret.
- Disabled implicit and password/direct-access grants.
- A client scope that adds the backend's configured audience to access tokens.
- A confidential Booking service-account client. Its generated secret belongs in the approved secret store and must not be committed.
- Confidential Rental and Notification service-account client placeholders. Give each only its corresponding service role; generated secrets belong in the approved secret store.
- Self-registration and password reset disabled pending approved account lifecycle and recovery policies.

Keycloak supports environment-variable placeholders in realm files. Before import, set these non-secret deployment values:

```sh
export RENTO_KEYCLOAK_REALM='<realm-name>'
export RENTO_MOBILE_CLIENT_ID='<registered-mobile-client-id>'
export RENTO_MOBILE_REDIRECT_URI='<exact-native-app-redirect-uri>'
export RENTO_BOOKING_SERVICE_CLIENT_ID='<private-booking-service-client-id>'
export RENTO_RENTAL_SERVICE_CLIENT_ID='<private-rental-service-client-id>'
export RENTO_NOTIFICATION_PUBLISHER_CLIENT_ID='<private-notification-service-client-id>'
export KEYCLOAK_API_AUDIENCE='rento-api'
```

The native redirect URI must match the URI registered in the React Native app on both iOS and Android. That app identifier/scheme is not present in the backend repository, so the URI is deliberately a required placeholder. Do not use wildcard redirects. The Keycloak `sub` claim remains the stable backend caller key; the role groups do not create local dealer records or approve a dealer application.

Import into a new realm using a Keycloak distribution with the file at `data/import/rento-realm.json` and the startup `--import-realm` option, or use the Admin Console's realm import. Startup import skips a realm that already exists; it is not an update mechanism. Review the exported configuration and test it in a non-production realm before applying it to an existing environment. Importing/overwriting a live realm can disrupt users and sessions.

The realm's token must include `realm_access.roles` and the `rento-api` audience. Configure the Spring services with the same issuer, JWKS URI, and audience. Backend configuration uses:

```sh
KEYCLOAK_ISSUER_URI='https://<keycloak-host>/realms/<realm-name>'
KEYCLOAK_JWK_SET_URI='https://<keycloak-host>/realms/<realm-name>/protocol/openid-connect/certs'
KEYCLOAK_API_AUDIENCE='rento-api'
```

## Role assignment and account operations

Create users through the controlled Keycloak Admin Console or an approved provisioning integration. Do not enable public self-registration. Assign users by adding them to the appropriate group:

- Dealer users: `rento-dealers` (grants `DEALER`). Dealer operational access still requires the separate Dealer Management approval state.
- Platform admins: `rento-platform-admins` (grants `PLATFORM_ADMIN`). Restrict membership changes to a small set of realm administrators and review them as security-sensitive actions.
- Booking service account: assign only the `BOOKING_SERVICE` realm role to the confidential service client's service-account user. Store its generated client secret outside the repository. This role permits the internal rental provisioning endpoint; it must not be assigned to mobile users or dealer/admin groups.
- Rental service account: assign only `RENTAL_SERVICE`; it can request payment obligations through the internal Payments API.
- Notification publisher service account: assign only `NOTIFICATION_PUBLISHER`; it can publish in-app notification intents. SMS/WhatsApp provider delivery is not enabled.

Do not trust a mobile role selector: APIs authorize using only signed token realm roles. Removing a role stops new authorization once the user's current token expires or is revoked according to Keycloak session policy. Define token/session lifetimes and offboarding/revocation procedures before production rollout.

## Require MFA for Platform Admins

The Admin role must require a second factor. The factor is still awaiting product/security selection (TOTP, passkey/WebAuthn, or both). Do not bind an Admin MFA flow or enroll real Admin accounts until that selection is recorded. Once selected, configure and test the role-conditioned flow in a non-production realm:

1. In **Authentication → Flows**, duplicate the built-in **Browser** flow as `rento-browser`.
2. In the copied flow's **Forms** subflow, add a required conditional subflow for the Admin factor. Add **Condition - User Role** configured for the realm role `PLATFORM_ADMIN`, then add the approved factor execution(s) as required/alternative within that conditional subflow. The flow must require enrollment for Admin users without a configured factor and reject completion until enrollment succeeds.
3. Bind `rento-browser` as the realm's **Browser flow**. Preserve and test the copied username/password and cookie executions; do not edit the built-in flow in place.
4. For each Admin, assign `PLATFORM_ADMIN` before first login and require the user to enroll in the approved factor. Test that Dealer-only users do not see an MFA challenge and that users with both roles do.
5. Test the no-credential, valid-factor, invalid-factor, lost-device, recovery, role-removal, and disabled-account cases before rollout. The recovery process and help-desk identity proofing policy are not yet approved; do not promise an unconfigured recovery path.

Keycloak's flow UI/provider names and realm export representation can vary by server release. This MFA setup is therefore documented for an operator to apply and verify, rather than represented as an unverified imported flow. Record the deployed Keycloak version and export the realm after configuration so the tested flow can be promoted as configuration-as-code.

## Mobile login behavior

The mobile client must use the system browser/external user agent with OIDC Authorization Code + PKCE S256. It must validate `state` and `nonce`, use the registered native redirect URI, exchange the authorization code from the native app, and keep tokens in platform secure storage. Do not embed a client secret or use implicit flow, password grant, or a WebView login. Send the access token (not the ID token) to the APIs. Logout should clear local secure storage and use Keycloak's end-session endpoint with the registered post-logout redirect.

This repository does not contain the React Native app configuration or token storage layer. The mobile flow here is the required provider/client contract; client-side wiring and end-to-end login validation remain pending that repository and the exact app redirect URI.

## Promotion checklist

- Record the deployed Keycloak version and realm export in source control after review.
- Confirm the final realm name, mobile client ID, app redirect URI(s), API audience, access/refresh token lifetimes, and session revocation behavior.
- Confirm who may create users, grant/remove `PLATFORM_ADMIN`, disable users, and recover Admin MFA.
- Test realm import, PKCE login, audience and role claims, Admin MFA enforcement for the selected factor, API access, role denial, token expiry/revocation, and logout on iOS and Android.
