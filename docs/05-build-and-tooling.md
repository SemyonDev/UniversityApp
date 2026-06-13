# Build & tooling

Gradle setup, the AGP 9 built-in Kotlin situation, R8, and the version catalog.

## Versions (single source: `gradle/libs.versions.toml`)

| Tool | Version | Notes |
|---|---|---|
| AGP | 9.2.1 | Built-in Kotlin (see below) |
| Kotlin | 2.2.20 | By AGP for Android modules, by KGP for `:core:domain`. **2.2.20 is the floor** - parcelize is broken below it (see below) |
| KSP | 2.2.20-2.0.2 | Hilt, Room, Moshi - **no KAPT anywhere** |
| Hilt | 2.59.2 | |
| Room | 2.7.0 | Local cache - destructive migration, no schema export |
| Retrofit / OkHttp / Moshi | 2.11.0 / 4.12.0 / 1.15.2 | Moshi via codegen |
| Compose BOM | 2026.02.01 | Material 3 |
| Coroutines | 1.10.0 | |
| JUnit4 / MockK / Turbine | 4.13.2 / 1.13.16 / 1.2.0 | |
| Navigation | 2.9.0 | Single-activity NavHost; graph lives in `:feature:listing` |

Java/Kotlin target **11** everywhere. compileSdk/targetSdk **36**, minSdk **26**.

## Plugins per module

| Module | Plugins | Why |
|---|---|---|
| `:app` | `com.android.application`, hilt, ksp | Composition root |
| `:feature:listing` | `com.android.library`, **kotlin-compose**, hilt, ksp | Compose compiler |
| `:feature:details` | `com.android.library`, **kotlin-parcelize**, hilt, ksp | ViewBinding + `@Parcelize` |
| `:core:data` | `com.android.library`, hilt, ksp | Room/Moshi codegen |
| `:core:domain` | **`org.jetbrains.kotlin.jvm`** | Pure JVM - no Android toolchain |

`:core:domain` as a plain JVM module is both a build-speed win and an architectural guarantee: an
`import android.*` there is a compile error, not a review comment.

## Built-in Kotlin (AGP 9) - read before touching plugins

AGP 9 compiles Kotlin **itself**; the classic `org.jetbrains.kotlin.android` plugin must not be
applied. Verified behavior on AGP 9.2.1:

| Attempt | Result |
|---|---|
| `org.jetbrains.kotlin.android` alongside an Android module | **Hard failure**: `Cannot add extension with name 'kotlin'…` |
| `org.jetbrains.kotlin.plugin.parcelize` at Kotlin **2.2.10** | Applies cleanly but never hooks AGP's compile task - no runtime on the classpath, nothing generated, `Unresolved reference 'Parcelize'` |
| `org.jetbrains.kotlin.plugin.parcelize` at Kotlin **2.2.20+** | **Works** - KT-74420 migrated the subplugin to AGP's new Variant API |
| Compose compiler plugin (`org.jetbrains.kotlin.plugin.compose`) | **Works** - AGP special-cases it |

### Parcelize and AGP 9 built-in Kotlin

`@Parcelize` works here, but only because the Kotlin toolchain is **2.2.20 or newer**. Below that,
the parcelize subplugin only knows how to attach to classic KGP's compile task; under built-in
Kotlin it applies without any warning and silently generates nothing. The failure mode is
confusing - the build error blames the annotation (`Unresolved reference 'Parcelize'`), not the
version - which is why this note exists. If you ever downgrade Kotlin past 2.2.20,
`UniversityParcel` in `:feature:details` is what breaks first.

Two more notes:

- `gradle.properties` sets `android.disallowKotlinSourceSets=false` (experimental, related to
  built-in Kotlin source-set handling).
- Kotlin compiler options for Android modules go in `kotlin { compilerOptions { } }`, not the
  removed `kotlinOptions`.

## DI topology

```
SingletonComponent
├── NetworkModule        (:core:data)  Moshi, OkHttp, Retrofit, UniversityApi
├── DatabaseModule       (:core:data)  UniversityDatabase, UniversityDao
├── DispatcherModule     (:core:data)  @IoDispatcher → Dispatchers.IO
└── RepositoryModule     (:core:data)  UniversityRepositoryImpl → UniversityRepository, AndroidLogger → AppLogger
```

The split is intentional: infrastructure binds where it lives, in `:core:data`.

The Observe/Load/Refresh use cases have no Hilt module — they carry `@Inject` constructors (the
domain module depends only on the framework-agnostic `javax.inject` annotation), so Hilt builds
them automatically wherever a ViewModel needs one. They're **unscoped**: stateless and cheap, so a
fresh instance per ViewModel costs nothing.

## Compose stability configuration

