# Cache policy

## Inputs

Cache status is calculated from:

- whether cached cities or places exist;
- the newest local `lastUpdated` timestamp;
- the current time supplied through `Clock`;
- the user-selected expiration duration from DataStore.

## Status calculation

```text
no rows or no timestamp        -> EMPTY
age <= expiration             -> FRESH
age <= expiration * 2         -> STALE
age > expiration * 2          -> EXPIRED
```

Negative age caused by clock adjustment is coerced to zero. Doubling uses overflow-safe arithmetic.

## User options

Settings offers 6 hours, 24 hours, and 7 days. The default is 24 hours.

## Presentation

- Fresh cache is displayed normally.
- Stale cache remains usable with a warning and refresh opportunity.
- Expired cache remains visible with stronger freshness guidance.
- Empty cache uses loading, empty, or error presentation depending on the active operation.

Cache eviction deletes only cities and places. Saved snapshots and trips remain; they belong to the account (synced, and removed only on sign-out). 7A: a city is "fresh" when the server last confirmed it, by a pack download or a manifest check that answered 304.
