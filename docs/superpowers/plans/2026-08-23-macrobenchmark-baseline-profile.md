# Macrobenchmark + Baseline Profile Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Stand up the `:benchmark` module (`com.android.test`) so the project can generate a real Baseline Profile for `:app` and measure cold-startup timing, closing the gap `CLAUDE.md` already documents ("Macrobenchmark / Baseline Profiles are not set up").

**Architecture:** A new `:benchmark` module targets `:app`'s new non-debuggable/profileable `benchmark` build type (flavor `prod` only). Two instrumented tests live there: `BaselineProfileGenerator` (produces the profile `:app` consumes) and `StartupBenchmark` (measures cold-start timing with/without that profile). The `androidx.baselineprofile` Gradle plugin wires the two modules together; no new dependency coordinates are needed, the catalog already has everything.

**Tech Stack:** AGP 9.3.1, `com.android.test` plugin, `org.jetbrains.kotlin.android`, `androidx.baselineprofile` 1.4.1, `androidx.benchmark:benchmark-macro-junit4` 1.4.1, `androidx.test.uiautomator:uiautomator` 2.4.0.

**Spec:** `docs/superpowers/specs/2026-08-23-macrobenchmark-baseline-profile-design.md`

## Global Constraints

- Target flavor for `:benchmark` is **`prod` only** — do not add `dev`/`staging` flavors to this module.
- The new `:app` build type is named **`benchmark`**, `initWith(release)`, `isDebuggable = false`, `isProfileable = true`, signed with the `debug` signing config (no keystore required).
- Do **not** wire any of this into the existing `verifyAll` / `verifyCi` tasks (`app/build.gradle.kts:144-177`) — those must stay device-free and fast.
- Package under test is always `com.template.moduloone` (the `prod` flavor has no `applicationIdSuffix`).
- No new entries needed in `gradle/libs.versions.toml` — every alias used below (`android-test`, `kotlin-android`, `baselineprofile`, `androidx-junit`, `androidx-test-runner`, `androidx-test-rules`, `androidx-uiautomator`, `androidx-benchmark-macro-junit4`) already exists.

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

Create `benchmark/src/main/AndroidManifest.xml`:
```xml
<manifest xmlns:android="http://schemas.android.com/apk/res-auto" />
```

- [ ] **Step 4: Create the module's build file**

Create `benchmark/build.gradle.kts`:
```kotlin
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.kotlin.android)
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
Expected: succeeds and lists standard Android test-module tasks (no source files yet, so this only proves the plugin configuration itself is valid — Task 2 wires the `:app` side that `targetProjectPath` and `matchingFallbacks` depend on, so full variant resolution is verified there).

- [ ] **Step 6: Commit**

```bash
git add settings.gradle.kts benchmark/build.gradle.kts benchmark/src/main/AndroidManifest.xml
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

    // ------------------------- Macrobenchmark / Baseline Profile -------------
    baselineProfile(project(":benchmark"))
```

- [ ] **Step 5: Verify the variant now builds**

Run: `gradlew.bat :app:assembleProdBenchmark`
Expected: BUILD SUCCESSFUL, produces `app/build/outputs/apk/prod/benchmark/app-prod-benchmark.apk`.

Run: `gradlew.bat :benchmark:tasks`
Expected: now also lists baseline-profile-related tasks (their exact names depend on the plugin version; confirm at least one task mentioning `BaselineProfile` appears).

- [ ] **Step 6: Verify nothing existing broke**

Run: `gradlew.bat detekt build`
Expected: BUILD SUCCESSFUL (same gate already green before this plan — see prior session).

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

Run: `gradlew.bat :app:generateProdBenchmarkBaselineProfile`

Note: confirm the exact task name first with `gradlew.bat :benchmark:tasks --all | grep -i baselineprofile` (or the PowerShell equivalent `Select-String`) — the `androidx.baselineprofile` plugin derives task names from the variant, and the precise casing/variant suffix (e.g. `generateProdBenchmarkBaselineProfile` vs `generateProdReleaseBaselineProfile`) must be confirmed against that listing before running it.

Expected: BUILD SUCCESSFUL, installs both the `prodBenchmark` app APK and the `:benchmark` test APK, runs the collection, uninstalls them.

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
Expected: following this project's own naming convention (`CLAUDE.md` documents `:app:connectedDevDebugAndroidTest`, i.e. `connected<Flavor><BuildType>AndroidTest`), the task for a module with flavor `prod` and build type `benchmark` should be `connectedProdBenchmarkAndroidTest`. Confirm that exact name appears in the listing before running it — this is a plan-text ruling (documented uncertainty, same class as Task 3 Step 4's task-name check), not a guess to make silently.

- [ ] **Step 3: Run the benchmark**

Run: `gradlew.bat :benchmark:connectedProdBenchmarkAndroidTest` (substitute the name confirmed in Step 2 if different)
Expected: BUILD SUCCESSFUL, both tests report `PASSED`. Emulator timing is expected to be noisier than real hardware — a numeric result (not a crash) is the bar for this task, not a specific millisecond value.

- [ ] **Step 4: Check the results output**

Run: `find benchmark/build/outputs/connected_android_test_additional_output -iname "*.json" 2>/dev/null`
Expected: at least one `*-benchmarkData.json` file, one per test, containing `StartupTimingMetric` measurements.

- [ ] **Step 5: Commit**

```bash
git add benchmark/src/main/java/com/template/moduloone/benchmark/StartupBenchmark.kt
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
`gradlew.bat :app:generateProdBenchmarkBaselineProfile` (confirm the exact
task name via `gradlew.bat :benchmark:tasks --all`); run the timing
comparison with `gradlew.bat :benchmark:connectedBenchmarkAndroidTest`.
```

- [ ] **Step 3: Run the full verification gate**

Run: `gradlew.bat detekt build`
Expected: BUILD SUCCESSFUL — confirms Tasks 1-4 didn't regress the existing 6 shipping variants, unit tests, lint, or coverage.

- [ ] **Step 4: Commit**

```bash
git add CLAUDE.md
git commit -m "Document the :benchmark module setup in CLAUDE.md"
```
