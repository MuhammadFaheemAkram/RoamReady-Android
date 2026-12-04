# Offline-first

## What offline-first means here

Offline-first does not merely mean showing an old response when a request fails. It means local storage is the normal read path online and offline.

## Why Room is the single source of truth

If the UI sometimes reads a network response and sometimes reads Room, ordering, loading, and conflict behavior become ambiguous. RoamReady instead exposes Room `Flow`s from repositories. The same path renders initial cache, refreshed cache, restored process state, and offline browsing.

## Read flow

```text
Room DAO Flow -> repository -> use case -> ViewModel StateFlow -> Compose
```

Cached rows can render immediately. Search and category filters operate on emitted local domain models and do not require connectivity.

## Refresh flow

```text
Network check -> fake API -> DTO mapping -> Room transaction -> DAO emission
```

The repository fetches before replacing rows. A request failure therefore cannot erase a useful cache. Successful writes are transactional so observers do not see a half-updated city/place graph.

## User-owned offline data

Saved places and itinerary items store snapshots instead of foreign-keying replaceable cache rows. Clearing downloaded content therefore keeps these records readable. 7A: they are also synced with the server through an outbox (see SYNC_STRATEGY.md), and removed from the phone only on sign-out.

## Stale data

Stale and expired rows remain visible because old travel information is often more useful than no information. Banners and chips communicate risk, manual refresh remains available online, and errors can be shown alongside preserved content.
