# Hamed AI Delivery

An independent Android-first driver companion. This repository is separate from Hamed Smart Delivery.

## Project status
The Android app foundation is under development. The current UI is a local prototype; foreground-only GPS updates are implemented with runtime permission and explicit user action. Background tracking, live orders, routing, backend connectivity, and AI recommendations are not yet implemented. The app must never present placeholder values as live operational data.

## Build
Requirements: JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3, Gradle 8.9.
```bash
cd android
gradle assembleDebug
```
APK output: `android/app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions runs `testDebugUnitTest` and `assembleDebug` on every push to `main`, then publishes the debug APK as the `hamed-ai-delivery-debug` workflow artifact.

## Architecture
- Native Android client: Kotlin + Jetpack Compose.
- Platform capabilities behind dedicated interfaces.
- Routing/geospatial processing optimized only after profiling.
- Backend and AI services independently deployable; no secrets embedded in the APK.
- Local persistence: Room/SQLite with explicit offline and sync states.

## Engineering rules
1. No fake live GPS, order, route, or AI data.
2. Foreground location updates stop when the dashboard leaves the screen; background tracking is not implemented yet.
2. Request sensitive permissions only when the user starts the feature, with a clear rationale.
3. Background location requires a compliant foreground service and persistent notification.
4. Every feature needs tests and documented offline/error states.
5. Keep this repository and signing credentials separate from other projects.
