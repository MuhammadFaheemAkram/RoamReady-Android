# Phase 7B Summary — Shared Trips, Planning, Near Me and Push

## Phase Goal

7A made trips sync across MY devices. 7B makes them a **plan made together**:

- **Shared trips:**
  - The owner shares an invite link (EDITOR or VIEWER) with the Android share sheet.
  - A friend taps it (`roamready://invite/…`), sees who invites them to what, and joins.
  - Owners change roles or remove people; others can leave.
  - Each trip has an activity feed.
- **Planning:**
  - trip dates (calendar days in the city), a day and a note per stop;
  - "Day 2 of 3" in the city's clock;
  - the walking route and its distances, computed on the phone;
  - **Optimize route** and **Split into days** (the server proposes, the traveller applies);
  - **Open in Maps**.
- **Near me:** places within a 5 km walk, from the server, or from the downloaded cities when offline.
- **Push (FCM):** shared-trip changes and trip reminders; a tap opens the trip. Firebase project `roamready-1a9b6`.
- **Settings on the account:** shared-trip alerts, trip reminders, kilometres or miles.

## What Was Implemented

**Room v3** (`MIGRATION_2_3`):
- `itineraries` + `startDate`, `endDate`;
- `itinerary_stops` + `dayIndex`, `note`;
- new `trip_members`.

The migration **resets the pull cursor**. 7A's pulls already carried dates, days, notes and MEMBER changes, but 7A had nowhere to keep them, and its cursor moved past them. Without a cursor, the next sync pulls everything once and fills the new columns. The outbox is untouched.

**Sync:**
- MEMBER changes stored. A full pull replaces the members, which are never edited on the phone.
- Trip dates, stop days and notes stored from TRIP / STOP records.
- New operations `SET_TRIP_DATES`, `SET_STOP_DAY`, `SET_STOP_NOTE`. A null is SENT as `null`: "no dates" must reach the server.
- `Operations.fromProposal`: an operation the server proposed gets a fresh `opId` and is pushed like ours.

**Repositories:**
- `ItineraryRepository`:
  - `setDates`: both or neither, ≤ 30 days; un-schedules stops past a shortened trip, as the server does;
  - `setStopDay`, `setStopNote`;
  - `applyProposals`: local and outbox, in one transaction.
- `SharingRepository` (server first, then a sync): invites (create, preview, accept), change role, remove, leave, activity.
- `PlanningRepository`: optimize and split-days proposals.
- `NearbyRepository`: the API, or haversine over cached places when offline.
- `AccountSettingsRepository`: GET/PATCH `/settings`, one field at a time, cached in DataStore.

**Pure planning code** (`domain/planning`, JVM-tested):
- `RoutePlanner`: the server's formulas (haversine, ×1.3, 80 m/min, half-to-even rounding). It matches the recorded `/route` answer to the metre.
- `TripDays`: status, day count, current day and days until start, in the CITY's time zone.
- `Distances` (KM / MI) and `MapsLinks` (Google Maps walking directions, ≤ 9 waypoints).

**Screens:**
- **Trip** (new):
  - dates with a date-range picker, and the status;
  - days as sections with their route; each stop's walk from the previous one;
  - Day and Note per stop; Optimize / Split dialogs (Apply or keep);
  - Open in Maps (whole trip or one day);
  - People (invite, roles, remove, leave) and Activity.
  - Viewers see no edit controls.
- **Invite dialog:** the preview ("Sara invites you to…, as an editor"), then Join, then the trip opens.
- **Itinerary:** each trip opens its Trip screen; "Join a friend's trip" takes a pasted link.
- **Near me** (from Explore): asks for location (coarse is enough), nearest first.
- **Settings:** a "Trips and notifications" card for the server-side settings.

**Push:**
- `PushChannels` (`trips`, `reminders`), `PushNotifier` (foreground), `RoamReadyMessagingService` (a TRIP_ACTIVITY push also triggers a sync).
- `PushRegistrar` (`PUT /me/devices/{installationId}`, ported from DevJourney).
- The POST_NOTIFICATIONS prompt, asked once.
- `DeepLinks` routes a notification's `tripId` and invite links. It waits for sign-in if needed.
- The google-services plugin is applied only when `app/google-services.json` exists (gitignored).

## Android Concepts Demonstrated

- Custom-scheme deep links (`<intent-filter>` with `roamready://invite`) and `singleTask` + `onNewIntent` (why not `singleTop`: see the live check).
- The Android share sheet (`ACTION_SEND` + `createChooser`); `ACTION_VIEW` for Maps.
- Runtime permissions from Compose (`rememberLauncherForActivityResult`): location (approximate is enough) and POST_NOTIFICATIONS.
- `LocationManagerCompat.getCurrentLocation`: one fresh position, no Play Services dependency.
- Material 3 `DateRangePicker` (UTC-midnight millis ↔ calendar dates).
- FCM: data vs notification payloads, channels, tags that replace, `onNewToken`.
- A Hilt `@EntryPoint` for a Composable outside a ViewModel.

## Offline-First Concepts Demonstrated

- **Compute what you can locally:** route distances and trip days are pure functions of synced data, so they need no request and work offline. Tests prove they equal the server's answer.
- **Server proposes, client applies:** the optimizer's output is just operations, applied through the same outbox as any edit (offline included, once received).
- **Confirmed actions vs optimistic edits:** sharing changes what OTHER people may do, so it waits for the server; trip edits don't.
- **Schema growth with a cursor:** when the app learns to store fields it used to drop, it must pull again from the start.
- **A graceful offline fallback:** Near me answers from the downloads, and says so.

## Data Flow

**An invite, end to end:**

