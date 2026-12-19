# RENTO — Proposed Implementation Approach

> Status: Proposed defaults for product-owner review. These recommendations document a feasible path based on comparable bike-rental workflows and the confirmed mobile/Spring Boot/PostgreSQL/AWS baseline. They do not silently convert business TBDs into approved requirements.

## Confirmed product direction

- Current MVP has Dealer and Platform Admin mobile experiences; no customer mobile app or web client.
- React Native mobile client(s); Java/Spring Boot; exactly two microservices (`dealer-service`, `admin-service`); one PostgreSQL database with only `dealer` and `admin` schemas; AWS target; versioned REST APIs.
- Dealer self-onboarding, Admin approval, physical-bike inventory, category-based request handling, atomic physical-bike assignment, rentals through dealer-confirmed return, payment recording, delivery/pickup, and asynchronous notifications are in scope. Deploy these features in exactly two services: Dealer and Admin; do not split feature packages into more services.

## Proposed mobile app packaging

Ship one React Native app with separate role-based Dealer and Admin navigation and screen modules. Select the experience from the authenticated role returned by the identity/backend flow; never trust a client-selected role. Enforce all permissions server-side. This minimizes duplicated app code and store/release work for a small MVP. Keep modules separable so a separate Admin app can be created later if release cadence, distribution, or security policy requires it.

Comparable rental products emphasize one operational workflow for inventory, availability, reservations, pickup/return, and payment, with mobile workflows for staff. Booqable describes mobile workflows and bike availability/maintenance; Bike Rental Manager exposes configurable booking buffers. This supports a shared operations surface with role-separated capability, while RENTO's authorization remains backend-enforced.

## Proposed MVP operating rules (require owner approval)

