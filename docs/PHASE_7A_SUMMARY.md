# Phase 7A Summary — Accounts, Server Catalog, City Packs and My Data

## Phase Goal

Until Phase 6, RoamReady talked to a fake service, and every trip and saved place lived only on this phone. Phase 7A connects the app to the real **RoamReady API** (`~/BitFuse/Python/roamready-api`, port 8010) without giving up anything that made it offline-first:

- **Accounts:** sign in, sign up, and a session gate. The tokens are encrypted with the Android Keystore and refreshed silently.
- **The catalog comes from city packs:** "Sync all" checks one manifest (usually a 304) and downloads only the cities that changed. Each pack is verified with SHA-256 before it replaces a single row.
- **My data is synced:** saved places and trips are written to Room first, with an **operation** in an outbox in the same transaction. A WorkManager sync pushes the outbox and pulls what changed on my other phones.
- **Room v2 with a real migration:** v1's trips and saved places are kept, and they are queued so the first sign-in uploads them.
- **Trips can now be renamed, deleted and reordered.** Reordering uses sort keys, so two people reordering offline never renumber each other's stops.

Shared trips, planning, "near me" and push notifications are Phase 7B.

## What Was Implemented

**Networking and accounts** (ported from DevJourney Android, which came from Momentum):
- Retrofit + kotlinx.serialization.
- Two OkHttp clients:
  - public: login, register, refresh;
  - authenticated: `AuthInterceptor` adds the token, `TokenAuthenticator` refreshes it once on a 401, synchronized.
- `EncryptedTokenStore` (DataStore + AES/GCM with an Android Keystore key), `InstallationIdStore`, `SessionLocalDataSource`.
- Sign-in and sign-up screens; `SessionGate` wraps the whole app.
- `ConnectivityNetworkMonitor` (a `callbackFlow` over `ConnectivityManager`) replaces v1's always-online fake.
- `network_security_config`: cleartext HTTP only to the development hosts. `API_BASE_URL` is a BuildConfig field (`-ProamreadyApiBaseUrl=`).

**Room v2** (`MIGRATION_1_2`, checked by `MigrationTest`):

