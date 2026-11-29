# Architecture decisions

## Technology
- Kotlin and Jetpack Compose for Android.
- Android APIs for runtime permissions, location lifecycle, notifications, and background execution.
- Room/SQLite for durable local data.
- HTTPS API boundary for remote services.
- Python reserved for server-side analysis/model orchestration when useful.
- C++ excluded until profiling proves a CPU-bound bottleneck that justifies JNI complexity.

## Layers
1. Presentation: Compose screens and UI state.
2. Domain: use cases and typed business rules.
3. Data: repositories, local persistence, and remote data sources.
4. Platform: location, notifications, connectivity, and background execution.

## Trust and safety
- Distinguish demo, cached, stale, and live data.
- Never claim GPS or AI is active unless the provider reports a healthy active state.
- Never store API keys in source control or the Android package.
- Location tracking is opt-in, visible, stoppable, and accompanied by the required foreground-service notification.
