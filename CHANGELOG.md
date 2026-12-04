# Changelog

All notable changes to RoamReady are documented here.

## 1.1.0 — 2026-12-04 (Phase 7A, `feature/api-binding`)

- Connected to the RoamReady API: sign in, sign up, sign out, and a session gate; tokens encrypted with the Android Keystore and refreshed silently.
- The catalog now comes from offline city packs: one manifest check (usually a 304), only changed cities downloaded, each verified with SHA-256.
- Saved places and trips sync across devices: changes are saved locally with an operation in an outbox and synced by WorkManager (push, then pull with a cursor).
- Room v2: a migration keeps v1's trips and saved places and uploads them at the first sign-in.
- Trips can be renamed, deleted and reordered; shared trips show your role.
- Real network monitoring (ConnectivityManager); Settings shows your account and unsent changes.
- Removed the fake service, demo seeding and "Reset demo data".

## 1.0.0 — 2026-06-21

- Added Room-backed city, detail, place, saved-place, and itinerary experiences.
- Added manual and startup synchronization through a fake travel API.
- Added explicit cache freshness, network, timestamp, count, and sync-log diagnostics.
- Added DataStore-backed appearance, auto-sync, and cache-expiration settings.
- Added demo reset, comprehensive tests, architecture documentation, and CI.
