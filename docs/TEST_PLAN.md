# Hamed AI Delivery — test and acceptance plan

## Automated CI checks

- [x] Gradle unit tests and Android APK assembly pass in GitHub Actions.
- [x] Build downloads the pinned authoritative Riyadh SQLite release and verifies SHA-256.
- [x] CI verifies SQLite integrity and expected counts before packaging.
- [x] APK embeds the full database; no first-run database download is required.
- [x] Database snapshot: 12 tables, 77,388 total table rows, 54,766 active places, 7,778 restaurants, 488 restaurant hotspots, 4,400 hotspot memberships.
- [x] Unit tests cover cluster creation/ranking, 5-minute wait, 10/15-minute exclusions, route progress, point-to-segment deviation distance, and route bearing.
- [x] Debug APKs are built for ARM64 and ARMv7.

## Physical Android acceptance — still required

- [ ] Install the new APK on the actual target phone; verify clean launch and first-run DB installation.
- [ ] Verify Arabic and English UI switching, correct TTS language, and voice guidance on/off.
- [ ] Verify status/navigation-bar insets and no overlap between header, map controls, navigation card, and bottom buttons.
- [ ] Confirm the map starts in the correct day/night style.
- [ ] Grant location permission and verify the marker becomes a direction arrow aligned to GPS/route heading.
- [ ] Verify heading-up camera tilt, vehicle marker positioned lower on screen, smooth follow, and visible road ahead.
- [ ] Start work and confirm a suitable nearby hotspot is selected automatically from the full Riyadh dataset.
- [ ] Confirm only hotspots within 3 km are drawn on the map; distant hotspots appear as the driver approaches.
- [ ] Verify the completed route segment is cyan and remaining segment blue, with distance and ETA updating.
- [ ] Drive safely off route and verify two reliable fixes more than 35 m from the route (or one reliable fix beyond 90 m) trigger a new route promptly; verify loop intersections do not cause route-progress jumps.
- [ ] Verify arrival inside the hotspot's adaptive 120–350 m radius starts the 5-minute wait; leaving the wider reset radius resets arrival state.
- [ ] With no order marked, verify 5-minute expiry excludes the hotspot for 15 minutes and routes to another.
- [ ] Tap **تبديل التجمع** and verify the current hotspot is excluded for 10 minutes and a new route is selected.
- [ ] Tap **وصلني طلب** and verify route lines, destination card, and hotspot markers disappear; waiting and hotspot switching remain paused.
- [ ] Share a real HungerStation destination URL while an order is active; verify the app appears in Android share/open-with options, resolves the destination, and draws an in-app route.
- [ ] Verify opaque/authenticated links show a clear unsupported-link message instead of routing to a guessed location.
- [ ] Tap **تم التوصيل** and verify discovery restarts at the latest GPS location.
- [ ] Tap **إيقاف العمل** and verify route strokes and destination markers are cleared.
- [ ] Test weak network, OSRM timeout, map tile loss, and offline map region download.
- [ ] Test battery use, GPS accuracy, heading stability, and background service notification on the target OEM device.

## Data and behaviour boundaries

- Hamed AI Delivery is a separate Android app. It consumes the verified Hamed Smart Delivery SQLite snapshot but does not modify the source database.
- Hotspots represent mapped restaurant density, not live HungerStation demand or a guarantee of orders.
- The driver manually confirms order receipt and delivery; private HungerStation order events are not read.
- Shared-link support can only route to destinations that can be extracted from the URL or resolved from its shared address.
- Public OSRM routing and OpenFreeMap tiles are development dependencies, not production service guarantees.
- Current APKs are debug builds and are not production signed.

## Release blockers

- Physical-device acceptance above.
- Production routing backend and service guarantees.
- Production map/tile provider, offline coverage, and licensing review.
- Privacy and background-location review.
- Production signing and release validation.
