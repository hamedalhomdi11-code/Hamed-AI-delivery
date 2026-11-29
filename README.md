# Hamed AI Delivery

An independent Android-first delivery companion for drivers. This repository is separate from Hamed Smart Delivery.

## Product direction
- Arabic-first, RTL driver experience.
- Fast, low-distraction shift dashboard.
- Reliable location tracking with explicit foreground-service controls and visible permission state.
- Offline-first local data and resilient synchronization.
- Route awareness and safety-focused alerts.
- AI assistance that explains recommendations; it never silently takes safety-critical actions.

## Technology
- Android app: Kotlin, Jetpack Compose, AndroidX.
- Local persistence: Room/SQLite (introduced with the data layer).
- Background location: Android foreground service, only while the driver explicitly starts an eligible tracking session and grants permissions.
- Backend/AI: isolated HTTPS API; no secrets embedded in the APK.
- C++, Lua, and Python are not added without measured benefit.

## Build
The Android project lives in `android/`. CI builds a debug APK on pushes and pull requests.

## Quality gates
Unit tests, lint, reproducible CI build, permission review, offline behavior, battery profiling, and real-device GPS testing are required before calling a release ready.

## Status
Foundation repository initialized. This is not yet a release APK; see `docs/ROADMAP.md` and CI runs for verified progress.