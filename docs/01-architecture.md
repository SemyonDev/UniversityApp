# Architecture

Clean Architecture with an MVI presentation layer, split across five Gradle modules. The rule
everything follows: **dependencies point inward**. UI and data depend on the domain; the domain
depends on nothing.

## Layers

```
┌─────────────────────────────────────────────────────────────┐
│  Presentation                                               │
│  :feature:listing (Compose)   :feature:details (ViewBinding)│
│  Intents → ViewModel → State/Effects → View                 │
├─────────────────────────────────────────────────────────────┤
│  Domain  (:core:domain - pure JVM)                          │
│  University, DomainResult, DomainError, DataOrigin          │
│  UniversityRepository (interface), 3 use cases              │
├─────────────────────────────────────────────────────────────┤
│  Data  (:core:data)                                         │
│  Retrofit API + DTO → mappers → Room entity                 │
│  UniversityRepositoryImpl (binds the domain contract)       │
└─────────────────────────────────────────────────────────────┘
```

### Domain (`:core:domain`)

A plain `kotlin("jvm")` module, not an Android library - on purpose. The compiler can't resolve
`android.*` here, so domain purity is enforced, not just promised. It holds:

- `University` - the domain model. No `Parcelable` (that's an Android concern); cross-screen
  transport lives in the presentation layer (see
  [03-presentation-layer.md](03-presentation-layer.md#passing-the-university-between-screens)).
  It **does** carry the cache row `id: Long` - the API has no stable identifier and contains exact
  duplicate records, so the surrogate id is the only collision-proof identity (the listing keys
  its `LazyColumn` on it). Ids regenerate when the cache is rewritten.
- `UniversityRepository` - the contract the data layer implements.
- `DomainResult<T>` - `Success(data)` or `Error(DomainError)`. The error carries **no Throwable**:
  exception types and messages never leave the data layer.
- `DomainError` - `NETWORK`, `SERVER`, `UNKNOWN`. Presentation maps these to strings.
- `DataOrigin` - `NETWORK` / `CACHE`. Both `loadInitial()` **and** `refresh()` report it on
  success; `CACHE` means "the visible data was not confirmed fresh" - either the fetch failed with
  a cache fallback, or an empty payload was rejected to protect a non-empty cache.
- Use cases - `ObserveUniversitiesUseCase`, `LoadUniversitiesUseCase`,
  `RefreshUniversitiesUseCase`. Thin delegates that name the operations and keep ViewModels off
  the repository surface.

No Hilt here. The only DI touch is the framework-agnostic `javax.inject` annotation: each use case
has an `@Inject` constructor, so Hilt builds it on demand wherever a ViewModel asks for one. There's
no Hilt module and nothing in `:app`/`:core:data` has to know the use-case catalog - and the module
still has no Android or Hilt dependency.

### Data (`:core:data`)

Implements `UniversityRepository` and owns Retrofit, Room, Moshi and their DI wiring. Full details
in [02-data-layer.md](02-data-layer.md).

### Presentation (`:feature:listing`, `:feature:details`)

Each feature is its own module with its own Fragment, ViewModel and MVI contract, hosted by the
single activity in `:app`. `:feature:listing` depends on `:feature:details` for the navigation
hand-off (see below). Details in [03-presentation-layer.md](03-presentation-layer.md).

## Module graph

```
                 ┌─────────┐
                 │  :app   │  (composition root)
                 └────┬────┘
        ┌───────┬─────┴──────┬───────┐
        ▼       ▼            ▼       ▼
 :feature   :feature       :core   :core
 :listing──►:details       :data   :domain
    │           │            │
    │           ▼            ▼
    └─────► :core:domain ◄───┘
```

- `:app` depends on everything - the only module allowed to. It hosts the single activity with the
  NavHost.
- `:feature:listing` → `:core:domain` + `:feature:details` (for `DetailsFragment.createArguments()`
  and the result key - the navigation source needs the destination's argument contract).
- `:feature:details` → `:core:domain` only.

## MVI

Every screen uses the same triad, declared in a `*Contract.kt` file:

| Piece | Direction | Purpose |
|---|---|---|
| **Intent** | View → ViewModel | Every user action, as a sealed type. The view calls one `handleIntent()`. |
| **State** | ViewModel → View | One immutable object exposed as `StateFlow`. The view is a pure function of it. |
| **Effect** | ViewModel → View | One-shot events (navigation, snackbars) via a `Channel` - consumed once, never replayed. |

### Listing contract

```kotlin
sealed interface ListingIntent {
    data object ScreenStarted      // sent by the view on entering composition; deduplicated
    data object LoadUniversities   // retry
    data object RefreshUniversities
    data class  SelectUniversity(val university: University)
}

@Immutable
data class ListingState(
    val universities: List<University> = emptyList(),
    val fetchState: FetchState = FetchState.Idle,
    val isStale: Boolean = false,              // showing data the network did not confirm
    val hasLoadedOnce: Boolean = false,        // gates the empty message until the first result
)

@Immutable
sealed interface FetchState {
    data object Idle
    data object Loading                          // full load, nothing better to show
    data object Refreshing                       // content stays visible underneath
    data class  Failed(val error: DomainError)   // full-screen only when the list is empty
}

sealed interface ListingEffect {
    data class  NavigateToDetails(val university: University)
    data class  ShowError(val error: DomainError)
}
```

Four choices worth knowing:

1. **`FetchState` is sealed, not boolean flags.** `isLoading` + `isRefreshing` + `error?` allows
   nonsense combinations (loading *and* refreshing). The sealed type makes them unrepresentable.
2. **The initial load is view-driven, not `init`-driven.** The view sends `ScreenStarted` from a
   `LaunchedEffect`; the ViewModel deduplicates via a **private field** (`initialLoadRequested` -
   deliberately *not* in `ListingState`, because the renderer never reads it and exposing it would
   invite corruption via `copy`). Since the ViewModel survives rotation, a re-sent intent does
   **not** refetch - and "ViewModel with no initial load" stays testable.
3. **Stale is durable state, not an effect.** Whenever a successful load *or refresh* reports
   `DataOrigin.CACHE`, `isStale` flips on and drives a banner that survives rotation. It clears
   only when an operation reports `NETWORK` - confirmed-fresh data.
4. **The state types are `@Immutable`.** True in fact (`val`s, never-mutated lists), and the
   annotation makes that legible to the Compose compiler. `University` itself can't carry the
   annotation - it lives in the pure-JVM domain module - so it's declared stable in
   `compose_stability.conf` instead (see
   [05-build-and-tooling.md](05-build-and-tooling.md#compose-stability-configuration)).

### Why errors travel on two channels

- A **load** failure goes into state (`FetchState.Failed`): the screen has nothing else to show, so
  the error *is* the screen and must survive recomposition.
- A **refresh** failure goes out as an effect (`ShowError` snackbar): the user already has valid
  content on screen; replacing it with an error screen would be worse than a quiet "didn't go
  through".

## Navigation

Single-activity Jetpack Navigation, no abstraction in between. The graph (`nav_graph.xml`) lives
in `:feature:listing` - the navigation source - and `:app`'s `activity_main.xml` references it
through resource merging. `ListingFragment` navigates directly:

```kotlin
findNavController().navigate(
    R.id.action_listing_to_details,
    DetailsFragment.createArguments(university),
)
```

The conventions it follows:

- A **double-tap guard** via the NavController idiom: navigate only while
  `currentDestination == listingFragment`. A second tap arrives after the first navigation moved
  the current destination and is dropped; the guard self-resets on pop.
- The arguments bundle comes from `DetailsFragment.createArguments(university)` - the caller never
  touches the extra key or the `Parcelable` transport, which stay `internal` to `:feature:details`.
- The graph declares no `<argument>` for details on purpose: the transport type is internal to
  `:feature:details`, and declaring it would name that type in a second place.

## The refresh round-trip

Details reports back through the **Fragment Result API** on the NavHost's child FragmentManager;
the result is delivered from `onDestroyView` - i.e. after the pop animation - so the hidden
listing doesn't start recomposing mid-transition.

```
DetailsFragment            DetailsViewModel        ListingFragment          ListingViewModel
     │  Refresh click           │                        │                        │
     ├──handleIntent(Refresh)──►│                        │                        │
     │◄──effect: RefreshAndGoBack                        │                        │
     │  pop via back dispatcher │                        │                        │
     │  onDestroyView:          │                        │                        │
     │  setFragmentResult(      │                        │                        │
     │   RESULT_KEY, refresh)   │  fragment result       │                        │
     │                          └───────────────────────►│ result listener        │
     │                                                   ├──RefreshUniversities──►│
     │                                                   │                        ├─► refresh()
     │                                                   │   Room re-emits        │   writes DB
     │                                                   │◄──new state────────────┤
```
