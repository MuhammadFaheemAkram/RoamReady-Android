# Architecture

## Goals

RoamReady favors understandable production patterns: local truth, explicit boundaries, observable state, testable time/network policies, and safe failure behavior.

## Layers

- `feature` owns Compose screens, UI models, ViewModels, and one-time effects.
- `domain` owns platform-independent models, repository contracts, and use cases.
- `data` owns repository implementations, mapping, demo initialization, and sync coordination.
- `core` owns Room, DataStore, network abstractions, design system, navigation, dispatchers, and time.
- `di` assembles these boundaries with Hilt.

Dependencies point inward: feature and data depend on domain contracts; domain does not know about Android storage or UI APIs.

## State and events

ViewModels combine repository/use-case Flows into immutable `StateFlow` values. Screens collect them with lifecycle awareness and call ViewModel functions for events. Durable screen state uses `StateFlow`; transient snackbar messages use buffered channels exposed as Flow.

## Data boundaries

```text
CityDto -> CityEntity -> City -> CityUiModel
PlaceDto -> PlaceEntity -> Place -> PlaceUiModel
```

DTOs model transport, entities model persistence, domain models model business meaning, and UI models carry formatted presentation. This keeps a backend or schema change from leaking through the whole app.

## Local truth

Every content observation comes from Room. Settings and sync timestamps come from DataStore. Network calls exist only on refresh paths and can never directly construct screen state.

## Dependency injection

Hilt modules provide the database/DAOs, DataStore, dispatchers/scopes, the Retrofit API and its two OkHttp clients (7A), the token store, the network monitor, repositories, and the sync scheduler. Constructor injection keeps ViewModels and use cases straightforward to test with fakes.

## Trade-offs

The project uses a single app module to keep portfolio navigation approachable. A larger team could split core, domain, data, and features into Gradle modules. WorkManager is deferred until a real periodic synchronization requirement exists.
