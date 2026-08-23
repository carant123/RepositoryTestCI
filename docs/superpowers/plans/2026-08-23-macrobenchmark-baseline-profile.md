# Macrobenchmark + Baseline Profile Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stand up the `:benchmark` module (`com.android.test`) so the project can generate a real Baseline Profile for `:app` and measure cold-startup timing, closing the gap `CLAUDE.md` already documents ("Macrobenchmark / Baseline Profiles are not set up").

**Architecture:** A new `:benchmark` module targets `:app`'s new non-debuggable/profileable `benchmark` build type (flavor `prod` only). Two instrumented tests live there: `BaselineProfileGenerator` (produces the profile `:app` consumes) and `StartupBenchmark` (measures cold-start timing with/without that profile). The `androidx.baselineprofile` Gradle plugin wires the two modules together; no new dependency coordinates are needed, the catalog already has everything.

**Tech Stack:** AGP 9.3.1, `com.android.test` plugin (applied unversioned, see Task 1 ruling), `androidx.baselineprofile` **1.5.0-rc01** (bumped from the catalog's original 1.4.1 during Task 1 — 1.4.1's `TestExtension` lookup is incompatible with AGP 9's split DSL; fixed upstream in 1.5.0-alpha01+, see Global Constraints), `androidx.benchmark:benchmark-macro-junit4` 1.5.0-rc01 (same `benchmark` version key), `androidx.test.uiautomator:uiautomator` 2.4.0.

**Spec:** `docs/superpowers/specs/2026-08-23-macrobenchmark-baseline-profile-design.md`

## Global Constraints

- Target flavor for `:benchmark` is **`prod` only** — do not add `dev`/`staging` flavors to this module.
- The new `:app` build type is named **`benchmark`**, `initWith(release)`, `isDebuggable = false`, `isProfileable = true`, signed with the `debug` signing config (no keystore required).
- Do **not** wire any of this into the existing `verifyAll` / `verifyCi` tasks (`app/build.gradle.kts:144-177`) — those must stay device-free and fast.
- Package under test is always `com.template.moduloone` (the `prod` flavor has no `applicationIdSuffix`).
- No new catalog **entries** needed — every alias used below (`baselineprofile`, `androidx-junit`, `androidx-test-runner`, `androidx-test-rules`, `androidx-uiautomator`, `androidx-benchmark-macro-junit4`) already exists in `gradle/libs.versions.toml`. One existing **value** does need to change: the `benchmark` version key (line 79, currently `"1.4.1"`) must be bumped to **`"1.5.0-rc01"`** — see Task 1 Step 4a. `androidx.baselineprofile` 1.4.1 predates AGP 9's DSL split (it looks for a `TestExtension` type that no longer exists) and only compiles/configures starting at 1.5.0-alpha01, confirmed against a real build against AGP 9.3.1 during Task 1.
- The `android-test` and `kotlin-android` plugin catalog aliases exist but are **not used** by `:benchmark` — apply `id("com.android.test")` unversioned and no Kotlin plugin at all instead (see Task 1's corrected plugins block). AGP 9.3.1 already loads `com.android.test` internally; applying the versioned catalog alias on top conflicts, and AGP 9's built-in Kotlin support already covers `com.android.test` modules the same way it covers `:app`.
- `benchmark/src/main/AndroidManifest.xml`'s namespace must be
  `xmlns:android="http://schemas.android.com/apk/res/android"` — **not**
  `res-auto` (the original plan text had this wrong; `res-auto` is only
  correct for custom attributes in resource XML, never for a manifest's
  `android:` prefix, and the wrong URI causes a manifest-merger namespace
  collision that only surfaces once a variant combining this manifest with
  androidx library manifests is actually built, breaking AAPT resource
  linking with "missing attribute 'android:name'" — see Task 2 Step 3
  ruling). Found and fixed during Task 2; if reading this before Task 1 has
  run, use the corrected content directly.
- From Task 2 onward, **never** run the bare `gradlew.bat detekt build` (or
  `build`/`assemble` with no variant qualifier) as a regression check.
  `androidx.baselineprofile` auto-generates extra non-debug companion build
  types (`benchmarkRelease`, `nonMinifiedRelease`, and — because `:benchmark`
  itself has a build type literally named `benchmark` — self-referential
  `benchmarkBenchmark`/`nonMinifiedBenchmark` ones) for every flavor. A plain
  `build` tries to assemble all of them, roughly triples the release-like
  variant count, and reliably exhausts the project's default 2 GiB Gradle
  heap (confirmed reproducible even with the manifest fix applied). Use
  `gradlew.bat detekt verifyAll` instead — the project's own real CI gate,
  which only ever touches the pre-existing `*Debug` variants across the
  three flavors and is unaffected by any of this.

---

## Task 1: Scaffold the `:benchmark` module

**Files:**
- Modify: `settings.gradle.kts` (add module include)
- Create: `benchmark/build.gradle.kts`
- Create: `benchmark/src/main/AndroidManifest.xml`

**Interfaces:**
- Produces: a Gradle subproject `:benchmark` that Gradle recognizes (`gradlew.bat projects` lists it), with no source files yet.

- [ ] **Step 1: Confirm the module doesn't exist yet**

Run: `gradlew.bat projects`
Expected: output lists only `Root project 'ModuloOne'` and `:app` — no `:benchmark`.

- [ ] **Step 2: Add the module to settings.gradle.kts**

Edit `settings.gradle.kts`, changing:
```kotlin
rootProject.name = "ModuloOne"
include(":app")
```
to:
```kotlin
rootProject.name = "ModuloOne"
include(":app")
include(":benchmark")
```

- [ ] **Step 3: Create the module's manifest**

> **Ruling (found and fixed during Task 2, corrected here retroactively):**
> the original plan text had the wrong namespace URI —
> `http://schemas.android.com/apk/res-auto` is for custom attributes in
> resource XML (layouts etc.), never for `AndroidManifest.xml`'s `android:`
> prefix, which must always be `http://schemas.android.com/apk/res/android`.
> With the wrong URI, this module's own manifest fragment silently "wins"
> the `android` prefix binding during manifest merging, while merged
> library fragments (androidx.benchmark, androidx.test, ...) that correctly
> use the real Android namespace get demoted to a second prefix
> (`android1`) — invisible until AGP's `androidx.baselineprofile` plugin
> actually builds a variant combining this manifest with those library
> fragments (which none of Task 1's own verification steps did), at which
> point AAPT fails with "missing attribute 'android:name'" on nearly every
> element. Confirmed by the controller: reproduced the failure with the
> original URI, fixed it with the corrected one, verified
> `gradlew.bat :benchmark:processProdBenchmarkBenchmarkResources` succeeds.

Create `benchmark/src/main/AndroidManifest.xml`:
```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android" />
```

If Task 1 is already complete on this branch with the old (wrong) content,
fix it in place as part of this task: `benchmark/src/main/AndroidManifest.xml`
already exists with `xmlns:android="http://schemas.android.com/apk/res-auto"` —
change that one URI to `http://schemas.android.com/apk/res/android` and
include it in this task's commit alongside the `:app` changes, with a note
in the commit message that it corrects a Task 1 plan defect.

- [ ] **Step 4a: Bump the `benchmark` catalog version (AGP 9 compatibility fix)**

`androidx.baselineprofile` 1.4.1 (the version already in the catalog) fails
to configure against AGP 9.3.1 with "Extension of type 'TestExtension' does
not exist" — it predates AGP 9's DSL split. This was fixed upstream starting
at 1.5.0-alpha01 ("Baseline Profile Gradle Plugin no longer requires
newDsl=false in AGP 9.0"); 1.5.0-rc01 is the current release.

In `gradle/libs.versions.toml`, change line 79 from:
```toml
benchmark = "1.4.1"
```
to:
```toml
benchmark = "1.5.0-rc01"
```
This is the single version key backing both `androidx-benchmark-macro-junit4`
and the `baselineprofile` plugin alias — bumping it here updates both.

- [ ] **Step 4b: Create the module's build file**

Create `benchmark/build.gradle.kts`:

> **Ruling (updated during implementation):** the plugins block below was
> corrected from the original plan text after the Task 1 implementer hit two
> AGP 9.3.1 failures: `alias(libs.plugins.android.test)` conflicts ("plugin
> is already on the classpath with an unknown version" — AGP 9 loads
> `com.android.test` internally) and `alias(libs.plugins.kotlin.android)`
> fails ("no longer required for Kotlin support since AGP 9.0"). The fix is
> `id("com.android.test")` unversioned, and dropping `kotlin.android`
> entirely — the exact same AGP-9-built-in-Kotlin-support convention
> `app/build.gradle.kts:6-8` already documents for `:app`, now confirmed to
> also cover `com.android.test` modules.

```kotlin
plugins {
    id("com.android.test")
    // OJO: NO se aplica org.jetbrains.kotlin.android, mismo motivo que en
    // :app (ver app/build.gradle.kts) — AGP 9 trae soporte Kotlin integrado
    // tambien para modulos com.android.test. Tampoco se usa el alias
    // versionado libs.plugins.android.test: AGP 9.3.1 ya carga com.android.test
    // internamente: aplicar el alias versionado encima falla con "plugin is
    // already on the classpath with an unknown version".
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.template.moduloone.benchmark"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 24
        targetSdk = 37

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    targetProjectPath = ":app"

    flavorDimensions += "environment"
    productFlavors {
        create("prod") {
            dimension = "environment"
        }
    }

    buildTypes {
        // Same name "benchmark" as :app's build type (Task 2) on purpose: the
        // androidx.baselineprofile plugin matches :benchmark variants to :app
        // variants by build type name first, matchingFallbacks as a safety net.
        // This is the instrumentation APK's own build type — it can stay
        // debuggable; the one that must be non-debuggable/profileable is :app's.
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.rules)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
```

- [ ] **Step 5: Verify the module is now recognized**

Run: `gradlew.bat projects`
Expected: output now lists `:benchmark` alongside `:app`.

Run: `gradlew.bat :benchmark:tasks`
Expected: BUILD SUCCESSFUL (confirmed with `benchmark = "1.5.0-rc01"`). Lists
standard Android test-module tasks, plus extra install/connectedAndroidTest
tasks the `baselineprofile` plugin generates on its own for profile
generation (e.g. `installProdBenchmarkBenchmark`,
`installProdNonMinifiedBenchmark`, `connectedProdBenchmarkBenchmarkAndroidTest`,
`connectedProdNonMinifiedReleaseAndroidTest`) — that's expected plugin
behavior (it creates non-minified variants for accurate profile capture),
not a misconfiguration. No source files exist yet, so this only proves the
plugin configuration itself is valid — Task 2 wires the `:app` side that
`targetProjectPath` and `matchingFallbacks` depend on, so full variant
resolution is verified there.

- [ ] **Step 6: Commit**

```bash
git add gradle/libs.versions.toml settings.gradle.kts benchmark/build.gradle.kts benchmark/src/main/AndroidManifest.xml
git commit -m "Scaffold the :benchmark module"
```

---

## Task 2: Add the `benchmark` build type and baselineprofile plugin to `:app`

**Files:**
- Modify: `app/build.gradle.kts:4-21` (plugins block)
- Modify: `app/build.gradle.kts:103-112` (buildTypes block)
- Modify: `app/build.gradle.kts:338-341` (dependencies, Diagnostico section)

**Interfaces:**
- Consumes: `:benchmark` module from Task 1 (via `project(":benchmark")`).
- Produces: `:app`'s `prodBenchmark` variant, buildable with `assembleProdBenchmark`; the `baselineProfile` dependency configuration other tasks (Task 3) generate into.

- [ ] **Step 1: Confirm the variant doesn't exist yet**

Run: `gradlew.bat :app:assembleProdBenchmark`
Expected: FAILS — Gradle reports no such task (the `benchmark` build type doesn't exist yet).

- [ ] **Step 2: Add the baselineprofile plugin**

In `app/build.gradle.kts`, change the plugins block (lines 4-21):
```kotlin
plugins {
    alias(libs.plugins.android.application)
    // OJO: NO se aplica org.jetbrains.kotlin.android. AGP 9 trae soporte Kotlin
    // integrado (este modulo ya compilaba .kt sin ese plugin); aplicarlo duplicaria
    // el compilador. El alias sigue en el catalogo por si se anade un modulo JVM puro.
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.detekt)
    alias(libs.plugins.protobuf)
    alias(libs.plugins.secrets.gradle.plugin)
    alias(libs.plugins.kover)
    alias(libs.plugins.baselineprofile)
    // apply false: se activan mas abajo solo si existe app/google-services.json,
    // igual que el signingConfig de release solo se activa si existe keystore.properties.
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}
```
(only addition: `alias(libs.plugins.baselineprofile)` after `alias(libs.plugins.kover)`)

- [ ] **Step 3: Add the benchmark build type**

Change the buildTypes block (lines 103-112) from:
```kotlin
    buildTypes {
        release {
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = false
            }
        }
    }
```
to:
```kotlin
    buildTypes {
        release {
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = false
            }
        }
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            isProfileable = true
        }
    }
```

- [ ] **Step 4: Add the baselineProfile dependency**

> **Ruling (found during this task):** `create("benchmark") { initWith(getByName("release")) }`
> copies DSL properties (signing, debuggable, proguard) but does **not**
> copy dependency configurations. `NetworkModule.kt` unconditionally
> references `ChuckerInterceptor` in the shared `main` source set, which
> otherwise only ever gets an implementation via `debugImplementation` or
> `releaseImplementation` — without an equivalent for `benchmark`,
> `:app:kspProdBenchmarkKotlin` fails with an unresolved-symbol error on
> every Hilt binding in that file. Add a matching `benchmarkImplementation`
> using the no-op artifact (this build type is non-debuggable/release-like,
> same reasoning as `releaseImplementation`). `libs.leakcanary.android`
> needs no equivalent — nothing in `main` references LeakCanary directly,
> it only self-installs via manifest merging in whichever build types
> declare the dependency at all.

Change the Diagnostico dependencies (lines 338-341) from:
```kotlin
    // ------------------------------ Diagnostico -------------------------------
    debugImplementation(libs.chucker)
    releaseImplementation(libs.chucker.no.op)
    debugImplementation(libs.leakcanary.android)
```
to:
```kotlin
    // ------------------------------ Diagnostico -------------------------------
    debugImplementation(libs.chucker)
    releaseImplementation(libs.chucker.no.op)
    debugImplementation(libs.leakcanary.android)
    // benchmark no hereda dependencias de release via initWith (initWith solo
    // copia propiedades del DSL) — NetworkModule referencia ChuckerInterceptor
    // sin condicional, asi que necesita su propio no-op aqui.
    "benchmarkImplementation"(libs.chucker.no.op)

    // ------------------------- Macrobenchmark / Baseline Profile -------------
    baselineProfile(project(":benchmark"))
```

- [ ] **Step 5: Verify the variant now builds**

Run: `gradlew.bat :app:assembleProdBenchmark`
Expected: BUILD SUCCESSFUL, produces `app/build/outputs/apk/prod/benchmark/app-prod-benchmark.apk`.

Run: `gradlew.bat :benchmark:tasks`
Expected: now also lists baseline-profile-related tasks (their exact names depend on the plugin version; confirm at least one task mentioning `BaselineProfile` appears).

- [ ] **Step 6: Verify nothing existing broke**

> **Ruling (found during this task):** do NOT run `gradlew.bat detekt build`
> here. `build` is the generic AGP lifecycle task — it assembles *every*
> variant, and `androidx.baselineprofile` automatically creates extra
> non-debug companion build types (`benchmarkRelease`, `nonMinifiedRelease`,
> plus `benchmarkBenchmark`/`nonMinifiedBenchmark` self-referential ones from
> combining with our own manually-named `benchmark` build type) for every
> flavor. That roughly triples the release-like variant count, and a plain
> `build` reliably exhausts the project's default 2 GiB heap
> (`org.gradle.jvmargs` in `gradle.properties`, unrelated to this plan —
> confirmed reproducible even with the Step 3 manifest fix applied). None of
> those extra variants are ever intentionally built by this plan (Tasks 3/4
> only ever target `prodBenchmark`), and the project's own `verifyAll` task
> (`app/build.gradle.kts:159-177`) never touches them either — it only
> exercises the pre-existing `*Debug` variants across the three flavors,
> which this task's changes do not affect. Use the project's real gate
> instead:

Run: `gradlew.bat detekt verifyAll`
Expected: BUILD SUCCESSFUL (same gate already green before this plan — see prior session; unaffected by the new `benchmark` build type or the extra plugin-generated variants, since `verifyAll` never builds them).

- [ ] **Step 7: Commit**

```bash
git add app/build.gradle.kts
git commit -m "Add benchmark build type and baselineprofile plugin to :app"
```

---

## Task 3: BaselineProfileGenerator — generate a real Baseline Profile

**Files:**
- Create: `benchmark/src/main/java/com/template/moduloone/benchmark/BaselineProfileGenerator.kt`

**Interfaces:**
- Consumes: `:app`'s `prodBenchmark` variant (Task 2), package name `com.template.moduloone`.
- Produces: `app/src/prodRelease/generated/baselineProfiles/baseline-prof.txt`, consumed automatically by future `prodRelease` builds via `androidx.profileinstaller` (already a dependency of `:app`).

This step requires a connected device or running emulator (e.g. the `Pixel_8_Pro` AVD used earlier in this project).

- [ ] **Step 1: Confirm no profile exists yet**

Run: `ls app/src/prodRelease/generated/baselineProfiles/ 2>&1 || echo "not found"`
Expected: `not found` (directory doesn't exist yet).

- [ ] **Step 2: Write the generator test**

Create `benchmark/src/main/java/com/template/moduloone/benchmark/BaselineProfileGenerator.kt`:
```kotlin
package com.template.moduloone.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = "com.template.moduloone",
    ) {
        pressHome()
        startActivityAndWait()

        device.findObject(By.text("Asistente IA")).click()
        device.waitForIdle()
    }
}
```

- [ ] **Step 3: Start an emulator if none is running**

Run: `"/c/Users/Carlos/AppData/Local/Android/Sdk/platform-tools/adb.exe" devices`
If the list is empty, start one (background) and wait for boot:
```bash
"/c/Users/Carlos/AppData/Local/Android/Sdk/emulator/emulator.exe" -avd Pixel_8_Pro -no-snapshot-load -no-boot-anim &
```
Then poll `adb shell getprop sys.boot_completed` until it prints `1` before continuing.

- [ ] **Step 4: Run the generator**

**Confirmed real task name (found during this task): `gradlew.bat :app:generateProdReleaseBaselineProfile`** — lives on `:app`, not `:benchmark` (the generator's own `collectProd...BaselineProfile` tasks live on `:benchmark`, but the one to actually run is the aggregating one on `:app`). Confirm with `gradlew.bat :app:tasks --all | grep -i baselineprofile` (or PowerShell `Select-String`) if re-verifying — `androidx.baselineprofile` also exposes a `generateProdBaselineProfile` aggregate task; `generateProdReleaseBaselineProfile` is the one that targets the shipping `prodRelease` variant specifically.

Run: `gradlew.bat :app:generateProdReleaseBaselineProfile`

Expected: BUILD SUCCESSFUL, installs both the `prodRelease` app APK (built via the `benchmark` build type's matching) and the `:benchmark` test APK, runs the collection, uninstalls them.

- [ ] **Step 5: Verify the profile was written**

Run: `ls -la app/src/prodRelease/generated/baselineProfiles/`
Expected: a `baseline-prof.txt` file exists and is non-empty (`wc -l` reports more than a handful of lines — hundreds of class/method rules is typical even for this small an app).

- [ ] **Step 6: Commit**

```bash
git add benchmark/src/main/java/com/template/moduloone/benchmark/BaselineProfileGenerator.kt app/src/prodRelease/generated/baselineProfiles/baseline-prof.txt
git commit -m "Add BaselineProfileGenerator and generate the initial baseline profile"
```

---

## Task 4: StartupBenchmark — measure cold-startup timing

**Files:**
- Create: `benchmark/src/main/java/com/template/moduloone/benchmark/StartupBenchmark.kt`

**Interfaces:**
- Consumes: `:app`'s `prodBenchmark` variant (Task 2), package name `com.template.moduloone`, the baseline profile from Task 3 (only affects the `startupWithBaselineProfile` test — it still passes without one, just with `CompilationMode.Partial` falling back to no profile).

- [ ] **Step 1: Write the benchmark test**

Create `benchmark/src/main/java/com/template/moduloone/benchmark/StartupBenchmark.kt`:
```kotlin
package com.template.moduloone.benchmark

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun startupNoCompilation() = benchmark(CompilationMode.None())

    @Test
    fun startupWithBaselineProfile() = benchmark(
        CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require),
    )

    private fun benchmark(compilationMode: CompilationMode) = rule.measureRepeated(
        packageName = "com.template.moduloone",
        metrics = listOf(StartupTimingMetric()),
        iterations = STARTUP_ITERATIONS,
        startupMode = StartupMode.COLD,
        compilationMode = compilationMode,
    ) {
        pressHome()
        startActivityAndWait()
    }
}

private const val STARTUP_ITERATIONS = 5
```

- [ ] **Step 2: Confirm the exact connected-test task name**

Run: `gradlew.bat :benchmark:tasks --all | grep -i connected` (or PowerShell `Select-String`)
Expected: the plan's original guess (`connectedProdBenchmarkAndroidTest`, following the naive `connected<Flavor><BuildType>AndroidTest` pattern) does **not** exist. **Confirmed real name (found during this task): `connectedProdBenchmarkBenchmarkAndroidTest`.** `androidx.baselineprofile` auto-generates extra companion build types on `:benchmark` itself (crossing its own manually-declared `benchmark` build type with the plugin's automatic `nonMinified`/`release` companions), producing 4 real connected-test tasks instead of 1:
`connectedProdBenchmarkBenchmarkAndroidTest`, `connectedProdBenchmarkReleaseAndroidTest`, `connectedProdNonMinifiedBenchmarkAndroidTest`, `connectedProdNonMinifiedReleaseAndroidTest`. Use `connectedProdBenchmarkBenchmarkAndroidTest` — verified to build and install `:app`'s `prodRelease` variant, the one carrying Task 3's generated profile. Still worth re-confirming with the grep above in case a future plugin/AGP version changes this naming again.

- [ ] **Step 2a: Persist the emulator-error suppression (ruling, found during this task)**

`androidx.benchmark` hard-fails startup benchmarks with `AssertionError: ERRORS (not suppressed): EMULATOR` by default when running on an emulator (not a physical device) — a deliberate gate, since emulator timing is noisier. This project has no physical-device farm anywhere in its setup (every benchmark/manual test in this whole plan ran on the `Pixel_8_Pro` AVD) and does not intend to add one, so suppress it permanently rather than requiring a `-P` flag on every invocation forever.

In `benchmark/build.gradle.kts`, add to `defaultConfig` (inside the `android { }` block, alongside `testInstrumentationRunner`):
```kotlin
    defaultConfig {
        minSdk = 24
        targetSdk = 37

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Este proyecto no tiene farm de dispositivos fisicos: todo macrobenchmark
        // corre en emulador. Sin esto, androidx.benchmark falla duro con
        // "ERRORS (not suppressed): EMULATOR" en cada corrida.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
    }
```

- [ ] **Step 3: Run the benchmark**

Run: `gradlew.bat :benchmark:connectedProdBenchmarkBenchmarkAndroidTest`
Expected: BUILD SUCCESSFUL, both tests report `PASSED` — without needing any `-P` command-line flag now that Step 2a persists the suppression. Emulator timing is expected to be noisier than real hardware — a numeric result (not a crash) is the bar for this task, not a specific millisecond value.

- [ ] **Step 4: Check the results output**

Run: `find benchmark/build/outputs/connected_android_test_additional_output -iname "*.json" 2>/dev/null`
Expected: at least one `*-benchmarkData.json` file, one per test, containing `StartupTimingMetric` measurements.

- [ ] **Step 5: Commit**

```bash
git add benchmark/src/main/java/com/template/moduloone/benchmark/StartupBenchmark.kt benchmark/build.gradle.kts
git commit -m "Add StartupBenchmark comparing no-compilation vs baseline-profile cold start"
```

---

## Task 5: Update CLAUDE.md and run the full verification gate

**Files:**
- Modify: `CLAUDE.md` (the paragraph documenting Macrobenchmark as absent, under "Build configuration")

**Interfaces:**
- Consumes: nothing new — this is documentation + final regression check for Tasks 1-4.

- [ ] **Step 1: Locate the current paragraph**

Run: `grep -n "Macrobenchmark" CLAUDE.md`
Expected: shows the line(s) in the "Build configuration" section currently reading roughly: "**Macrobenchmark / Baseline Profiles are not set up.** They need a separate `com.android.test` module (`:benchmark`)... The catalog already carries `androidx.baselineprofile`, `benchmark-macro-junit4` and `uiautomator` for that day; `androidx.profileinstaller` (the app-side half) is already a dependency."

- [ ] **Step 2: Replace it**

Replace that paragraph with:
```markdown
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
```

- [ ] **Step 3: Run the full verification gate**

Run: `gradlew.bat detekt verifyAll` (not `detekt build` — see Task 2 Step 6's
ruling: `build` assembles every variant including ones `androidx.baselineprofile`
auto-generates, which reliably exhausts the default 2 GiB heap and is never
something this plan needs).
Expected: BUILD SUCCESSFUL — confirms Tasks 1-4 didn't regress the existing 6 shipping variants, unit tests, lint, or coverage.

- [ ] **Step 4: Commit**

```bash
git add CLAUDE.md
git commit -m "Document the :benchmark module setup in CLAUDE.md"
```
