# Data model

Room version 3 (Phase 7B). `MIGRATION_1_2` keeps everything v1 stored; `MIGRATION_2_3` adds trip dates, a stop's day and note, and trip members (and resets the pull cursor so they are filled).

## Remote DTOs (`core/network/dto`)

`CityDto`, `PlaceDto`, `PackManifestDto`, `CityPackDto`, the sync shapes
(`PushRequestDto`, `PullResponseDto`, `ChangeDto`, `TripRecordDto`,
`StopRecordDto`, `SavedPlaceRecordDto`) and the auth shapes. Contract tests
parse the API's recorded answers with them.

## The catalog (everyone's; replaced by packs; kept on sign-out)

- `CityEntity`: overview, tips, coordinates, time zone, version, and `lastUpdated` (when the server last confirmed it).
- `PlaceEntity`: city, category, rating, coordinates, attribution.
- `CityPackEntity`: which pack (SHA-256, version) of each city is installed.

## My data (the account's; synced; wiped on sign-out)

- `SavedPlaceEntity`: a snapshot of the place and when it was saved.
- `ItineraryEntity`: a trip; its id is a UUID made on the phone (the same on the server); `role` is OWNER, EDITOR or VIEWER.
- `ItineraryStopEntity`: a stop with its own UUID, a snapshot of the place, a `sortKey` (fractional index, byte order), visited + `visitedAt`.
- `ItineraryEntity` (7B): + `startDate`, `endDate`, plain calendar dates in the city.
- `ItineraryStopEntity` (7B): + `dayIndex` (1 = the first day), `note`.
- `TripMemberEntity` (7B): who is in a trip (name, role, joined), from the pull's MEMBER changes; read-only here.
- `PendingOperationEntity`: the outbox, one operation per row, as the JSON the API expects, in order (`seq`).
- `SyncStateEntity`: the pull cursor, the manifest's ETag, last sync, last error.

Snapshots deliberately survive catalog changes.

## Operational

`SyncLogEntity` records each sync: what was sent, what came back, which packs
were downloaded. The last successful and failed sync times live in DataStore.

## Domain models

`City`, `Place`, `Itinerary` (+ `role`, `canEdit`, `isOwner`), `ItineraryPlace`
(+ `stopId`, `sortKey`), `SyncState` (+ pending count, last error),
`AppSettings`, `Account`. Independent of Room, Retrofit and Compose.
