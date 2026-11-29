# Hamed AI Delivery

An independent Android-first driver companion. This repository is separate from Hamed Smart Delivery.

## Implemented foundation

- Native Android app using Kotlin and Jetpack Compose.
- Arabic RTL interface with four sections: dashboard, shift log, driver guidance, and settings.
- The display stays awake while the app is in the foreground; the keep-screen-on flag is cleared when the app leaves the foreground.
- Location is opt-in. The driver starts it explicitly, grants runtime permission, and can stop it manually. Precise permission uses GPS when available; approximate permission falls back to the network provider when available. Updates remain active while switching app tabs and stop when the app is backgrounded.
- Local shift timer, completed-delivery counter, and manually entered earnings are persisted on the device.
- Driver safety and delivery workflow guidance is available offline, with optional Arabic text-to-speech through the device's installed TTS engine.
- A destination shortcut hands off to the maps/navigation app installed on the device; it does not calculate routes inside this app.
- Independent launcher icon and application ID: `com.hamed.aidelivery`.

## Not implemented yet

- Live delivery-provider integrations or real order ingestion.
- Embedded turn-by-turn navigation, route matching, or rerouting.
- Background location tracking / persistent location foreground service.
- Cloud account, synchronization, or backend API.
- Connected generative AI. The current driver guidance is static offline content and is labelled as such.
- Production release signing and device acceptance testing.

The app must never present placeholder values as live operational data.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3, Gradle 8.9.

```bash
cd android
gradle testDebugUnitTest assembleDebug
```

APK output: `android/app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions runs unit tests and assembles the debug APK on pushes to `main`, then publishes the APK as the `hamed-ai-delivery-debug` workflow artifact.

## Engineering rules

1. No fake live GPS, order, route, or AI data.
2. Request sensitive permissions only after a clear user action.
3. Keep location collection off by default and stop it when the app leaves the foreground.
4. Any future background tracking must use a compliant location foreground service and persistent notification.
5. Keep backend secrets out of the APK.
6. Test offline, permission-denied, and device-specific failure states before release.
