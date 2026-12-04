# RoamReady

RoamReady is a production-inspired offline-first Android travel guide. It is a portfolio project for learning modern Android architecture, practicing resilient data flows, and discussing practical offline trade-offs in interviews.

**This branch (`feature/api-binding`, Phases 7A and 7B)** connects the app to the real RoamReady API (`~/BitFuse/Python/roamready-api`): accounts, offline city packs, saved places and trips synced across devices (7A); shared trips, trip planning, Near me and push (7B). `main` keeps the original fake-service version. See [Backend integration](docs/BACKEND_INTEGRATION.md), [Phase 7A](docs/PHASE_7A_SUMMARY.md) and [Phase 7B](docs/PHASE_7B_SUMMARY.md).

The central rule is simple:

> The UI observes Room. The remote API updates Room. The remote API never drives the UI directly.

## Why offline-first matters

Travel is exactly when connectivity becomes unreliable, expensive, or unavailable. RoamReady renders cached content immediately, keeps saved places and itineraries usable without a connection, and makes freshness visible instead of hiding it behind a spinner.

## Features

- Browse and search cached cities.
- View city details, travel tips, and popular places offline.
- Search and filter places by category.
- Save denormalized place snapshots for durable offline access.
- Create itineraries, add or remove saved places, and mark visits offline.
- Inspect connectivity, cache freshness, counts, timestamps, and sync logs.
- Manually refresh all remote content through a transactional Room update.
- Clear replaceable cache while retaining saved places and itineraries.
- Persist dark mode, dynamic color, auto-sync, and cache expiration settings.
- (7A) Sign in or create an account; the app is behind a session gate.
- (7A) Download cities as offline packs: one manifest check, only changed cities, each verified with SHA-256.
- (7A) Sync saved places and trips across devices through an outbox (works offline, sends later) and a pull cursor.
- (7A) Rename, delete and reorder trips; trips shared with you show your role.
- (7B) Share a trip with an invite link; join from a link; roles, leaving, and the trip's activity.
- (7B) Trip dates and days, notes, the walking route, Optimize route and Split into days, Open in Maps.
- (7B) Near me (offline too), push notifications, and account settings (alerts, reminders, KM/MI).

## Tech stack

- Kotlin, Coroutines, Flow, and StateFlow
- Jetpack Compose and Material 3
- MVVM with clean architecture-inspired boundaries
- Hilt dependency injection
- Room with exported schema history
- DataStore Preferences
- Navigation Compose
- (7A) Retrofit, OkHttp, kotlinx.serialization; WorkManager; Android Keystore
- ConnectivityManager-backed network monitoring
- JUnit, Turbine, Room instrumentation tests, and Compose UI tests
- GitHub Actions CI

## Architecture overview

```text
Compose screen
    <- immutable StateFlow
ViewModel
    <- Flow / suspend use cases
Domain use cases
    <- repository contracts
Repositories
    <- Room Flow + DataStore Flow
Room / DataStore (local truth)

Refresh path only:
Fake Travel API -> DTO -> Entity -> Room transaction -> Room Flow -> UI
```

Feature screens are mostly stateless. They render UI state and send events to ViewModels. Domain code does not depend on Compose, Room, or DataStore, and remote DTOs never cross into UI state.

See [Architecture](docs/ARCHITECTURE.md) and [Offline-first design](docs/OFFLINE_FIRST.md) for the deeper walkthrough.

## Offline-first data flow

1. A screen collects a ViewModel `StateFlow` with `collectAsStateWithLifecycle`.
2. The ViewModel observes a use case.
3. The repository returns a Room `Flow`, so cached data appears immediately.
4. Manual refresh or startup auto-sync checks `NetworkMonitor` and calls `TravelApiService`.
5. DTOs are mapped and written to Room inside a transaction.
6. Room emits the new rows and the screen updates automatically.
7. A refresh failure preserves and continues displaying valid cached rows.

## Package structure

