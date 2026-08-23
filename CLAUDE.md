# CLAUDE.md
This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Configuration
- **Root Project Namespace / Package Base**: `com.template.moduloone`
- **App Module**: `app` (single-module project — everything lives under this one Gradle module)
- **Compose UI Theme**: `ModuloOneTheme` (in `core.designsystem.theme`)
- **Source root**: `app/src/main/java` (Android Studio default; the directory is named `java` but holds Kotlin)

Every instruction below referencing `${rootProjectNamespace}` means `com.template.moduloone`.

---

## Toolchain
AGP 9.3.1 · Gradle 9.5 · Kotlin 2.3.21 (K2) · KSP 2.3.11 · JDK 25 · compileSdk 37 · minSdk 24

Three constraints worth knowing before bumping anything:
- **Kotlin cannot go to 2.4.x.** No KSP release exists for that line, and Room + Hilt both require KSP. The ceiling is 2.3.x.
- **`org.jetbrains.kotlin.android` is deliberately NOT applied.** AGP 9 has built-in Kotlin support; applying the plugin would duplicate the compiler. The alias stays in the catalog for a future JVM-only module.
- **Detekt is `2.0.0-alpha.6`** (group `dev.detekt`, plugin id `dev.detekt`). It is the only version that has `detekt-rules-ktlint-wrapper`, and compose-rules 0.6.4 depends on it directly. Detekt 1.x is not an option without downgrading both.
- **`androidx.baselineprofile` / `androidx.benchmark` cannot go below `1.5.0-alpha01`.** The `benchmark` version key in `gradle/libs.versions.toml` is pinned to `1.5.0-rc01`. Versions `1.4.x` and earlier predate AGP 9's DSL split and fail to configure against AGP 9.3.1 (`Extension of type 'TestExtension' does not exist`) — confirmed against a real build. Do not "helpfully" downgrade this to a stable 1.4.x release.

## Commands
Use `gradlew.bat` on Windows, `./gradlew` on Unix shells. There is one flavor dimension, `environment`, with flavors `dev` / `staging` / `prod` — task names are flavor-qualified.

