# Product specification

## Mission
Help a delivery driver make better, safer, more predictable decisions during a shift while keeping the app calm, quick, and dependable.

## Core journeys
1. Start shift: show location permission, connectivity, battery, and tracking status clearly.
2. Driver home: concise shift summary, task queue, next action, and a large safe interaction target.
3. Navigation: route overview, next maneuver/context, reroute awareness, and a clear handoff to a supported navigation provider when turn-by-turn routing is unavailable.
4. Delivery workflow: pickup checklist, delivery confirmation, and exception reporting.
5. Offline: cache assigned work and essential map/route metadata where licensing permits; queue safe updates for later sync.
6. AI copilot: summarize workload, explain route/priority suggestions, and answer operational questions using server-provided context.

## Safety and privacy
- No hidden or covert tracking.
- Tracking starts only after an explicit user action and required Android permission.
- Persistent notification while a location foreground service is active.
- Stop tracking immediately when the user ends the session.
- Minimize location retention; document retention and deletion behavior before backend launch.
- Never fabricate order, traffic, ETA, or map data. Clearly label estimates and stale data.

## Initial release boundary
The first installable build is a functional UI shell with dashboard, tasks, and settings. Live orders, live routing, and AI answers remain disabled until their APIs and credentials are configured and tested.