# Sync strategy

Phase 7A replaced the fake service with the RoamReady API. Two kinds of data
sync in two different ways.

## The catalog: city packs

Cities and places are everyone's data, read-only for travellers. They arrive as
**packs**: one gzipped JSON file per city (the city and all its places), named
by its SHA-256 and never changed.

1. `GET /packs/manifest` with `If-None-Match: <our ETag>`. Usually a **304**: nothing changed anywhere.
2. Otherwise, for each city whose `sha256` differs from `city_packs`: download the file, gunzip, check its SHA-256, and replace the city and its places in ONE transaction.
3. Cities that left the manifest were retired and are removed (trips and saved places keep their snapshots).
4. The new ETag is saved only when every pack is installed, so a failed download is retried by the next check.

A city's refresh button and "Sync all" use the same path (`PackSync`).

## My data: an outbox and a pull cursor

Saved places and trips belong to the account.

- **Every change** goes through `LocalWriter`: the Room row AND an operation (`SAVE_PLACE`, `CREATE_TRIP`, `ADD_STOP`, `MOVE_STOP`, `SET_STOP_VISITED`, …) in `pending_operations`, in ONE transaction. The screen updates at once; nothing waits for the network.
- **Push:** the outbox, oldest first, 100 per request. Each operation has an `opId` made once, so a retried push isn't applied twice. APPLIED and REJECTED are both removed from the outbox; a rejection's message is shown in the Sync Center.
- **Pull:** changes since the cursor, page by page; each page and the new cursor are saved in one transaction.
- **After a rejection** (or `SYNC_RESET_REQUIRED`, or the first sync after sign-in) the pull starts from the beginning and the server's copy replaces ours, except rows with operations still waiting.
- **A pulled change is not applied over a row with a pending operation**: that row is newer here, and the next pull brings the merged result. Deletions always apply.

## 7B: what else the pull carries

- **MEMBER changes** (`"<tripId>:<userId>"`): who is in each trip. They are never edited on the phone, so a full pull replaces them all.
- **Trip dates** and **a stop's day and note**: stored from the TRIP and STOP records.
- **The new operations** `SET_TRIP_DATES`, `SET_STOP_DAY`, `SET_STOP_NOTE` go through the outbox like any edit, offline included.
- **Optimize / Split into days:** the server PROPOSES operations, and the app applies them like the traveller's own (each gets a new `opId`).
- **Sharing** (invites, roles, leaving) is NOT in the outbox. It changes what other people may do, so it waits for the server, then a sync brings the result.
- **The cursor reset:** `MIGRATION_2_3` sets the pull cursor to null. 7A's pulls dropped these fields and moved past them, so one full pull fills the new columns.
- **A TRIP_ACTIVITY push** received in the foreground triggers a sync at once.

## When it runs (WorkManager)

| Trigger | Work |
| --- | --- |
| A local change | `requestSync()`: one sync 2 s later (ten taps = one sync) |
| Sign-in, app start while signed in | `syncNow()` |
| Auto sync on | every 15 minutes |
| "Sync all now" | the same `SyncEngine.sync()`, run directly to show its result |

Every work request needs a network connection (it waits otherwise, even after
the app is closed) and backs off exponentially (10 s, 20 s, 40 s…) after a
failure. A `Mutex` keeps two syncs from overlapping. Sign-out cancels all of it.

## Network state

`ConnectivityNetworkMonitor` turns `ConnectivityManager` callbacks into a
`Flow<Boolean>` (offline banner, button states). "Online" doesn't promise the
API answers; the sync treats those failures as retryable.

## Failure handling

- Offline / timeout / 5xx / 429: the sync stops, nothing is lost, WorkManager retries.
- 401 after a failed refresh: signed out (the session gate shows sign-in).
- A malformed push (422): sent one operation at a time; only the bad one is dropped.
- A pack that fails its hash: not installed; the next sync downloads it again.
- An unreadable answer or a newer pack format: the Sync Center asks to update the app.
