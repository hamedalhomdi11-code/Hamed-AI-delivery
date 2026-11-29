# Hamed AI Delivery

Independent courier navigation and restaurant-cluster discovery app. This codebase is intentionally separate from Hamed Smart Delivery.

## Current rebuild architecture

- Native Android / Kotlin / Jetpack Compose UI with a navy-blue-cyan visual system based on the supplied app emblem.
- MapLibre Native dark map rendered inside the app. The driver does not need to open a separate maps app.
- Riyadh food-place and neighborhood ingestion from OpenStreetMap Overpass: restaurants, fast food, cafes, food courts, ice-cream shops, bakeries, and mapped suburbs/neighborhoods within a Riyadh metro bounding area.
- SQLite local cache for food places and neighborhood centroids, including cuisine, opening-hours strings, and explicit OSM delivery/takeaway tags when contributors have mapped them.
- A lightweight clustering engine groups nearby food places and ranks clusters using place density and distance from the driver's current location.
- Automatic destination selection with a score hysteresis; manual destination selection; 20-minute manual override; 30-minute temporary exclusion; automatic reevaluation is rate-limited to avoid rapid destination oscillation; an automatically selected destination is handed off after a five-minute arrival dwell.
- Persistent Android location foreground service with a visible notification; tracking continues after the activity moves to the background until the driver stops it.
- Driver marker, map camera follow, in-app road route display, and separate completed (cyan) / remaining (blue) route strokes.
- Arabic spoken maneuver prompts from route steps, approximate remaining distance/ETA, and automatic recalculation after repeated off-route readings.
- Wi-Fi-only offline map-area download around the driver, using a small zoom-bounded region and visible progress.
- Route distance and approximate remaining distance/time derived from route geometry.
- Unit tests for clustering, exclusion, route distance and route-progress indexing.

## Data truth and limitations

- OpenStreetMap restaurant data is community-contributed POI data. It is not a live feed of delivery orders, restaurant demand, queue volume, courier density, or acceptance probability. Cluster ranking is a geographic-density heuristic, not a claim that orders are waiting there.
- Riyadh data coverage and naming quality vary by neighborhood. Missing or stale OSM places must not be interpreted as an empty restaurant market.
- Overpass public instances and the public OSRM demo are development endpoints, not production service guarantees. Overpass usage policies require caching and conservative request rates. The OSRM demo server is restricted to reasonable non-commercial use, asks clients not to exceed one request per second, and provides no uptime/latency/data-freshness guarantees; it is not suitable for a commercial courier release. Replace it with an owned or commercially licensed routing backend before any commercial rollout.
- OpenFreeMap is used for the initial map style. Production tile hosting, offline regional packs, and service-level agreements still need a selected provider or self-hosted infrastructure.
- OSM data is licensed under ODbL and must retain attribution; see https://www.openstreetmap.org/copyright.
- Location currently runs only while the app is in the foreground. Background tracking/foreground service, turn-by-turn maneuver instructions and spoken prompts, robust route deviation/rerouting, traffic-aware ETA, and physical-device acceptance testing remain to be completed.
- This build is a functional engineering foundation, not a finished production navigation product. No fabricated live order or demand metrics are shown.


## Authoritative Riyadh database
- The app no longer treats Overpass as its primary database and never overwrites the master dataset with a small live query.
- The Android build downloads the exact verified SQLite artifact from Hamed-Smart-Delivery database workflow run #37 (`fec5d95`), verifies its SHA-256 checksum, expands it into the APK assets, and installs it locally on first launch. The pinned source artifact is republished as the `riyadh-db-current` release asset; reduced rebuilds are not allowed to overwrite it.
- First launch extracts the database on an IO thread into app-private storage and opens it read-only. The app uses the existing `places`, `food_density_clusters_v3`, and `food_density_cluster_members_v3` tables directly.
- The verified Library snapshot from 2026-11-26 contains 54,766 active place rows, including 7,778 restaurants, 488 compact restaurant hotspots (4,400 restaurant memberships), and 77,388 total rows across the database's 12 tables. The 77,388 figure is the sum of all table rows, not 77,388 unique businesses.
- The data report describes Riyadh metropolitan bounding-box coverage, not an official city boundary. Cluster layers are algorithmically inferred density areas, not proof of live order demand.
- The data publisher keeps the `riyadh-db-current` GitHub release asset current. Hamed AI Delivery remains a separate Android application and package.

## Courier work loop
- **Start work** starts location tracking, selects the highest-ranked available restaurant hotspot from the bundled database, and calculates an in-app route.
- Arrival within the selected hotspot's adaptive 120–350 m radius starts the five-minute no-order timer; the exit radius adds 100 m hysteresis to avoid GPS flicker.
- If the driver has not marked an order within five minutes, the current hotspot is excluded for 15 minutes and the next candidate is routed automatically.
- **Swap cluster** excludes the current hotspot for 10 minutes and immediately selects/routes to another hotspot.
- **Order received** pauses hotspot selection and the five-minute timer. **Delivered** resumes discovery from the driver's latest GPS position.
- Work and active-delivery flags plus hotspot exclusions persist across app restarts.
- These are driver-confirmed order transitions; the app does not read HungerStation's private order stream or infer that an order was received.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3, Gradle 8.9.

```bash
cd android
gradle testDebugUnitTest assembleDebug
```

APK outputs are ABI-specific under `android/app/build/outputs/apk/debug/`: `app-arm64-v8a-debug.apk` for modern 64-bit Android phones and `app-armeabi-v7a-debug.apk` for compatible 32-bit ARM phones.

GitHub Actions runs unit tests and assembles the debug APK for main and rebuild branches, then publishes `hamed-ai-delivery-debug`.

## Production roadmap

1. Replace public Overpass/OSRM development endpoints with a controlled Riyadh data pipeline and owned/contracted routing service.
2. Expand Riyadh data model with neighborhood boundaries, road restrictions, entrances, opening hours, cuisine, verified phone/branch identities, and freshness/source metadata.
3. Add route steps, spoken maneuver guidance, route deviation detection, safe rerouting, speed/arrival estimates, and persistent foreground tracking.
4. Build demand intelligence only from lawful, consented, real operational signals (not inferred fake order counts).
5. Add offline map packs and incremental cache management.
6. Run field acceptance tests on the target Android devices and sign a production release.

## Engineering rules

1. Never label POI density as live order demand.
2. Never present placeholder coordinates, order counts, traffic, or ETA as live data.
3. Keep location collection opt-in and explain when it is active.
4. Respect provider rate limits, terms, privacy, and OpenStreetMap attribution.
5. Keep backend credentials out of the APK.
6. Validate offline, denied-permission, poor-GPS, provider-timeout, and rerouting states before release.