```text
co.bitfuse.roamready/
├── core/
│   ├── common/       # dispatchers and time abstractions
│   ├── database/     # Room database, entities, and DAOs
│   ├── datastore/    # preference and sync metadata storage
│   ├── designsystem/ # theme and reusable Compose components
│   ├── navigation/   # routes and application shell
│   └── network/      # fake API, demo data, and network monitor
├── data/
│   ├── mapper/       # DTO/entity/domain transformations
│   ├── repository/   # offline-first repository implementations
│   └── sync/         # demo seeding and startup sync policy
├── domain/
│   ├── model/        # platform-independent business models
│   ├── repository/   # repository contracts
│   └── usecase/      # focused observations and mutations
├── feature/          # screen, UI state, and ViewModel packages
└── di/               # Hilt modules
```

## The API (7A)

Up to Phase 6 a fake service served three hardcoded cities. Phase 7A replaced it with `RoamReadyApi` (Retrofit) against the RoamReady API, without changing the central rule: repositories still write responses to Room first, and the UI still only observes Room. The catalog arrives as city packs; saved places and trips sync through an outbox of operations. Run the API and point the app at it as described in [Backend integration](docs/BACKEND_INTEGRATION.md).

## Room cache and local ownership

Cities and places are replaceable remote cache (from packs). Saved places and trip stops are denormalized snapshots, so normal cache eviction cannot destroy user-owned offline data. They belong to the signed-in account: synced with the server, and removed from the phone on sign-out (after a warning if changes are still unsent).

The Room schema is exported to [`app/schemas`](app/schemas) for review and future migrations. See [Data model](docs/DATA_MODEL.md).

## Sync strategy

- Every change to saved places and trips writes the Room row and an operation in the outbox in one transaction; WorkManager sends it when online.
- One sync = push the outbox, pull what changed since the cursor, then check the pack manifest and download only the cities that changed.
- It runs 2 s after a change, at sign-in and app start, every 15 minutes with Auto sync, and from "Sync all now".
- Cache clearing removes the downloaded cities (they come back at the next sync) but keeps saved places and trips.
- Details: [Sync strategy](docs/SYNC_STRATEGY.md).

## Cache policy

The expiration duration is configurable as 6 hours, 24 hours, or 7 days.

| Status | Meaning | UI behavior |
|---|---|---|
| Fresh | Age is within expiration | Normal cached presentation |
| Stale | Age is between 1× and 2× expiration | Content remains visible with a warning |
| Expired | Age exceeds 2× expiration | Content remains visible with stronger refresh guidance |
| Empty | No cached rows or timestamp | Empty/loading/error path |

See [Cache policy](docs/CACHE_POLICY.md) for calculation details.

## Build and test

Use a current Android Studio release and JDK 17:

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
```

The test suite covers cache calculation, search/filter behavior, settings updates, refresh and sync behavior, Flow emissions, Room CRUD, ViewModel state/effects, and Compose state rendering. 7A adds API contract tests on recorded answers, the sort-key port checked against the server's own outputs, the v1 → v2 migration, and the sync engine against a fake server. See [Testing](docs/TESTING.md).

## Screenshots

Screenshot capture guidance and placeholders are in [Screenshots](docs/SCREENSHOTS.md).

## Documentation

- [Architecture](docs/ARCHITECTURE.md)
- [Offline-first design](docs/OFFLINE_FIRST.md)
- [Sync strategy](docs/SYNC_STRATEGY.md)
- [Cache policy](docs/CACHE_POLICY.md)
- [Testing](docs/TESTING.md)
- [Data model](docs/DATA_MODEL.md)
- [Roadmap](docs/ROADMAP.md)
- [Backend integration](docs/BACKEND_INTEGRATION.md)
- [Phase summaries](docs/PHASE_6_SUMMARY.md), [Phase 7A](docs/PHASE_7A_SUMMARY.md), [Phase 7B](docs/PHASE_7B_SUMMARY.md)

## Roadmap

The six original phases are complete; Phases 7A and 7B (this branch) connect the RoamReady API. Details live in [Roadmap](docs/ROADMAP.md).

## Contributing

Issues and focused pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md), the [Code of Conduct](CODE_OF_CONDUCT.md), and [Security policy](SECURITY.md) first.

## License

RoamReady is available under the [MIT License](LICENSE).