| Area | Proposed feasible default | Reason / guardrail |
|---|---|---|
| Booking request source | Dealer creates requests in the mobile app for calls, walk-ins, or messaging inquiries; capture customer contact/reference and consent. No customer self-service app in MVP. | Supports the release scope without inventing a new customer client. Reuse the same booking API for future channels.
| Category catalogue | Platform-admin-managed canonical categories; dealers select from the catalogue and cannot create arbitrary categories. | Prevents duplicate/inconsistent categories across dealers.
| Category display price | Show “from” the lowest currently eligible active listing price for the requested duration, with availability rechecked at acceptance. | Avoids hiding listing-level price differences. Do not show a category quote as a guaranteed assigned-bike price.
| Dealer onboarding | Required fields/documents come from a versioned Admin-configured checklist. Baseline application fields: legal/business name, contact person, phone/email, business address, one branch address, and submitted document metadata. Exact legal/KYC documents require Product/Operations review before activation. | Do not hardcode a legal checklist or store sensitive document content in ordinary fields.
| Bike documents | Versioned checklist by category/applicability. Require registration certificate, insurance, and pollution certificate only if Product/Operations confirms applicability and current validity rules. Block activation until every checklist item is approved. | Rental software commonly gates listings on inventory readiness; exact vehicle compliance checklist is market/jurisdiction-specific and must be signed off.
| Request holds | A pending category request does not reserve inventory. Acceptance atomically assigns and reserves one eligible physical bike. | Avoids implying a bike is reserved before a dealer decision.
| Payment/confirmation sequence | On dealer acceptance, create a 15-minute provisional reservation and initiate advance plus security-deposit payment. Confirm booking only after both required components are verified as captured; expire/release the provisional reservation on timeout. Offline entries are recorded and confirmed only by an authorized dealer actor. | Common platforms tie confirmation to successful payment and use short payment holds; exact timing is proposed and must be approved.
| Rental time | Store instants in UTC and render in `Asia/Kolkata`. Use half-open intervals `[start,end)`. Hourly rental minimum: 1 hour, whole-hour increments. Daily rental unit: 24 hours; round any partial 24-hour unit up only if product approves. Default turnaround buffer: 0 minutes, dealer-configurable per category/listing after approval. | Clear conflict behavior; buffer is configurable because rental tools support operational buffers and local turnaround needs vary. Do not add late fees/grace policies in MVP.
| Cancellation/expiry | Before dealer acceptance, dealer may reject; no automatic reservation or fee. After acceptance, cancellation/refund requests are routed to Admin for manual resolution in MVP. Do not calculate cancellation penalties or no-show charges. | Cancellation percentages vary materially among operators; avoid copying competitor policies.
| Delivery | Dealer defines service areas by Indian PIN code and a flat fee per PIN code/zone. Customer/dealer selects pickup or delivery; snapshot selected zone, fee, and config version. No distance-routing calculation. | Simple to operate in an initial market; maintain a data-driven model for expansion.
| Online payment | Evaluate/implement Razorpay behind a Payment Provider adapter, subject to merchant onboarding and commercial approval. Prefer UPI Intent and supported card/netbanking checkout; verify signatures and final status server-side; process idempotent webhooks and reconcile uncertain outcomes. | India fit and documented mobile checkout/webhook model. Provider does not become a domain dependency. Do not store card credentials.
| Offline payment | Support cash, bank transfer, and UPI paid outside the gateway as dealer-recorded transactions with amount, component, timestamp, actor, and reference. Mark `RECORDED_UNVERIFIED` until the dealer/admin reconciliation action. No mandatory customer-uploaded proof until approved. | Separates a recorded claim from a verified payment.
| Deposit refund | After return confirmation and settlement of recorded rental balance, Admin initiates full deposit refund through the original online channel or records offline refund reference. MVP has no deductions/partial deposit forfeiture; expose refund states and failures. Refund timing/SLA needs Finance approval. | Prevents inventing damage/late-charge rules excluded from MVP.
| Commission | Provide versioned fixed/percentage configuration fields only. Do not calculate payable commission, tax, or settlement until Finance approves calculation base and payout policy. | Requirements defer settlement policy.
| Authentication | **Selected, setup deferred:** Keycloak as the OIDC identity provider. Backend APIs validate signed access-token issuer, audience and timestamps, and map the Keycloak `realm_access.roles` values `DEALER` and `PLATFORM_ADMIN`. Mobile sign-in uses native-app Authorization Code + PKCE S256 in the system browser; a realm template and role groups are in `Rento_Dealer_Admin_Backend/keycloak/`. The native redirect URI and Admin MFA factor remain unresolved. Live Keycloak realm setup is deferred/disabled; protected APIs remain fail-closed. Account provisioning is controlled/manual until a provisioning owner is approved. | Product owner selected Keycloak on 2026-12-19 and requested mobile/realm setup on 2026-12-19. See ADR-001 and ADR-003.
| Backend authorization | Role/permission checks in Spring services. Dealer identity derived from authenticated principal and ownership verified for every dealer-scoped resource. Admin actions audited. | Client-side route gating is UX only.
| Notifications | Persist notification intent/outbox in the owning transaction, dispatch asynchronously. In-app is first-party; AWS End User Messaging SMS is proposed for India after required sender/template registration; WhatsApp Business Platform adapter is proposed pending business verification/templates. Tamil and English templates; consent and opt-out captured before non-essential messaging. | AWS lists India SMS registration requirements; provider readiness must be checked before launch.

## Proposed engineering defaults

