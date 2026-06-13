# Testing

Fast JVM unit tests (run on every change) plus instrumented tests (need a device/emulator).
Libraries: JUnit 4, MockK, `kotlinx-coroutines-test`, Turbine, Compose UI test,
AndroidX test runner.

## Running

```bash
./gradlew test                                  # all JVM unit tests
./gradlew :feature:listing:testDebugUnitTest    # one module
./gradlew connectedDebugAndroidTest             # instrumented (device/emulator attached)
```

## Unit tests (JVM)

### `:core:domain`

| Test class | Covers |
|---|---|
| `LoadUniversitiesUseCaseTest` | Delegation to `loadInitial()`; `DataOrigin.NETWORK` / `CACHE` / error propagation |
| `RefreshUniversitiesUseCaseTest` | Delegation to `refresh()`, error propagation |
| `ObserveUniversitiesUseCaseTest` | Delegation to `observeUniversities()` |

Use cases are thin delegates, so these are mostly contract pins - they fail when someone changes
the wiring.

### `:core:data`

**`UniversityRepositoryImplTest`** - the heart of the caching behavior:

- `loadInitial` **always** hits the network, even with a populated cache (network-first; prevents
  regressing to cache-first).
- Falls back to `Success(DataOrigin.CACHE)` when the network fails and the cache has rows.
- Returns a `NETWORK` error when both network and cache are empty/failed.
- Survives a **throwing `dao.count()`** - a broken cache check is treated as "no cache" and the
  original network error surfaces instead of a crash.
- `refresh` replaces the cache and fails loudly even when cache exists.
- **A guarded empty payload reports `Success(DataOrigin.CACHE)`, never `NETWORK`** - pinned for
  both `loadInitial` and `refresh`, so unconfirmed data can't be presented as fresh (the UI would
  otherwise clear its stale banner on a write that never happened).
- **Records missing `name`/`country` are dropped, not fatal** - a dirty record costs one row, the
  rest of the response is written (captured via a MockK `slot` on the DAO write).
- Exception mapping: `IOException → NETWORK`, `HttpException(500) → SERVER`,
  `IllegalStateException → UNKNOWN`.

Dispatcher convention used here (and worth copying anywhere coroutines are tested):

```kotlin
private fun TestScope.buildRepository() =
    UniversityRepositoryImpl(api, dao, UnconfinedTestDispatcher(testScheduler), logger)
```

Build the repository **inside `runTest`** so the injected dispatcher shares the test scheduler. A
dispatcher created at field-init has its own scheduler - everything passes until the first `delay()`
hits production code, then the test hangs. Sharing `testScheduler` makes virtual time work.

**`ConvertersTest`** - JSON round-trips for the `List<String>` converter, including the defensive
path: malformed JSON degrades to `emptyList()` instead of throwing.

**`UniversityMapperTest`** - DTO→entity and entity→domain mapping (including the row `id`), null
defaults, and the drop semantics: `toEntityOrNull` returns null for blank/missing `name`/`country`.

### `:feature:listing`

**`ListingViewModelTest`** - the MVI behavior. `Dispatchers.Main` is swapped for a
`StandardTestDispatcher` in `@Before`; the cache stream is faked with a `MutableStateFlow`, so tests
"write to the database" by setting its value.

| Test | Pins |
|---|---|
| `ScreenStarted triggers a load…` | happy path; state comes from the cache stream, `coVerify(exactly = 1)` |
| `repeated ScreenStarted loads exactly once` | config change must not refetch |
| `load failure with empty cache surfaces a Failed state` | full-screen error path |
| `retry after a failed load recovers to Idle` | the Retry button's `LoadUniversities` path out of `Failed` |
| `load served from cache marks the state stale` | `DataOrigin.CACHE` → `isStale = true` |
| `a fresh network load is not marked stale` | `DataOrigin.NETWORK` → `isStale = false` |
| `a successful refresh clears a previously stale state` | refresh reporting `NETWORK` clears `isStale` |
| `a refresh answered from cache keeps the state stale` | refresh reporting `CACHE` (guarded empty payload) must **not** clear `isStale` |
| `refresh updates state with new data from the cache stream` | refresh writes DB → stream re-emits → state updates |
| `refresh failure keeps existing universities and emits ShowError` | errors-as-snackbar, content untouched |
| `a failing cache stream surfaces an error instead of crashing` | the `.catch` on the observe stream: `ShowError(UNKNOWN)`, last good list stays |
| `an unexpected exception surfaces an error instead of vanishing` | the `catch` in `runFetch`: a use-case bug yields `ShowError(UNKNOWN)` and `Idle`, never a silent healthy-looking screen |
| `a new refresh cancels the in-flight one` | `collectLatest` cancels the predecessor; the cancelled refresh's error must never surface (`expectNoEvents()`) |
| `refresh while loading takes over the in-flight indicator` | `Loading → Refreshing → Idle`; both stubs `delay()` so the middle states are observable |
| `SelectUniversity emits NavigateToDetails` | navigation effect carries the selected item |

