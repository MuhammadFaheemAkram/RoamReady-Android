# Roadmap

## Completed

- Phase 1: Compose, Hilt, navigation, theme, and project foundation.
- Phase 2: Room, DataStore, fake API, network abstraction, repositories, and demo data.
- Phase 3: offline-first Explore and City Detail.
- Phase 4: places, filtering, saved snapshots, and offline saved access.
- Phase 5: itinerary CRUD, Sync Center, cache clearing, and sync logs.
- Phase 6: settings, reactive themes, auto-sync policy, demo reset, final docs, and CI.
- Phase 7A (`feature/api-binding`): the RoamReady API. Accounts and a session gate; the catalog from city packs (manifest + SHA-256-checked downloads); saved places and trips synced through an outbox and a pull cursor (WorkManager); Room v2 with a migration that keeps and uploads v1's data; ConnectivityManager monitoring; itinerary rename, delete and reorder. See [PHASE_7A_SUMMARY.md](PHASE_7A_SUMMARY.md).

- Phase 7B (`feature/api-binding`): shared trips (invite links, preview and join, roles, leave, activity); trip dates and days, notes, the route computed on the phone, Optimize route and Split into days (server proposals), Open in Maps; Near me (offline fallback); FCM push (Firebase project `roamready-1a9b6`); account settings (alerts, reminders, KM/MI). Room v3. See [PHASE_7B_SUMMARY.md](PHASE_7B_SUMMARY.md).

## Next

- iOS 7A / 7B (the same API; Android is the spec).

## Later candidates

- Drag-and-drop reordering (the repository already moves a stop between neighbours).
- Add paging for a larger catalog; download only the cities marked for offline use.
- Add process-death navigation tests.
- Add accessibility, localization, screenshot regression, and baseline profile work.
- Split features into Gradle modules when team or build scale justifies it.
