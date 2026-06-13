# Presentation layer

Two screens, two UI toolkits, one MVI pattern. Both screens are fragments in the single activity's
NavHost (see [01-architecture.md](01-architecture.md#navigation)). This covers both features, their
lifecycles, and how data and events flow through them.

## Listing (`:feature:listing`, Compose)

### Files

| File | Role |
|---|---|
| `ListingContract.kt` | `ListingIntent`, `ListingState` (+ `FetchState`), `ListingEffect` |
| `ListingViewModel.kt` | Intent handling, latest-wins fetch pipeline, state reduction |
| `ListingScreen.kt` | Stateless composables - pure function of `ListingState` |
| `ListingFragment.kt` | Fragment host: `ComposeView`, effect collection, navigation, result listener |
| `ErrorMessages.kt` | `DomainError` → `@StringRes` |

### ViewModel data flow

```
            ┌──────────────────────────────────────────────┐
            │ init: observeUniversitiesUseCase()           │
            │       .onEach { state.universities = it }    │  ← long-lived, never cancelled
            │       .catch  { effect: ShowError(UNKNOWN) } │  ← Room failure ≠ process death
            │       .launchIn(viewModelScope)              │
            └──────────────────────────────────────────────┘

 ScreenStarted ─┐ (deduplicated)
 LoadUniversities ─► fetchRequests.trySend(LOAD)
 RefreshUniversities ─► fetchRequests.trySend(REFRESH)   ─► collectLatest ─► runFetch(...)
 SelectUniversity ─► effect: NavigateToDetails
```

Two kinds of coroutine, with different lifetimes:

1. **Cache observation** (started in `init`) runs for the ViewModel's whole life. Loads/refreshes
   write to Room; this stream re-emits; the list updates. The ViewModel never sets the list from a
   fetch result. The trailing `.catch` matters: an uncaught exception from a Room flow (disk I/O
   error, corruption) would otherwise propagate through `viewModelScope` and crash the process.
   After the catch the stream is dead - but so is the database; the last good list stays on screen
   and the user sees an error message.
2. **A latest-wins fetch pipeline** for load/refresh. They're mutually exclusive on the same
   resource, so a new request **cancels** any in-flight one.

### The fetch pipeline - latest wins by construction

```kotlin
private val fetchRequests = Channel<FetchRequest>(Channel.CONFLATED)

init {
    viewModelScope.launch {
        fetchRequests.receiveAsFlow().collectLatest { request ->
            when (request) {
                FetchRequest.LOAD -> loadUniversities()
                FetchRequest.REFRESH -> refreshUniversities()
            }
        }
    }
}

private suspend fun runFetch(inFlight: FetchState, block: suspend () -> Unit) {
    _state.update { it.copy(fetchState = inFlight) }
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        _state.update { it.copy(fetchState = FetchState.Idle) }
        _effect.send(ListingEffect.ShowError(DomainError.UNKNOWN))
    }
}
```

Intents don't launch fetches directly - they `trySend` a request into a **conflated channel**, and
a single collector runs them through `collectLatest`. The two operators split the cancellation
problem cleanly:

- **`collectLatest`** cancels the in-flight fetch the moment a new request arrives, and guarantees
  that cancellation *completes* before the successor's block starts. The successor immediately sets
  its own `fetchState`, so a cancelled fetch needs **no cleanup at all** - its state is either
  claimed by the successor or irrelevant because the scope died.
- **`Channel.CONFLATED`** keeps only the newest request under burst input (`trySend` on a conflated
  channel can't fail or suspend), so intent handling stays non-suspending.

This replaced an earlier hand-rolled version (`fetchJob?.cancel()` + a `CoroutineStart.LAZY` job +
an identity-checked `finally`) that needed three interlocking guards to get the same semantics; the
channel pipeline makes "latest wins" a property of the operators instead of of careful bookkeeping.

The `catch` in `runFetch` exists for bugs, not for expected failures: the repository already maps
known errors to `DomainResult.Error`, so anything thrown out of `block()` is unexpected. It resets
the spinner and surfaces `ShowError(UNKNOWN)` - the failure must not quietly vanish behind a
healthy-looking screen.

### Initial load

The view sends `ScreenStarted` from `LaunchedEffect(Unit)`, which fires every time the fragment's
view is recreated - rotation, *and* every return from Details (Navigation destroys the listing's
view while Details is on top). The ViewModel deduplicates via a **private** `initialLoadRequested`
field (not part of `ListingState` - the renderer never reads it, and keeping it in the public state
would invite corruption via `copy`). Since the ViewModel outlives both, **neither rotation nor
coming back from Details refetches**. Retry sends `LoadUniversities`, which is *not* deduplicated.

### Rendering (`ListingScreen`)

Everything sits inside a Material 3 `PullToRefreshBox` (swipe down → `RefreshUniversities`), whose
indicator is bound to `fetchState is Refreshing` - so it also animates on a programmatic refresh
(returning from Details). Inside:

```kotlin
when {
    fetchState is Loading && universities.isEmpty() -> full-screen spinner
    fetchState is Failed  && universities.isEmpty() -> ErrorContent (message + Retry)
    else -> list (thin progress bar while Loading; offline banner when isStale)
}
```

The empty checks are the whole point: **in-flight or failed fetches never hide content already on
screen**. A cold start with a warm cache shows the cached list immediately with a thin progress bar,
not a full-screen spinner. A failed refresh keeps the list and shows the error as a snackbar.

The full-screen spinner and error states render inside a **single-item `LazyColumn`** with
`Modifier.fillParentMaxSize()` rather than a plain `Box`. `PullToRefreshBox` only registers the
pull gesture on a nested-scrolling child - and the empty/error states are exactly where the user
most wants to retry by pulling.

Other details:

- When a load or refresh reports unconfirmed data (`isStale`), a persistent **offline banner** sits
  above the list - durable state, so it survives rotation.
- "No universities found" is gated on `hasLoadedOnce && !isStale && fetchState is Idle`, so it
  never flashes before the first load settles - and never sits under the pull-refresh spinner while
  a refresh of an empty list is still in flight.
- University names render with no `maxLines`/`overflow` - full names are never truncated (a product
  requirement).
- `LazyColumn` keys are `university.id` - the cache row id carried by the domain model. The API
  contains byte-identical duplicate records, so any key built from business fields can collide and
  crash `LazyColumn` with "Key was already used"; the surrogate id is the only guaranteed-unique
  identity.
- The location line joins `stateProvince` (nullable) and `country` via `listOfNotNull`. When it's
  blank, `supportingContent` is **`null`, not an empty lambda** - M3's `ListItem` sizes itself by
  whether the slot is occupied, so an empty composable would still reserve a two-line row.
- Key containers carry `testTag`s (`ListingTestTags`) so UI tests don't depend on copy.

### Compose stability

`ListingState` and `FetchState` are annotated **`@Immutable`** - true in fact (`val`s, never-mutated
lists), and the annotation makes that legible to the Compose compiler instead of leaving
skippability to strong-skipping defaults. `University` can't carry the annotation itself
(`:core:domain` must not grow a Compose dependency), so it's declared stable in
**`compose_stability.conf`** at the repo root, wired in via the module's
`composeCompiler { stabilityConfigurationFiles }` block - see
[05-build-and-tooling.md](05-build-and-tooling.md#compose-stability-configuration). Without that,
composables taking `University` directly (`UniversityListItem`, `UniversityListContent`) would fall
back to reference-equality skipping, and every Room re-emission builds fresh instances.

### Previews

`ListingScreen.kt` ends with a preview block: one `ListingScreenPreview(state)` helper holds the
no-op callbacks, and six `@Preview`s cover the state space - **default** (`ListingState()`, exactly
the first frame), **content** (light *and* dark via `uiMode = UI_MODE_NIGHT_YES`), **loading**,
**error**, **empty** (`hasLoadedOnce = true`), and **offline/stale** (banner above the list).

### The fragment host (`ListingFragment`)

The fragment owns everything Compose can't: the `ComposeView`, the ViewModel (`by viewModels()`),
navigation, and the refresh result listener.

**Composition lifetime.** The `ComposeView` uses
`ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed`. Navigation *replaces* this fragment
while Details is on top: the view (and the composition) is destroyed, but the fragment itself stays
on the back stack with its saved state (e.g. scroll position) - and the ViewModel survives in the
fragment. On return the view and composition are rebuilt from the live state.

**The result listener** is registered in `onCreate`, keyed on the *fragment* lifecycle, not the
view's - the view is destroyed while Details is on top, and the result is delivered exactly on
return:

```kotlin
parentFragmentManager.setFragmentResultListener(DetailsFragment.RESULT_KEY, this) { _, result ->
    if (result.getBoolean(DetailsFragment.KEY_SHOULD_REFRESH)) {
        viewModel.handleIntent(ListingIntent.RefreshUniversities)
    }
}
```

`parentFragmentManager` is the NavHost's child FragmentManager - the same one `DetailsFragment`
delivers on (both fragments are siblings in it).

**Effect handling** runs inside the composition:

```kotlin
LaunchedEffect(lifecycleOwner) {
    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        viewModel.effect.collect { effect ->
            when (effect) {
                is NavigateToDetails -> navigateToDetails(effect.university)
                is ShowError         -> launch { snackbarHostState.showSnackbar(...) }
            }
        }
    }
}
```

Three things matter:

1. **`repeatOnLifecycle(STARTED)`** - effects are consumed only while the screen is visible; nothing
   navigates from the background. Effects emitted while stopped wait in the channel and arrive on
   restart.
2. **Snackbars run in a child `launch`.** `showSnackbar()` suspends until dismissed (seconds);
   calling it inline would block the `collect` loop, so a navigation effect arriving during a
   snackbar would sit in the channel and taps would feel dead. The child coroutine keeps the
   collector draining.
3. **Effects are a `Channel`, not a `SharedFlow`** - each event is consumed once, never replayed on
   recomposition. A snackbar that reappears after rotation is a bug, not a feature.

**Navigation** goes straight through the NavController, with the standard double-tap guard:

```kotlin
private fun navigateToDetails(university: University) {
    val navController = findNavController()
    if (navController.currentDestination?.id != R.id.listingFragment) return

    navController.navigate(
        R.id.action_listing_to_details,
        DetailsFragment.createArguments(university),
    )
}
```

Navigating is only legal while still standing on the source destination; a second tap arrives after
the first navigation moved the current destination and is dropped. The guard self-resets on pop -
no flag to release. See [01-architecture.md](01-architecture.md#navigation) for the graph and the
conventions around `createArguments`.

## Details (`:feature:details`, XML + ViewBinding)

### Files

| File | Role |
|---|---|
| `DetailsContract.kt` | `DetailsIntent.Refresh`, `DetailsState(university)`, `DetailsEffect.RefreshAndGoBack` |
| `DetailsViewModel.kt` | Reads the university from `SavedStateHandle`; turns Refresh into an effect |
| `DetailsFragment.kt` | ViewBinding rendering, toolbar, effect collection, result hand-off |
| `UniversityParcel.kt` | `@Parcelize` transport for the domain model |
| `mapper/UniversityParcelMapper.kt` | `University` ↔ `UniversityParcel` conversions |
| `fragment_details.xml` | CoordinatorLayout + AppBarLayout + NestedScrollView |

### No second API call

Details must not refetch. The selected `University` is passed through the navigation arguments as a
`UniversityParcel`, and the ViewModel reads it from **`SavedStateHandle`**, not from the arguments
directly. The arguments bundle lands in `SavedStateHandle` automatically, so the data also
**survives process death**: if the system kills the app while Details is on top, restoration rebuilds
the ViewModel with the same parcel.

The only supported way to build the screen's arguments is the companion factory, called by the
listing as it navigates:

```kotlin
DetailsFragment.createArguments(university)   // → Bundle for findNavController().navigate(...)
```

It attaches the parcel internally, so the extra key and the `UniversityParcel` type are `internal`
to the module - `:feature:listing` can't (and needn't) touch either.

```kotlin
private val university: University = requireNotNull(
    savedStateHandle.get<UniversityParcel>(EXTRA_UNIVERSITY)?.toDomain()
) { "DetailsViewModel requires $EXTRA_UNIVERSITY in SavedStateHandle" }
```

Missing extra ⇒ immediate, descriptive crash. Navigation only reaches this destination through the
graph, so a missing argument is always a bug.

### The Refresh button

The screen is read-only, so `Refresh` causes no state change, only an effect. The fragment turns
that effect into a back-navigation and hands the listing a refresh signal through the **Fragment
Result API**:

```
click → DetailsIntent.Refresh → effect RefreshAndGoBack
      → pendingRefreshResult = true
      → onBackPressedDispatcher.onBackPressed()    // NavController pops the back stack
      → onDestroyView: setFragmentResult(RESULT_KEY, { KEY_SHOULD_REFRESH = true })
```

Two deliberate choices:

- **The result is set from `onDestroyView`, not at click time** - i.e. *after* the pop animation has
  finished. Delivering it immediately would make the hidden listing start recomposing (spinner,
  state updates) mid-transition, which stutters. This also matches the old two-activity timing,
  where `onActivityResult` arrived post-transition.
- **The pop goes through `onBackPressedDispatcher`, not `parentFragmentManager`.** The host's
  NavController owns the back stack (and hooks the dispatcher) - this fragment deliberately doesn't
  know it lives in a NavHost.

Back (toolbar up or system back) pops **without** setting the result - `pendingRefreshResult` stays
`false`, so going back doesn't refresh. The button is labeled **"Refresh list & go back"** on
purpose: it refreshes the *listing's* data and leaves, while this screen keeps showing the snapshot
it was opened with - the label must not promise more.

### Rendering

`DetailsFragment` collects `viewModel.state` under `repeatOnLifecycle(STARTED)` on the
`viewLifecycleOwner` and renders with ViewBinding: name, country, alpha-2 code, optional
state/province (label + value both gone when null), domains and web pages joined with newlines
(`"-"` when empty). Nothing constrains line count. The binding is held in a nullable backing field
cleared in `onDestroyView`, since the fragment outlives its view on the back stack.

### Edge-to-edge insets

The single activity is edge-to-edge (`enableEdgeToEdge()` in `MainActivity`), and with targetSdk
35+ that's **enforced** anyway: every screen draws behind the system bars whether it opts in or not.
The Compose listing gets inset handling for free (`Scaffold` insets); the View-based Details screen
handles it manually in `applyWindowInsets()`:

- the `AppBarLayout` is padded by the top/left/right system-bar + display-cutout insets, so the
  toolbar sits below the status bar;
- the `NestedScrollView` is padded by the bottom inset with `clipToPadding="false"`, so content
  scrolls *under* the navigation bar but the last element remains reachable.

Most value `TextView`s are `textIsSelectable`. **Web pages** is the exception: it uses
`android:autoLink="web"` to make each URL a tappable link. The framework only wires up the link
movement method when the view is *not* selectable, so `textIsSelectable` is omitted there on
purpose.

### Listing ↔ Details transition

A standard slide ("push"): Details slides in from the right and back out on pop. It's a fragment
`Transition` - `Slide(Gravity.END)` set as `enterTransition`/`returnTransition` in
`DetailsFragment.onCreate`, not nav-graph view-animations (those never replayed on pop here). See
[05-build-and-tooling.md](05-build-and-tooling.md#screen-transition-animation).

## Passing the `University` between screens

`University` is intentionally not `Parcelable` - `:core:domain` is a pure JVM module and couldn't
implement an Android interface even if it wanted to. The presentation-layer `UniversityParcel`
mirrors its fields (including the cache row `id`) with `@Parcelize`; the conversions live in
`mapper/UniversityParcelMapper.kt`, following the same convention as the data layer's mappers.
The type and its mappers are `internal` - `:feature:listing` goes through
`DetailsFragment.createArguments`, never the parcel directly.

Note that `@Parcelize` needs Kotlin 2.2.20+ under AGP 9's built-in Kotlin - see
[05-build-and-tooling.md](05-build-and-tooling.md#parcelize-and-agp-9-built-in-kotlin).

## Lifecycle summary

| Event | Listing | Details |
|---|---|---|
| Rotation | ViewModel survives; `ScreenStarted` re-sent but deduplicated → no refetch | ViewModel survives; state re-rendered |
| Navigate to Details | View destroyed (composition disposed), fragment kept on the back stack with its saved state; ViewModel survives | Fragment created with the arguments bundle |
| Return from Details | View rebuilt; `ScreenStarted` re-sent but deduplicated → no refetch; a refresh result, if any, arrives now | View destroyed; refresh result set from `onDestroyView` |
| Process death | ViewModel rebuilt; cache stream repopulates the list; initial load reruns | `SavedStateHandle` restores the parcel → same data, no API call |
| Backgrounded | Effects buffer in the channel; collection resumes at STARTED | Same |
| Killed while Details on top, then Refresh | Listing recreated; result listener re-registered in `onCreate` before the result arrives → refresh still works | - |
