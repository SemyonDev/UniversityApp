# UniversityApp

An Android app that lists universities in the United Arab Emirates, caches them locally, and shows
a detail screen for each. It's a showcase of **MVI + Clean Architecture** in a multi-module project
that deliberately mixes **Jetpack Compose** and **classic XML/ViewBinding** UIs.

| | |
|---|---|
| Listing screen | Jetpack Compose, Material 3 |
| Details screen | XML + ViewBinding, Material Components |
| Architecture | MVI + Clean Architecture |
| DI | Dagger Hilt (KSP) |
| Networking | Retrofit + OkHttp + Moshi (codegen) |
| Persistence | Room (local cache, destructive migration) |
| Async | Coroutines + Flow |
| Min / target SDK | 26 / 36 |

## What it does

1. You land on the **Listing screen**, which fetches
   [`universities.hipolabs.com/search?country=United Arab Emirates`](http://universities.hipolabs.com/search?country=United%20Arab%20Emirates)
   and caches the response in Room.
2. If the fetch fails:
   - **with cached data** → the cached list shows, plus a persistent *"You're offline - showing
     saved data"* banner;
   - **with no cache** → a full-screen error state with Retry.
3. Tapping a university opens the **Details screen** with a slide transition. No extra API call -
   the selected item rides along with the Intent.
4. Details has a **"Refresh list & go back"** button: it closes Details, returns to the listing,
   and triggers a fresh fetch.

The listing also supports **pull-to-refresh**, and web pages on the Details screen are tappable
links.

## Modules

```
:app                 Composition root: Hilt entry point + single NavHost activity
:feature:listing     Listing screen (Compose) + ListingViewModel + nav_graph.xml
:feature:details     Details screen (XML/ViewBinding) + DetailsViewModel
:core:domain         Pure Kotlin (JVM) - models, use cases, repository contract, typed results
:core:data           Retrofit API, Room database, repository implementation, DI modules
```

## Docs

| Document | Contents |
|---|---|
| [01-architecture.md](docs/01-architecture.md) | Layers, module graph, MVI pattern, navigation |
| [02-data-layer.md](docs/02-data-layer.md) | API, Room, repository, caching, error mapping, threading |
| [03-presentation-layer.md](docs/03-presentation-layer.md) | Both screens, contracts, effects, lifecycle |
| [04-testing.md](docs/04-testing.md) | Test strategy, coverage, how to run everything |
| [05-build-and-tooling.md](docs/05-build-and-tooling.md) | Gradle, AGP 9 built-in Kotlin, Compose stability config, R8, animations |

## Building and running

```bash
./gradlew :app:assembleDebug            # debug build
./gradlew test                          # unit tests
./gradlew connectedDebugAndroidTest     # instrumented tests (needs a device/emulator)
./gradlew :app:assembleRelease          # minified release (R8 + resource shrinking)
```

Needs JDK 17+ to run Gradle (code targets Java 11) and Android SDK 36. The `foojay` toolchain
resolver downloads a matching JDK if you don't have one.

## Design decisions in one line each

- **Single source of truth** - the UI never renders a network response. Fetches write to Room;
  the UI observes Room via `Flow`.
- **Network-first** - the listing always hits the API on landing; the cache is a fallback for
  failures, not a reason to skip the request.
- **Cache-protective writes** - an empty response never wipes a populated cache; the guard lives
  inside one DAO transaction, and a skipped write reports `DataOrigin.CACHE` so the UI never
  presents unconfirmed data as fresh.
- **Durable stale state** - "showing saved data" lives in `ListingState`, so the banner survives
  rotation instead of vanishing with a snackbar.
- **Typed errors** - the data layer maps exceptions to `DomainError { NETWORK, SERVER, UNKNOWN }`;
  no exception types cross the domain boundary.
- **Pure domain** - `:core:domain` is a plain JVM module, so the compiler itself blocks any
  Android dependency.
- **Compose stability without polluting the domain** - UI state types carry `@Immutable`; the
  domain model is declared stable via `compose_stability.conf` instead of a Compose annotation.
- **Direct fragment navigation** - `ListingFragment` calls `findNavController().navigate(...)`
  with arguments built by `DetailsFragment.createArguments()`; the nav graph lives next to the
  navigation source in `:feature:listing`, and no navigator abstraction sits in between.
- **`@Parcelize` needs Kotlin 2.2.20+** - under AGP 9's built-in Kotlin, earlier parcelize versions
  apply cleanly but generate nothing (KT-74420);
  see [05-build-and-tooling.md](docs/05-build-and-tooling.md#parcelize-and-agp-9-built-in-kotlin).