| Table | Change |
| --- | --- |
| `cities`, `places` | + coordinates, time zone, version, place count, attribution |
| `saved_places` | + coordinates |
| `itineraries` | ids `trip-<uuid>` → `<uuid>` (the API's id), + `role` (OWNER / EDITOR / VIEWER) |
| `itinerary_places` → `itinerary_stops` | each stop gets its own UUID; `position` 0, 1, 2 → sort keys `V`, `W`, `X`; + `visitedAt` |
| `pending_operations` (new) | the outbox: one row per operation, as the JSON the API expects |
| `sync_state` (new) | pull cursor, manifest ETag, last sync, last error |
| `city_packs` (new) | which pack (SHA-256) of each city is installed |

The migration also **fills the outbox** with v1's data, in order: `SAVE_PLACE`…, `CREATE_TRIP`, `ADD_STOP`…, `SET_STOP_VISITED`.

**The sync** (`core/sync/`):
- `Operations`: the 9 operations as JSON, each with a new `opId`.
- `LocalWriter`: the row + the operation in one transaction, then `requestSync()`.
- `SyncEngine`: push, then pull, then packs. Details:
  - pushes in batches of 100;
  - on a 422, sends one operation at a time and drops only the bad one;
  - pulls page by page, with the cursor saved in the same transaction;
  - after a REJECTED operation, pulls from the start and replaces local data;
  - after `SYNC_RESET_REQUIRED`, starts over;
  - writes a log entry to the Sync Center.
- `PackSync` + `PackDecoder`: manifest with `If-None-Match`; downloads only changed packs; gunzip; SHA-256 check; installs each city in one transaction; removes retired cities. The new ETag is saved only when every pack is installed.
- `SyncScheduler` (WorkManager): `requestSync()` (2 s debounce), `syncNow()`, a 15-minute periodic sync (Auto sync), all with a network constraint and exponential backoff. `SyncWorker` is built by `RoamReadyWorkerFactory`; `RoamReadyApp` provides the WorkManager configuration.
- `LocalUserData.clear()` on sign-out: deletes my data, keeps the catalog.

**Screens:**
- **Itinerary:**
  - Rename (dialog) and Delete (confirmation, owner only).
  - ↑ / ↓ to reorder.
  - Stops are named by their own id.
  - A trip shared as VIEWER shows no edit controls.
- **Settings:** an Account card (name, email, unsent changes) and Sign out, which warns with the number of unsent changes. "Reset demo data" is gone.
- **Sync Center:** pending changes, the last thing the server refused, and the log of each sync.

**Removed:** `FakeTravelApiService`, `TravelApiService`, `DemoTravelData`, `DemoDataInitializer`, `StartupSyncCoordinator`, `FakeNetworkMonitor`, `ResetDemoDataUseCase`.

## Live Check (2026-12-04, emulator against the dev API)

The real upgrade path, start to finish:

1. **v1 data:**
   - Installed v1 from `main`.
   - Saved Belém Tower, Gulbenkian and Time Out Market.
   - Created a trip with the three as stops and ticked Belém as visited.
2. **Upgrade:**
   - Installed 7A over it: no crash, and the sign-in screen appeared.
   - Signed in as `demo@roamready.app`.
3. **First sync:**
   - **"Sent 8 changes · 24 updates from the server · City packs: Barcelona, Cape Town, Kyoto, Lisbon, New York, Paris, Rome, Tokyo downloaded (5 KB)"**.
   - The 8 changes are v1's queue: 3 saves, the trip, 3 stops and 1 visit.
   - The server got the trip with its 3 stops, Belém visited.
   - The 3 saves were already in the demo account: saving is idempotent, so nothing doubled.
4. **Second sync:** "City packs: up to date (304)".
5. **Rename, reorder and tick** each reached the server within seconds:
   - the title;
   - Time Out Market moved up got key `VV`, between `V` and `W`, and no other stop changed;
   - Gulbenkian visited, with the time it was ticked.
6. **Offline delete:**
   - With Wi-Fi and data off, deleted the trip: gone on the phone, "Pending 1", still on the server.
   - Network back on: WorkManager sent it within 5 s; the server marked the trip deleted; "Pending 0".
   - This also returned the demo account to its own data ("Lisbon weekend").

## Android Concepts Demonstrated

- **Retrofit with `suspend` functions, `Response<T>` for 304s, `@Url` + `@Streaming`** for a file on another path.
- **OkHttp `Authenticator`** for token refresh, synchronized so two 401s don't rotate the refresh token twice.
- **Android Keystore:** a key that can't leave the device; AES/GCM authenticated encryption.
- **`callbackFlow` + `awaitClose`:** a system callback API as a Flow, unregistered when collection stops.
- **WorkManager:**
  - unique work;
  - `APPEND_OR_REPLACE`;
  - a network constraint;
  - exponential backoff;
  - a custom `WorkerFactory`;
  - `Configuration.Provider`, with the manifest removing the default initializer.
- **Room migrations:** `ALTER TABLE ... DEFAULT` matching `@ColumnInfo(defaultValue)`, a table rebuild in Kotlin code, and `MigrationTestHelper` validating against the exported schema.
- **A session gate in Compose:** the UI follows a `StateFlow<Boolean?>`; no navigation calls on sign-in or sign-out.

## Offline-First Concepts Demonstrated

- **Optimistic writes + an outbox:** the screen never waits for the network; the change and its operation commit together.
- **Operations, not snapshots:** two phones renaming a trip and ticking a stop offline both survive, because each operation touches one field.
- **Idempotency keys:** an `opId` made once and stored. A retried push is answered "already done", never applied twice.
- **A cursor saved atomically with the data it covers:** a crash can re-deliver changes (harmless), never skip them.
- **Pending rows win locally:** a pulled change is not applied over a row with an operation still waiting. The next pull brings the merged result. Deletions always apply.
- **When the server refuses, its copy wins:** a rejection triggers a pull from the start, so the phone never keeps a "ghost" change.
- **Content-addressed packs:** immutable files, a tiny manifest, `If-None-Match`, and a hash check before install.
- **Fractional indexing:** reordering changes one row; there is no renumbering to collide.

## Data Flow

**Tick a stop as visited, on a plane:**

```text
Checkbox -> ItineraryViewModel.markVisited(stopId)
  -> ItineraryRepositoryImpl -> LocalWriter.write {
         itinerary_stops.isVisited = true, visitedAt = now     (the screen updates: Room emits)
         pending_operations += SET_STOP_VISITED {opId, stopId, visited, visitedAt}
     }
  -> SyncScheduler.requestSync(): WorkManager waits for a network
... landing ...
SyncWorker -> SyncEngine.sync()
  1. POST /me/sync/push  {"operations": [...]}  -> APPLIED -> removed from the outbox
  2. GET  /me/sync/pull?cursor=…                -> my other phone's changes, saved with the new cursor
  3. GET  /packs/manifest (If-None-Match)       -> 304: the catalog is current
```

**Sync all, when Lisbon's content changed on the server:**

```text
GET /packs/manifest  (If-None-Match: "m-3f2a…") -> 200 + new ETag
lisbon.sha256 != city_packs.lisbon.sha256
GET /static/packs/lisbon.9c1e….json.gz        -> gunzip -> SHA-256 == manifest? -> one transaction:
    cities.lisbon, places of lisbon (replaced), city_packs.lisbon
every pack installed -> sync_state.manifestEtag = the new ETag
```

**Upgrade from v1:**

```text
Room opens roamready.db (version 1) -> MIGRATION_1_2:
  new columns, trip ids without "trip-", stops with UUIDs and keys V/W/X,
  outbox = SAVE_PLACE x3, CREATE_TRIP, ADD_STOP x3, SET_STOP_VISITED
First sign-in -> sync -> the server has v1's trip; the pull brings it back with the server's fields
```

## Important Files Added

| File | Purpose |
| --- | --- |
| `core/network/RoamReadyApi.kt` | the API: me, pack manifest + files, push, pull |
| `core/network/dto/CatalogDtos.kt`, `SyncDtos.kt` | the API's shapes (contract-tested) |
| `core/network/ConnectivityNetworkMonitor.kt` | the real online/offline state |
| `core/auth/*` | tokens (Keystore-encrypted), refresh, installation id |
| `core/database/Migrations.kt` | `MIGRATION_1_2`: keep v1's data, queue it |
| `core/database/entity/ItineraryStopEntity.kt`, `PendingOperationEntity.kt`, `SyncStateEntity.kt`, `CityPackEntity.kt` | the new tables |
| `core/sync/Operations.kt` | the API's operations, built in one place |
| `core/sync/LocalWriter.kt` | row + operation in one transaction |
| `core/sync/SyncEngine.kt` | push → pull → packs |
| `core/sync/PackSync.kt`, `PackDecoder.kt` | manifest, download, verify, install |
| `core/sync/SyncScheduler.kt`, `SyncWorker.kt` | WorkManager |
| `core/sync/LocalUserData.kt` | sign-out cleanup |
| `domain/order/FractionalIndex.kt` | sort keys, ported from the API |
| `feature/auth/*` | sign-in, sign-up, session gate |
| `docs/BACKEND_INTEGRATION.md` | running the app against the API |

## Important Classes Added

| Class | Role |
| --- | --- |
| `SyncEngine` | THE sync; a Mutex so WorkManager, the button and sign-in never overlap |
| `PackSync` | "Sync all" for the catalog: one manifest, only changed packs |
| `LocalWriter` | the only way to change my data |
| `Operations` | `savePlace`, `createTrip`, `addStop`, `moveStop`, … as JSON with an `opId` |
| `FractionalIndex` | `keyBetween(before, after)`, the same answers as the server (311 vectors) |
| `TokenAuthenticator` | silent refresh on 401 |
| `ConnectivityNetworkMonitor` | `Flow<Boolean>` from `ConnectivityManager` |

## Folder Structure Changes

```text
core/
├── auth/            NEW  tokens, refresh, installation id
├── database/
│   └── Migrations.kt NEW
├── network/
│   ├── dto/         NEW  catalog, sync, auth, error shapes
│   ├── RoamReadyApi.kt, AuthApi.kt, ApiErrors.kt, IsoTime.kt
│   └── ConnectivityNetworkMonitor.kt   (Fake* and DemoTravelData removed)
└── sync/            NEW  outbox, engine, packs, WorkManager
domain/order/        NEW  FractionalIndex
feature/auth/        NEW  sign-in, sign-up, session gate
```

## Interview Notes

- **"How does your app sync offline edits?"**
  - Every edit writes the row AND an operation in one Room transaction.
  - WorkManager pushes the outbox when online.
  - Operations carry a client-made `opId`, so retries are idempotent.
  - Then the app pulls changes since a cursor, saved atomically with the rows.
- **"What if the server rejects an offline change?"**
  - The operation is dropped and the reason shown.
  - The app pulls from the start and lets the server's copy replace its own, so there is no ghost state.
- **"How do you order a list that several devices edit offline?"**
  - Fractional sort keys: a move writes one key between its neighbours.
  - Integer positions renumber every row and collide.
- **"How do you ship catalog updates to an offline app?"**
  - Content-addressed packs and a small manifest with an ETag.
  - The common case is one 304.
  - A pack is verified with SHA-256 before install; the ETag is saved only after every pack succeeded.
- **"How did you migrate existing users?"**
  - A hand-written Room migration that kept v1's trips and saved places, gave stops ids and sort keys, and queued everything for upload at the first sign-in.
  - `MigrationTestHelper` checks it against the exported schema.

## Learning Checklist

- [ ] I can explain why the outbox write and the row write must be one transaction.
- [ ] I can explain why the pull cursor lives in Room and not DataStore.
- [ ] I can trace a push retried after a timeout and say why it isn't applied twice.
- [ ] I can compute `keyBetween("V", "W")` and explain why a move changes one row.
- [ ] I can explain the 304 path of "Sync all", and why the ETag is saved last.
- [ ] I can explain what `MigrationTestHelper.runMigrationsAndValidate` checks.
- [ ] I can explain why `TokenAuthenticator` synchronizes the refresh.
- [ ] I can explain why WorkManager needs a custom `WorkerFactory` here.

## Future Improvements

- **7B:**
  - shared trips (invites, members, activity);
  - trip dates and days, route, optimize, split into days;
  - "Near me";
  - FCM.
- Drag-and-drop reordering (the repository already does a "move between neighbours").
- Expedited work for the first sync after a local change while the app is in the foreground.
- Download only the cities a traveller marks for offline use, rather than all of them, once the catalog has hundreds of cities.
- A "conflicts" list in the Sync Center that keeps the refused change's details, not only its message.
