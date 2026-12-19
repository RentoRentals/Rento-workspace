# RENTO Frontend Agent Instructions

Read `AGENTS.md`, `PROJECT_REQUIREMENTS.md`, `BUSINESS_WORKFLOWS.md`, `ARCHITECTURE.md`, `API_SPECIFICATION.md`, and `IMPLEMENTATION_APPROACH.md` before mobile-client work. This file supplements the project-wide instructions.

## Confirmed product and client platform

- The current MVP contains Dealer and Platform Admin **mobile experiences**. Their APIs are served by exactly two backend microservices: `dealer-service` and `admin-service`; feature packages do not create separate services. There is no web portal and no customer self-service mobile app in this release.
- React Native is confirmed. The proposed packaging is one app with separate role-based navigation/modules; this remains subject to product-owner sign-off.
- TypeScript is recommended for the mobile app. Proposed versions and navigation/data libraries are in `IMPLEMENTATION_APPROACH.md`; verify compatibility before adopting.

## Mobile architecture

- Keep clear `auth`, `dealer`, `admin`, and shared UI/API modules. Role decides the initial route and available navigation only after server-verified authentication. Do not expose admin features to dealer principals.
- Use one shared typed API client for the two public API surfaces (`dealer-service` and `admin-service`); no raw HTTP calls scattered through screens. Centralize auth token attachment, refresh/expiry behavior, correlation ID, error mapping, and idempotency headers.
- Store credentials/tokens only with platform-protected secure storage. Never embed provider secrets or AWS credentials in the app.
- Treat backend response state/actions as authoritative. App caches and presentation state cannot determine permission, price, availability, booking confirmation, or payment success.
- Handle offline/poor-network conditions explicitly. Retry safe reads; require idempotency for retried decisions/payments. Never display a locally inferred payment success.

## MVP screens and workflows

- Shared: sign-in, account recovery, notifications, profile, loading/empty/error/forbidden/retry states.
- Dealer: onboarding application and resubmission; profile/one branch; bike inventory and required document upload; hourly/daily pricing and advance configuration; category deposits; booking request capture/review, assignment and rejection; pickup/delivery selection; rental start/return; payment component records and reconciliation; notification history.
- Admin: dealer application queue/detail, approve/reject/request changes with required audit reason; essential approved configuration; audit history.
- Use server-defined states and permitted actions in screens. Never invent cancellation, refund, expiry, or other workflow actions that are not approved.
- Make forms accessible, use field-level errors, confirmation for irreversible actions, responsive layouts across phone/tablet, and clear Tamil/English localization support if approved.

## Documents and payments

- Capture/upload only document types returned by the approved checklist. Validate type/size and show upload progress, retry, and status. Do not hardcode a legal document checklist.
- For online payments, launch only the approved provider's supported mobile checkout/SDK or hosted flow. The app displays pending until backend confirmation. A success redirect is not proof of payment.
- Offline payments must be visibly distinguished as recorded/unverified/successfully reconciled according to backend state.

## Testing and accessibility

- Add unit/component tests for forms, state rendering, validation, role-specific navigation, and error/retry states. Add integration tests for critical flows and device tests on supported Android/iOS versions.
- Include tests that a Dealer cannot navigate/use Admin operations and that backend authorization still rejects direct calls.
- Support accessible labels, dynamic font sizing, sufficient contrast, keyboard/screen-reader navigation, and safe touch targets.
- Keep analytics free of sensitive personal/document/payment values.

## Do not decide silently

Do not encode proposed product policies until approved. Read the implementation approach decision register for onboarding fields/documents, categories/pricing, booking source/payment timing/holds, duration/buffers, cancellation, delivery, gateway/refunds, notification consent, and final app packaging.
