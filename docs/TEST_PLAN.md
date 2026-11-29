# Test and acceptance plan

## CI checks

- [x] Gradle configuration resolves with pinned Android Gradle Plugin and Kotlin versions.
- [x] `testDebugUnitTest` and `assembleDebug` complete successfully in GitHub Actions.
- [x] Debug APK is uploaded as a workflow artifact.
- [x] Unit tests cover shift-duration formatting, earnings-input sanitization, and precise/approximate location-provider selection.

## Android device acceptance (not yet completed)

- [ ] APK installs and launches on Android 8.0+.
- [ ] Arabic RTL layout is correct on a physical Android device.
- [ ] Bottom navigation switches sections without crashes.
- [ ] Independent launcher icon appears correctly on the device.
- [ ] Destination handoff opens a supported maps/navigation app and passes the entered destination.
- [ ] Arabic text-to-speech reads the selected guidance when a compatible Arabic voice is installed; the engine is released when leaving the screen.
- [ ] Screen remains awake while the app is foregrounded and releases the keep-screen-on flag after leaving the app.
- [ ] Location permission is requested only after the driver taps the location action.
- [ ] Location collection is off by default.
- [ ] Granting precise permission uses GPS when available; approximate permission uses the network provider when available; denying permission leaves tracking off.
- [ ] Location updates continue when switching between app tabs.
- [ ] Manual stop and app-background stop both release location updates.
- [ ] Battery use and GPS stability are measured on multiple OEM devices.

## Data integrity and privacy

- [x] Shift timer, completed-delivery count, and manually entered earnings are stored locally.
- [x] Offline driver guidance is labelled as static guidance, not a connected AI service.
- [x] No demo order, route, or earnings values are presented as live data.
- [ ] Verify persistence after force-stop and device restart.
- [ ] Review backup, export, and deletion behaviour before release.

## Release blockers

- Live delivery data provider and authenticated backend are not connected.
- Embedded navigation and route deviation detection are not implemented.
- Background location service is not implemented.
- Production signing, privacy review, and physical-device acceptance remain outstanding.