- **Build everything**: `gradlew.bat detekt verifyAll` (do NOT run a bare `gradlew.bat build` — the `:benchmark` module's `androidx.baselineprofile` plugin inflates the variant matrix enough to exhaust the default Gradle heap; see Build configuration)
- **Assemble debug (dev flavor)**: `gradlew.bat :app:assembleDevDebug`
- **Assemble a specific variant**: `gradlew.bat :app:assemble<Flavor><BuildType>`, e.g. `:app:assembleStagingRelease`, `:app:assembleProdRelease`
- **Unit tests**: `gradlew.bat :app:testDevDebugUnitTest`
- **Single test class**: `gradlew.bat :app:testDevDebugUnitTest --tests "${rootProjectNamespace}.core.data.repository.ProtoUserDataRepositoryTest"`
- **Single test method**: append `.` + the method name. Test names are backtick strings with spaces — quote the whole `--tests` value.
- **Instrumented tests** (needs emulator/device): `gradlew.bat :app:connectedDevDebugAndroidTest`
- **Static analysis**: `gradlew.bat :app:detekt` (not flavor-qualified — Detekt runs once over the shared source set)

## Architecture
Single-module Android app (Kotlin, Jetpack Compose, Hilt). What would be separate Gradle modules in Now in Android are **packages inside `:app`**, keeping the same clean-architecture layering — enforced by convention and code review, not by the module graph.

- **`core.model`** — plain Kotlin data classes (`UserData`, `DarkThemeConfig`). No framework code.
- **`core.common`** — cross-cutting utilities with no business logic: the `Result` sealed type (Success/Error/Loading) plus `Flow<T>.asResult()` / `resultOf { }` (`core/common/result/Result.kt`), `DispatcherProvider` (`core/common/di/`), and transport-agnostic `ServiceException` types (`core/common/error/`).
- **`core.domain`** — repository *interfaces* and use cases. Deliberately ignorant of where data comes from. Only reaches into `core.common` for `Result`.
- **`core.network`** — Retrofit/OkHttp setup and wire DTOs. No business logic, no persistence.
- **`core.data`** — repository implementations bound to `core.domain` interfaces via Hilt in `core/data/di/DataModule.kt`.
- **`core.designsystem`** — Compose theme and shared components.
- **`feature.*`** — one package per feature. **None exist yet.**
- **App root package** — `MainActivity`, `MainActivityViewModel`, `ModuloOneApp`, `ModuloOneApplication`, and `navigation/` with the single NavHost.

### ⚠️ Layering is convention-only
Kotlin has no notion of "package A can't see package B", and there is no Gradle task enforcing it. The rules still hold:
- `feature.*` may depend on `core.domain` / `core.model` / `core.common` / `core.designsystem` — never on `core.data`, never on another `feature.*`.
- `core.domain` reaches into `core.common` only for `Result`.

Nothing enforces this today. If you want the guarantee back, the two realistic options are a **Konsist** architecture test or a **Detekt `ForbiddenImport`** rule scoped to source directories. Neither is set up.

### Current scaffold state
Base infrastructure is in place; there are **no features**. What exists:
- Hilt wired end to end (`ModuloOneApplication` is `@HiltAndroidApp`).
- WorkManager via `Configuration.Provider` + `HiltWorkerFactory`; the default App Startup initializer is removed in the manifest. No workers yet.
- Proto DataStore holding `UserPreferences` (theme + dynamic color), consumed by `MainActivityViewModel` so the theme reacts to persisted preferences.
- Retrofit 3 + OkHttp 5 + kotlinx-serialization converter, with Chucker (real in debug, `library-no-op` in release — same API, so `NetworkModule` is not duplicated per variant). `BASE_URL` is a `buildConfigField` placeholder, set per product flavor (see Build configuration below).
- **Room is intentionally absent.** The convention is one database per feature entity, and Room does not compile without entities. It arrives with the first feature.
- `navigation/PlaceholderNavigation.kt` is **temporary scaffolding**: a NavHost needs a `startDestination` and no feature exists. The first real feature should replace it and delete that file. Do not copy it as a pattern.

### Adding a new feature
1. Create package `${rootProjectNamespace}.feature.<name>` under `app/src/main/java` — no `settings.gradle.kts` step, no separate build file. Compose, Hilt, serialization and the rest are already declared once in `app/build.gradle.kts`.
2. If a library is missing, add it to `gradle/libs.versions.toml` first, then reference it — never hardcode a coordinate.
3. Define the use case / repository interface in `core.domain`, implement it in `core.data`, bind it in `core/data/di/DataModule.kt`.
4. Screen(s) + `@HiltViewModel`, plus `<Name>Navigation.kt` exposing a `@Serializable` route, a `navigateToX()` NavController extension and a `NavGraphBuilder` extension.
5. Register the `NavGraphBuilder` extension in `ModuloOneNavHost`; cross-feature callbacks are assembled in `ModuloOneApp`, never called directly between features.
6. Unit tests with hand-written fakes. Add `robolectric` only if a ViewModel reads `SavedStateHandle.toRoute()`.
7. `gradlew.bat :app:detekt` before calling it done.

### Build configuration
No `build-logic/convention` layer: with one module, the Android/Kotlin/Compose/Hilt/Detekt setup is configured directly in `app/build.gradle.kts`.

**One flavor dimension, `environment`, with `dev` / `staging` / `prod`.** `debug` and `release` combine with each flavor for the six shipping variants (`devDebug`, `devRelease`, `stagingDebug`, `stagingRelease`, `prodDebug`, `prodRelease`); a third build type, `benchmark` (non-shipping, used only for Macrobenchmark — see below), adds three more declared variants that cross all three flavors even though only `prodBenchmark` is actually used. `BASE_URL` lives per flavor, not in `defaultConfig`. `dev` and `staging` carry an `applicationIdSuffix` (`.dev` / `.staging`) and `versionNameSuffix` (`-dev` / `-staging`) so all three can be installed side by side on one device; `prod` has neither. Every Gradle task name is flavor-qualified as a result (see Commands above).

**Macrobenchmark / Baseline Profiles are set up** in the `:benchmark` module
(`com.android.test`, targets `:app`'s `benchmark` build type, `prod` flavor
only). `benchmark/src/main/java/com/template/moduloone/benchmark/` has two
tests: `BaselineProfileGenerator` (writes
`app/src/prodRelease/generated/baselineProfiles/baseline-prof.txt`, consumed
automatically by `androidx.profileinstaller`) and `StartupBenchmark`
(compares cold-start timing with/without that profile). Both need a
connected device/emulator and are **not** part of `verifyAll`/`verifyCi`.
Regenerate the profile after a meaningful UI/navigation change with
`gradlew.bat :app:generateProdReleaseBaselineProfile`; run the timing
comparison with `gradlew.bat :benchmark:connectedProdBenchmarkBenchmarkAndroidTest`
(both confirmed exact task names — `androidx.baselineprofile` also exposes
similarly-named sibling tasks for its own auto-generated companion build
types, so re-confirm with `gradlew.bat :app:tasks --all` /
`gradlew.bat :benchmark:tasks --all` if this ever stops matching after a
plugin/AGP upgrade). Never run a bare `gradlew.bat build` in this project —
`androidx.baselineprofile` inflates the variant matrix enough to exhaust the
default 2 GiB Gradle heap; use `gradlew.bat detekt verifyAll` instead.

### Version catalog (gradle/libs.versions.toml) conventions
- One `[versions]` entry per library family, referenced via `version.ref` — never inline a version in `[libraries]`.
- Compose artifacts are declared **without a version**: the BOM governs the whole `androidx.compose.*` group, including `material3.adaptive`. `navigation-compose` and `lifecycle` are **not** in the BOM and do carry versions.
- Aliases must not contain `class` as a segment — Gradle reserves it. Hence `androidx-compose-material3-windowsizeclass`.
- There are currently no `[bundles]`.

### Coroutines & threading
- Repositories / use cases / ViewModels never call `Dispatchers.IO` or `Dispatchers.Default` directly — they inject `DispatcherProvider` (`core/common/di/DispatcherProvider.kt`). That file is the only place in `main` that names `Dispatchers`.
- Repository methods wrap bodies in `withContext(dispatcherProvider.io)` even when the underlying suspend calls are already main-safe — not for CPU cost, but so tests can inject a `TestDispatcher`.

### Compose conventions
- Events leave a Composable as explicit lambda parameters. A Composable never receives a ViewModel; only the outermost screen Composable calls `hiltViewModel()` and collects state.
- State is collected with `collectAsStateWithLifecycle()` (from `lifecycle-runtime-compose`).
- One-shot events are exposed as a Flow and collected in `LaunchedEffect(Unit) { }`.
- `@Preview` functions are **private**, named `<Name>Preview`, and wrap content in `ModuloOneTheme { }`. There is no separate `AppTheme`. Private matters: the compose-rules `PreviewPublic` rule fails the build otherwise.
- `@Stable` / `@Immutable` go on ViewModel UiState types, not on `core.model` classes.

## Code style
`.editorconfig` sets `ktlint_code_style = android_studio` and a 120-column limit.

## Detekt conventions worth knowing before "fixing" a warning
`config/detekt/detekt.yml` is a **delta** over the default ruleset (`buildUponDefaultConfig = true`), not the full ruleset. It intentionally relaxes:
- `naming>FunctionNaming` — `@Composable` exempt (PascalCase is the official Compose convention); test sources excluded (backtick names with spaces).
- `naming>TopLevelPropertyNaming` — off.
- `naming>MatchingDeclarationName` — off, because `*Navigation.kt` groups a route with its extensions.
- `exceptions>TooGenericExceptionCaught` — excluded for `Result.kt`; `resultOf { }` is deliberately catch-all and rethrows only `CancellationException`.
- `ktlint>FunctionSignature`, `ktlint>ClassSignature`, `ktlint>BlankLineBetweenWhenConditions` — off. **These are `ktlint_official`-only rules that forbid multiline signatures with trailing commas**, i.e. the AOSP/Now in Android style this project uses.

⚠️ **Detekt's ktlint wrapper ignores `ktlint_code_style` from `.editorconfig`.** It registers every ktlint rule as a detekt rule and activates them from `detekt.yml`. Setting `android_studio` in `.editorconfig` alone will NOT disable `ktlint_official` rules — they must be switched off in `detekt.yml`.
