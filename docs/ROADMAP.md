# Roadmap and acceptance gates

## Phase 0 — repository foundation
- [x] Independent repository discovered and write access verified.
- [x] Product, architecture, privacy, and release boundaries documented.
- [ ] Native Android Gradle project and CI build.
- [ ] First installable UI-shell APK.

## Phase 1 — driver experience
Dashboard, task list, settings, Arabic RTL, accessibility, loading/empty/error states, unit/UI tests, and real-device smoke test.

## Phase 2 — location and maps
Permission education and explicit tracking controls; foreground location service; visible notification; lifecycle tests. Select a map provider only after licensing, offline, and cost review.

## Phase 3 — operations
Authenticated backend contract, task synchronization, exception workflow, offline queue, conflict handling, and observability.

## Phase 4 — AI copilot
Server-side model gateway, strict tool allowlist, grounded responses, privacy controls. AI suggestions are advisory and explain uncertainty.

## Release gate
No release claim until CI succeeds, APK artifact exists, package/signature are verified, install/launch is tested on a real Android device, and critical flows pass.