# Hamed AI Delivery

Independent Android courier navigation and restaurant-hotspot discovery app. This project is separate from Hamed Smart Delivery and uses its authoritative Riyadh SQLite dataset as an immutable local source.

## Current alpha architecture

- Native Kotlin + Jetpack Compose UI, Arabic/English toggle, RTL/LTR-ready labels, navy/cyan glass-inspired visual design.
- Embedded MapLibre map; navigation is drawn and animated in-app rather than handed off to another maps app.
- Exact authoritative Riyadh SQLite snapshot downloaded and SHA-256 verified during CI, then bundled into the APK and installed into app-private storage on first launch.
- Local data source uses the `places`, `food_density_clusters_v3`, and `food_density_cluster_members_v3` tables. CI validates SQLite integrity and expected record counts before packaging.
- Full-city ranking considers all eligible Riyadh restaurant hotspots; map markers are filtered to a 3 km radius around the live driver location so distant clusters do not clutter the map.
- Automatic hotspot recommendation scores proximity, restaurant count, and cluster compactness. It is a geographic density heuristic, not a live-demand prediction.
- Work loop: Start work → route to recommended hotspot → arrival dwell of five minutes → automatic 15-minute exclusion and next hotspot if no order is marked → manual switch with 10-minute exclusion → order received pauses hotspot search → delivered resumes discovery at the latest GPS position.
- Location runs in an Android foreground service with a persistent notification while tracking is active.
- Navigation uses a heading-rotating driver arrow, tilted heading-up camera, lower-screen vehicle position to expose more road ahead, and separate completed (cyan) / remaining (blue) route lines.
- Route deviation is measured against road segments rather than sparse route vertices. Two consecutive reliable GPS fixes more than 35 m from the route trigger recalculation; a single reliable fix beyond 90 m triggers immediate recovery, with an 8-second cooldown. Route progress uses local segment projection to avoid jumping between distant parts of a loop.
- Arabic and English route maneuver text, optional speech switch, and playful non-abusive voice personality in both languages.
- Android share intents accept shared URLs/text. While an order is active, the app attempts to resolve Riyadh coordinates from common map-link formats or a shared address, then calculates the destination route inside the app.
- Wi-Fi-only offline map-area download with progress display.

## Riyadh database snapshot

- 12 tables; 77,388 total table rows; 54,766 active place records; 7,778 restaurants; 488 precomputed restaurant hotspots; 4,400 restaurant-to-hotspot memberships.
- 77,388 is the sum of rows across all tables, not the number of unique businesses.
- The data represents the verified Riyadh metropolitan coverage snapshot. Hotspot centers and radii come from the existing density-cluster tables.
- The app never overwrites the authoritative database with a reduced Overpass query. Community POI density does not indicate live order demand, courier presence, or guaranteed order probability.

## Important limits

- HungerStation's private order stream is not integrated. The courier explicitly taps **وصلني طلب** and **تم التوصيل**.
- Shared-link support depends on the provider's shared URL exposing coordinates or a resolvable address. Some authenticated, opaque, or app-internal links may not expose a destination; these are reported instead of fabricating coordinates.
- The public OSRM demo is still the route engine in this alpha. It has no uptime/latency guarantee and is not suitable as a commercial production dependency. Replace it with a controlled or commercially licensed routing backend.
- OpenFreeMap tiles require network access for uncached areas. Offline regional coverage and tile licensing need validation before any city-wide offline promise.
- The build is a debug APK, not a production-signed release. Physical-device acceptance is still required.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Gradle Plugin 8.7.3, Gradle 8.9.

```bash
cd android
gradle testDebugUnitTest assembleDebug
```

ABI-specific debug APKs are generated under `android/app/build/outputs/apk/debug/` for ARM64 and ARMv7.

## Release acceptance

1. Install on the actual target Android phone and verify location permissions, foreground notification, GPS heading, and camera follow.
2. Drive a safe test route and verify rapid off-route recalculation, map progress colors, and spoken instructions.
3. Verify the 3 km marker window expands/contracts as the driver moves while full-city hotspot ranking remains available.
4. Verify order received clears the hotspot route and all hotspot markers; delivery completion restarts discovery; stop work clears every route overlay.
5. Share representative HungerStation destination links into the app during an active order and verify route resolution; record unsupported link formats.
6. Replace public routing and map services with production-supported infrastructure, then complete privacy, licensing, battery, and production-signing reviews.