```text
Owner: Trip › People › Invite people › "Link for editors"
  POST /me/trips/{id}/invites {role} -> {url: "roamready://invite/<token>"} (shown once)
  -> share sheet -> a chat app
Friend taps the link -> MainActivity (VIEW intent) -> DeepLinks.inviteToken
  -> app shell (after sign-in): InviteDialog
  POST /invites/preview {token} -> "Sara invites you to Lisbon weekend, as an editor"
  Join -> POST /invites/accept -> SyncEngine.sync(): the pull brings TRIP, STOPs, MEMBERs
  -> navigate to the Trip screen
```

**Optimize:**

```text
Trip › Optimize route -> POST /me/trips/{id}/optimize -> {before, after, savedM, operations: [MOVE_STOP…]}
dialog "Saves 3.7 km of walking" -> Apply
  -> applyProposals: each MOVE_STOP: local sortKey + outbox (new opId), one transaction
  -> sync 2 s later: pushed; other members get them with their pull (and a push)
```

## Live Check (2026-12-04, emulator, dev API)

The 7B build was installed over the 7A install, signed in as `demo@roamready.app`.

1. **Upgrade:**
   - The migration ran and the next sync pulled from the start: "24 updates from the server".
   - "Lisbon weekend" showed 12–13 May 2027, "Starts in 159 days", Day 1 / Day 2 sections, the seed's note "Closed on Tuesdays", and members Demo Traveller (Owner) and Demo Friend (Editor).
   - Activity: "Demo Traveller moved Gulbenkian Museum to day 2".
2. **The route on a test trip** ("7B check", 3 stops in a bad order):
   - The phone said **17.8 km · ~223 min**. The server's optimizer reported 17,773 m / 223 min for the same order.
   - **Optimize:** "Saves 3.7 km", Apply: 14.0 km, and the server has the same order.
3. **Dates and days:**
   - Dates 4–5 Dec: "Day 1 of 2 · Lisbon time".
   - **Split into days:** Day 1 Time Out → Gulbenkian (4.5 km · ~57 min, the server's own total), Day 2 Belém. The server has the same `day_index` values.
   - A note ("Go early") saved and shown.
4. **Invites:**
   - "Invite people › Link for editors" opened the share sheet with "Join my trip "7B check" on RoamReady: roamready://invite/…".
   - A link from Demo Friend, opened with `am start -d roamready://invite/…` while the app was open: the preview ("Demo Friend invites you to "Friend's Paris (7B check)"…, viewer"), then Join, then the Trip screen as a VIEWER with no edit controls.
   - Leave trip: gone from the phone, and the membership is ended on the server.
5. **Near me** at Rossio (a test location provider): Time Out Market **961 m**, Gulbenkian Museum **2.9 km**. Offline: the same answer, labelled "from your downloaded cities".
6. **Settings:** Miles PATCHed the server (`MI`); the trip showed "8.7 mi"; back to KM.
7. **Push:**
   - With the Firebase files in place and the API on `PUSH_PROVIDER=fcm`, the app registered its FCM token: `PUT /me/devices/…` with ANDROID, "1.2.0 (3)", Android 16, Asia/Karachi.
   - The API's test push arrived (channel `trips`, the pin icon).
   - A REAL one: Demo Friend added the Colosseum to a trip shared with the demo account. The worker logged "1 member(s) notified" (FCM 200), and the emulator showed **"Push check (Rome) — Demo Friend added Colosseum"**.
   - **Found:** tapping it while the app was in the background opened Explore, not the trip. The tap launches the LAUNCHER intent with NEW_TASK; with `singleTop`, Android just brings the existing task forward and DROPS the extras (the `tripId`). MainActivity is now `singleTask`, which always delivers the intent to `onNewIntent`. After the fix the tap opens the trip.
8. **Clean-up:** all three test trips deleted; the demo trip untouched; the test location provider removed.

## Interview Notes

- **"How do two people plan a trip together offline?"**
  - Each edit is an operation on one field of one row.
  - The server applies them in arrival order and logs a change per row.
  - Every member's pull brings the others'.
  - Ordering uses fractional keys, so two moves never collide.
- **"Where should a route optimizer run?"**
  - On the server, so every member gets the same answer and the phone ships no solver.
  - It returns operations; the client applies them like user edits.
  - Distances, being cheap and deterministic, are computed on the phone with the same formulas, verified against the server.
- **"How do invite links work without a domain?"**
  - A custom scheme `roamready://invite/<token>`.
  - The server stores only the token's hash, previews it, and enforces expiry and max uses.
  - App Links would need a verified `https` domain.
- **"Your app starts storing a field it used to ignore. What about data already synced?"**
  - Reset the cursor in the migration: one full pull fills it.

## Learning Checklist

- [ ] I can explain why MIGRATION_2_3 resets the pull cursor, and what would break without it.
- [ ] I can explain why trip days are computed in the city's time zone.
- [ ] I can explain why the route is computed on the phone but the optimizer on the server.
- [ ] I can trace an invite link from the share sheet to the friend's Trip screen.
- [ ] I can explain why sharing actions wait for the server but trip edits don't.
- [ ] I can explain the FCM background vs foreground paths, and what `onNewToken` is for.
- [ ] I can explain why a notification tap lost its extras with `singleTop`, and why `singleTask` fixes it.

## Future Improvements

- Check a trip REMINDER push live: it is sent at 18:00 in the trip's city the evening before it starts.
- https App Links for invites once there is a domain.
- A map view of the day's route (the Maps SDK and an API key).
- Revoking an invite link from the app (`DELETE /me/trips/{id}/invites/{inviteId}`).
- Members' activity cached for offline reading.