One gotcha: stubs must `delay()`. A stub that returns synchronously completes within the same
`runCurrent()`, and the intermediate state is gone before you can assert it.

### `:feature:details`

**`DetailsViewModelTest`** - initial state comes from `SavedStateHandle`; `Refresh` emits
`RefreshAndGoBack` and leaves state untouched; a missing university extra throws
`IllegalArgumentException` at construction.

## Instrumented tests (`androidTest`)

These compile in CI without a device (`assembleDebugAndroidTest`) but need an emulator to run.

### `:core:data` - `UniversityDaoTest`

Real Room on an in-memory SQLite database, real Moshi converters:

- `observeAllUniversities` honors `ORDER BY name` and round-trips the `List<String>` columns through
  real SQLite.
- Two rows with identical natural keys (name + country) are **both kept** - pins the surrogate-PK
  decision.
- `replaceAllUnlessEmptyWipe`: replaces when the payload is non-empty (returns `true`), **refuses
  to wipe a non-empty cache with an empty payload** (returns `false`, cache intact), and persists
  an empty payload when the cache is already empty.

A dependency gotcha worth knowing: `androidx.test.ext:junit` does **not** bring the instrumentation
runner transitively. Modules without `compose-ui-test` (which pulls it in) must declare
`androidx.test:runner` themselves, or the test process crashes on launch with
`ClassNotFoundException: AndroidJUnitRunner` before a single test runs.

### `:core:data` - `UniversityRepositoryImplIntegrationTest`

The repository against a **real Room database** with a fake `UniversityApi` - covers the seam the
mocked-DAO unit test can't:

- `loadInitial` writes the network result straight through to the cache.
- An empty response over a populated cache is dropped, not written - and the refresh reports
  `Success(DataOrigin.CACHE)`; with no cache it's persisted and reports `NETWORK`.
- Cancelling the caller mid-network leaves the prior cache untouched - no partial write.

### `:feature:listing` - `ListingScreenTest`

Compose UI tests with `createComposeRule()`. `ListingScreen` is a pure function of `ListingState`,
so no ViewModel or Hilt is involved - each test sets a state and asserts:

- content shows name + "state, country" line;
- clicking a row invokes the callback with the right `University`;
- `Failed` + empty list shows the error UI, and Retry invokes the callback;
- `Failed` + **non-empty** list keeps showing the list;
- a settled empty state (`hasLoadedOnce`) shows the empty message - but it doesn't flash before the
  first load settles, **and doesn't appear while a refresh of an empty list is in flight**;
- **byte-identical duplicate records render without a key collision** (two rows differing only by
  `id`) - pins the id-as-LazyColumn-key decision;
- a stale state shows the offline banner above the list;
- swiping down invokes the refresh callback.

## Deliberately not tested

- Retrofit/OkHttp/Moshi internals - library behavior, covered indirectly via the fake `UniversityApi`.
- Migrations - none exist by design (disposable cache). If the DB ever holds durable data, turn
  schema export back on and add `MigrationTestHelper` tests.
- `UniversityParcel` round-trips - there used to be an instrumented test pinning the hand-written
  `writeToParcel`/read-constructor field order. With `@Parcelize` that sync is compiler-generated
  and can't drift, so the test was deleted rather than kept as a test of the Kotlin compiler.