| Concern | Proposed default |
|---|---|
| Mobile language/tooling | React Native 0.89, TypeScript, pinned lockfile; choose an Expo development-build workflow after validating payment, push, camera/document upload dependencies. If any required native SDK is incompatible, use React Native Community CLI instead.
| Java/runtime | Java 25 LTS; Maven build. Maven Wrapper remains proposed.
| Spring | Spring Boot 4.2.x. Approved by product owner on 2026-12-19; pin compatible patch releases per service.
| PostgreSQL | One database with exactly two service-owned schemas (`dealer`, `admin`) and separate service credentials, as approved. PostgreSQL 18 hosting remains proposed; reassess PostgreSQL 19 ecosystem support before production.
| Migration | Flyway and service-owned migrations approved. Auto-run is temporarily disabled/deferred by owner request; do not treat schemas/tables as provisioned until migrations are applied.
| AWS compute/network | ECS on Fargate for containerized services; AWS API Gateway as public API ingress; private service networking. Avoid EKS operational overhead at MVP scale.
| Database/storage/secrets | Amazon RDS for PostgreSQL, private S3 for documents, AWS Secrets Manager for secrets. Use short-lived presigned upload/download URLs and private objects.
| Async messaging | Amazon SQS standard queues + DLQs for notifications/background work; transactional outbox; consumers idempotent and tolerant of duplicates/out-of-order delivery.
| Observability | CloudWatch logs/metrics/alarms plus correlation IDs; OpenTelemetry-compatible instrumentation.
| Mobile API/data | Shared typed API client, React Navigation, TanStack Query; secure token storage; accessible forms and explicit loading/empty/error/forbidden/retry states.

Version recommendations reflect current official release/support information as checked 18 Dec 2026; pin patches during repository initialization and review upgrades separately.

## Market evidence reviewed

- Booqable's bike-rental product groups fleet availability, booking/payment, maintenance downtime, and mobile shop workflows. [Booqable bike rental](https://booqable.com/uk/industries/bike-rental-software/)
- Bike Rental Manager describes a configurable preparation/turnaround buffer between rentals. [Booking buffers](https://support.bikerentalmanager.com/support/solutions/articles/42000084055-booking-buffers-in-online-booking)
- Royal Brothers publishes India-specific deposit and cancellation rules, but those vary by timing and location; RENTO should not copy its commercial terms without approval. [Royal Brothers FAQs](https://www.royalbrothers.com/faq)
- Cognito supports React Native authentication and OAuth PKCE for public clients. [Cognito React Native integration](https://docs.aws.amazon.com/cognito/latest/developerguide/cognito-integrate-apps.html), [Cognito PKCE](https://docs.aws.amazon.com/cognito/latest/developerguide/using-pkce-in-authorization-code.html)
- ECS/Fargate removes cluster-server management; SQS standard provides at-least-once, potentially unordered delivery and therefore needs idempotent consumers. [ECS Fargate](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/AWS_Fargate.html), [SQS standard queues](https://docs.aws.amazon.com/AWSSimpleQueueService/latest/SQSDeveloperGuide/standard-queues.html)
- AWS SMS in India requires sender/template registration. [India SMS registration](https://docs.aws.amazon.com/sms-voice/latest/userguide/registrations-sms-senderid-india-support.html)
- Current version references: [React Native releases](https://reactnative.dev/releases/overview), [Spring Boot system requirements](https://docs.spring.io/spring-boot/system-requirements.html), [Java support roadmap](https://www.oracle.com/java/technologies/java-se-support-roadmap.html), [PostgreSQL version policy](https://www.postgresql.org/support/versioning/)

## Decisions requiring product-owner sign-off

1. Approve/revise the proposed single role-aware mobile app packaging.
2. Approve dealer-entered booking requests as the current request source.
3. Approve the dealer onboarding and bike-document checklist ownership and exact required documents.
4. Approve platform-managed categories and “from” pricing display.
5. Approve the 15-minute payment reservation, advance+deposit sequence, 1-hour minimum, 24-hour daily unit, and zero default buffer.
6. Approve no automated cancellation penalties and Admin-mediated post-acceptance refunds.
7. Approve PIN-code/flat-fee delivery areas.
8. Approve Razorpay evaluation, offline reconciliation states, full-only deposit refunds, and deferred commission settlement.
9. Configure the selected Keycloak realm, mobile OIDC flow, account provisioning, and Admin MFA. AWS messaging and other engineering proposals still require approval.
10. Confirm the preferred dealer contact channel, supported languages (proposed Tamil/English), and notification consent/opt-out wording.

Until approved, these are recommendations only. Codex must not implement them as confirmed business policy.
