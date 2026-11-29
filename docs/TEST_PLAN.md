# Hamed AI Delivery — test and acceptance plan

## Automated CI checks

- [x] Gradle unit tests and Android APK assembly pass in GitHub Actions.
- [x] Android build downloads the pinned authoritative Riyadh database release and verifies its SHA-256.
- [x] CI runs SQLite integrity and record-count assertions before packaging the database.
- [x] APK embeds the complete SQLite database as a local asset; no first-run database download is required.
- [x] The bundled database has 12 tables and 77,388 total table rows: 54,766 active place records, 7,778 restaurants, and 488 compact restaurant hotspots in `food_density_clusters_v3`.
- [x] Unit tests cover route geometry, distance calculations, the five-minute arrival wait, order-active pause behaviour, 10/15-minute exclusion durations, and distance-first hotspot ranking.
- [x] Debug APKs are produced for ARM64 and ARMv7.

## Physical Android acceptance — still required

- [ ] Install both APK variants on compatible physical devices and verify clean launch.
- [ ] Confirm the first-launch SQLite extraction completes and the database integrity/counts shown by the app match CI.
- [ ] Confirm Arabic RTL, status-bar insets, navigation-bar insets, and no overlap among header text, map controls, target card, and bottom action rows.
- [ ] Confirm red error banners disappear automatically and do not remain until another message arrives.
- [ ] Confirm the map uses the light style during daytime and dark style at night.
- [ ] Grant location permission and verify the live marker follows the actual GPS position.
- [ ] Tap **بدء العمل** and verify the app selects a suitable nearby restaurant hotspot from the bundled 488-cluster layer and routes to it without manual search.
- [ ] Verify route line progress: completed portion and remaining portion use different colors, with distance and ETA updating as the driver moves.
- [ ] Verify arrival inside the hotspot's adaptive 120–350 m radius starts the five-minute waiting timer and the larger exit radius prevents GPS jitter from repeatedly resetting it.
- [ ] With no order marked, verify expiry after five minutes excludes the current hotspot for 15 minutes and automatically routes to another eligible hotspot.
- [ ] Tap **تبديل التجمع** and verify the current hotspot is excluded for 10 minutes and a different route is selected.
- [ ] Tap **وصلني طلب** and verify automatic hotspot switching and the five-minute timer stop while the delivery is active.
- [ ] Tap **تم التوصيل** and verify discovery restarts from the latest GPS location.
- [ ] Force-stop/reopen the app and verify work/order state and exclusion timers are restored safely.
- [ ] Test GPS accuracy, battery use, route recalculation, and map rendering on more than one Android manufacturer.
- [ ] Test weak connectivity, loss of routing service, and offline-map availability.

## Data and behaviour boundaries

- The app uses the exact verified Hamed Smart Delivery run #37 SQLite artifact, republished at `riyadh-db-current`. Hamed AI Delivery remains a separate Android application and package.
- Restaurant hotspot locations are derived from the database's precomputed density clusters. They indicate mapped restaurant concentration, not live HungerStation demand or guaranteed order probability.
- HungerStation does not expose an integrated order feed in this build. The driver must press **وصلني طلب** and **تم التوصيل**; the app must not pretend to detect these events automatically.
- The current OSRM public demo routing endpoint is a development dependency with no uptime or commercial-use guarantee. Replace it with a controlled or commercially licensed routing backend before commercial release.
- OpenFreeMap map tiles require network access for uncached areas. Offline map coverage and licensing must be validated before promising city-wide offline navigation.
- The current APKs are debug builds, not production-signed releases.

## Release blockers

- Physical-device acceptance above.
- Production routing backend and service-level guarantees.
- Production signing, privacy review, and battery/background-location review.
- Validation of the map-tile and offline-map provider for the intended commercial use.
