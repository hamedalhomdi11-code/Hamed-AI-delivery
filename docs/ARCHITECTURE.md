# Architecture

UI -> ViewModel -> domain/use cases -> repository interfaces -> data sources.
Android framework APIs stay behind platform-facing classes. Network responses are untrusted input and validated. Secrets belong in server-side secret storage, never source code or APK resources.

## Location lifecycle
A user-initiated tracking session requests runtime permissions, starts a foreground service with a persistent notification, publishes location updates at a battery-aware cadence, and stops on explicit end-session. Background execution and notification behavior must comply with the target Android SDK and current platform restrictions.

## Reliability
Use bounded retries with backoff, idempotency keys for mutations, timestamps on cached data, and explicit offline/stale indicators. Do not claim live status when the server has not confirmed it.