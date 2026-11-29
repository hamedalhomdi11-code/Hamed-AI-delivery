# Test plan

## Current foundation checks
- [ ] Gradle configuration resolves with the pinned Android Gradle Plugin and Kotlin versions.
- [ ] Debug APK assembles in GitHub Actions.
- [ ] APK installs and launches on Android 8.0+.
- [ ] RTL layout is correct on Arabic locale.
- [ ] Navigation buttons switch sections without crashes.
- [ ] Launcher icon appears in app drawer and launcher.

## Device acceptance before adding live tracking
- [x] Permission prompts are triggered only after the driver taps the location action.
- [ ] Permission prompts explain purpose before requesting access.
- [ ] Location collection is off by default.
- [x] Foreground location updates can be started by the driver.
- [ ] Tracking can be stopped by the driver with an explicit in-app control.
- [ ] Active tracking has a persistent notification.
- [ ] Battery and background restrictions are tested on multiple OEM devices.

## Data integrity
- [ ] Offline and stale states are visually distinct.
- [ ] Server data is validated and timestamps are displayed.
- [ ] No demo values are presented as live delivery data.