`compose_stability.conf` at the repo root lists classes the Compose compiler should treat as
**stable** even though it can't verify them - currently `University`. The domain model is immutable
in fact (all `val`s), but it lives in `:core:domain`, a pure-JVM module compiled *without* the
Compose compiler, so at Compose call sites it would otherwise be classified unstable and skipping
would fall back to strong skipping's reference-equality comparison - a poor fit when every Room
emission builds fresh, `equals()`-equal instances.

`:feature:listing` wires the file in:

```kotlin
composeCompiler {
    stabilityConfigurationFiles.add(
        rootProject.layout.projectDirectory.file("compose_stability.conf")
    )
}
```

Any future Compose module that consumes domain models should add the same block (or the wiring
should move into a convention plugin once there's more than one). The alternative - annotating
`University` with `@Immutable` - is deliberately rejected: `:core:domain` must not grow a Compose
dependency. State types that live *inside* the Compose module (`ListingState`, `FetchState`) carry
`@Immutable` directly instead.

## Room: disposable cache

It's a pure cache, so `exportSchema = false` and `fallbackToDestructiveMigration(dropAllTables =
true)`. A schema change drops the table and the next launch refetches - there's no durable data to
migrate, so schema snapshots and migrations would be dead ceremony.

If the DB ever stores user-authored data, reverse this: `exportSchema = true`, add the KSP
`room.schemaLocation` arg, commit the JSON snapshots (treat them like lockfiles), and write
`Migration`s tested with `MigrationTestHelper`.

## Screen transition animation

Listing → Details slides ("push"): Details enters from the right and slides back out on pop.
Implemented as a fragment `Transition` - `Slide(Gravity.END)` set as `enterTransition` /
`returnTransition` in `DetailsFragment.onCreate`. An earlier attempt used the four nav-action
view-animations (`enterAnim`/`exitAnim`/`popEnterAnim`/`popExitAnim` + `@anim` resources), but in
this single-activity + ComposeView setup they animated on navigate and never replayed on pop, so
they were dropped. The Transition path animates both directions reliably and only touches the
View-based Details screen, sparing the recreated Listing `ComposeView`.

## Release build (R8)

`:app` release: `isMinifyEnabled = true`, `isShrinkResources = true`.

`app/proguard-rules.pro` is deliberately minimal:

```proguard
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
```

Retrofit, OkHttp, Moshi (codegen), Room and Hilt all ship **consumer rules** in their artifacts that
keep what they need - including Moshi's reflectively-resolved `*JsonAdapter` classes. App-side
duplicates were removed; broad `-keep class **JsonAdapter` rules silently disable shrinking for every
matching class in every library. Verified by `./gradlew :app:assembleRelease`.

If a release-only crash ever points at a stripped class, add the **narrowest** possible rule here,
with a comment naming the crash it fixes.

## Manifests

- `MainActivity` (`:app`) is the single activity and the launcher; both screens are fragments in
  its NavHost. The feature manifests are empty (`<manifest />`).
- The app manifest declares `INTERNET` and the `networkSecurityConfig` that scopes cleartext HTTP to
  the single API host. Its `tools:targetApi="31"` is intentional lint suppression for
  `dataExtractionRules` (an API 31+ attribute), not a stale leftover.

## Gradle hygiene

- Repositories are centralized (`dependencyResolutionManagement`,
  `RepositoriesMode.FAIL_ON_PROJECT_REPOS`); Google's repo is content-filtered to `com.android.*` /
  `com.google.*` / `androidx.*` for faster resolution.
- `gradle.properties`: **4 GB heap** (`-Xmx4096m` - AGP 9 + KSP + Hilt + Compose is tight at 2 GB),
  `org.gradle.parallel=true`, `org.gradle.caching=true`.
- `.gitignore` uses a single `build/` pattern - build output is never tracked.
- The version catalog is the only place versions appear; module build files reference `libs.*`
  aliases only. Modules declare only what they use - `:feature:listing` is pure Compose on
  `ComponentActivity`, so it carries no `appcompat`/`material` (View system) dependencies.
- Icons come from `material-icons-core`, not `material-icons-extended` - extended adds thousands
  of classes to cold-start class loading for the sake of icons the app doesn't use.
- Modules whose `androidTest`s don't use Compose must declare `androidx.test:runner` explicitly
  (`ext:junit` doesn't bring it); without it the instrumentation process crashes before running
  anything.

## Known build quirks

- **Windows file locks:** Android Studio holding a build open can fail Gradle CLI builds with
  `FileSystemException … classes.jar: The process cannot access the file`. Fix: `./gradlew --stop`,
  delete the module's `build/` if needed, rebuild.
- The first build after `--stop` re-runs configuration; later builds are incremental.
