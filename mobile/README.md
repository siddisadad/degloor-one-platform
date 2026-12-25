# DEGLOOR ONE mobile — v1.0.0 release candidate (not store-approved)

One Flutter app for Android and iOS, integrated with the compatible Java/Spring Boot API and PostgreSQL. Start the disposable local stack from the repository root first.

## Getting started

Install Flutter stable (validated against Flutter 3.50.4 / Dart 3.14.4), Android Studio/SDK for Android, and macOS/Xcode for iOS. Run `flutter doctor` and resolve platform prerequisites. Native project files are included; do not regenerate over them without reviewing the diff.

```sh
flutter pub get
flutter analyze
flutter test
# Android emulator (debug)
flutter run --dart-define=API_BASE=http://10.0.2.2:8080/api/v1
# iOS simulator (debug, macOS)
flutter run --dart-define=API_BASE=http://localhost:8080/api/v1
```

The default API base is the Android emulator address. Physical devices require a reachable **HTTPS** test API. Keep development-only HTTP settings out of release builds. The local Compose stack binds to host loopback, so do not simply expose it to the Internet.

## Roles and workflows

| Role | Mobile preview |
|---|---|
| Guest | Browse approved listings, products, offers, searches, services and jobs |
| Customer | Register/login, profile/address book, cart and checkout, order/payment status, delivery tracking, service booking/review, support and inbox |
| Business owner | Apply for verification, manage public profile and products, handle orders; admin approval remains on web |
| Service provider | Apply, set availability, respond to assigned requests and update service states |
| Courier | Apply, set availability, accept/decline assignments, pickup/transit/delivery and cash acknowledgement |
| Job seeker | Maintain private profile, alerts, submit/track/withdraw applications with consent |
| Employer/admin | Use existing web workspaces for advanced operations, moderation, assignment and verification |

Checkout and UPI are connected to the existing local API. **UPI is simulation only** when server-enabled; no actual money is transferred. No GPS, OTP, push delivery or payment processing is implemented. Do not use real customer data in this preview.

## Client architecture

- `lib/core/api.dart`: API base, bearer auth and single-flight token refresh, JSON parsing, retry-safe mutations, and session lifecycle.
- `lib/core/ui.dart`: reusable forms, loading/error states, navigation and partial localization.
- `lib/features/`: account, commerce, local services/worker workspaces and jobs.
- `test/`: mock HTTP and widget regression tests, plus opt-in live API integration.

Tokens are held only in memory; closing the app requires signing in again. Server checks ownership and roles on every protected request. The client uses a stable checkout idempotency key for ambiguous retries within the current session. No production offline session, payment or credential storage. Translated navigation and selected messages are a localization foundation, not complete Hindi/Marathi coverage.

## Disposable end-to-end test

From a running local API with a fresh synthetic database and a separately bootstrapped test administrator:

```sh
flutter test test/live_api_test.dart \
  --dart-define=LIVE_API=true \
  --dart-define=LIVE_API_BASE=http://127.0.0.1:8080/api/v1 \
  --dart-define=LIVE_ADMIN_EMAIL="$APP_ADMIN_EMAIL" \
  --dart-define=LIVE_ADMIN_PASSWORD="$APP_ADMIN_PASSWORD"
```

The opt-in test creates synthetic customers, businesses, orders and reviews and mutates local data. It refuses non-loopback hosts. Use disposable credentials only; build defines are not a secret store. Default `flutter test` skips this test.

## Native release gates

Android: `flutter build apk --debug --dart-define=API_BASE=http://10.0.2.2:8080/api/v1` (requires SDK). iOS: run from Xcode or Flutter on macOS. Debug networking differs from release; release requires HTTPS. Native builds and device UI testing were not available in the implementation environment; Android CI includes a debug APK build attempt.

The generated application IDs (`in.degloorone.degloor_one` on Android and `in.degloorone.degloorOne` on iOS) are provisional. Confirm the existing Play Console/App Store bundle IDs and approved signing keys before a store build or update. Release Android signing is intentionally unconfigured; iOS requires the organization's provisioning and signing configuration. Never commit signing credentials. Production rollout requires full device testing, accessibility, localizations, secure persistent session design if required, privacy and permissions review, observability, security/load testing, and real payment provider integration.


For RC1 the package version is 1.0.0+10; it is not a signed store release. Confirm the approved production domain and prior app identity/signing before building an Android AAB or iOS archive. Use an explicit HTTPS API base; do not embed test accounts, sandbox credentials or secrets. See ../docs/RELEASE_READINESS.md for native and launch gates.
