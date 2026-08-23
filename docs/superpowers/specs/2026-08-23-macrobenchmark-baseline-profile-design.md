# Macrobenchmark + Baseline Profile — Diseño

Fecha: 2026-08-23
Estado: implementado

## Objetivo

Dejar operativo el módulo `:benchmark` que `CLAUDE.md` ya anticipaba
("Macrobenchmark / Baseline Profiles are not set up. They need a separate
`com.android.test` module (`:benchmark`)..."). El catálogo (`gradle/libs.versions.toml`)
ya tiene pre-provisionado todo lo necesario para esto: los plugins
`android-test`, `kotlin-android` y `baselineprofile`, las librerías
`androidx-benchmark-macro-junit4` y `androidx-uiautomator`, y
`androidx.profileinstaller` ya es dependencia de `:app`. Este trabajo es
cableado, no requiere agregar coordenadas nuevas.

Con esto, `:app` pasa de 6 a 6 variantes de shipping + 1 build type nuevo
(`benchmark`, no se distribuye) usado solo para medir, y gana un Baseline
Profile real que `androidx.profileinstaller` consume en el primer arranque
para acelerar la compilación AOT del código Compose/navegación.

## Decisiones ya tomadas

- **Versión del plugin `androidx.baselineprofile`: `1.5.0-rc01`, no `1.4.1`**
  (descubierto durante la implementación de la Task 1, confirmado contra un
  build real). `1.4.1` — la versión que originalmente traía el catálogo —
  busca un tipo `TestExtension` que no existe en el DSL nuevo de AGP 9
  (falla con "Extension of type 'TestExtension' does not exist"). El fix
  llegó río arriba en `1.5.0-alpha01` ("no longer requires newDsl=false in
  AGP 9.0"). El `benchmark` version key en `gradle/libs.versions.toml` pasa
  a `1.5.0-rc01`, lo cual también sube `androidx-benchmark-macro-junit4` (
  mismo version.ref).
- **Build type `benchmark` en `:app`**: `initWith(release)`, no debuggable,
  "profileable". Necesario porque medir sobre `debug` da tiempos falsos
  (overhead del instrumentador de Compose/ART) y AGP no deja perfilar un
  `release` normal sin este flag.
- **Flavor objetivo: solo `prod`**. `:benchmark` declara únicamente ese
  flavor (misma dimensión `environment`) — no necesita replicar `dev`/
  `staging`, ya que el código medido es el mismo entre flavors (solo cambia
  `BASE_URL`/`applicationIdSuffix`, irrelevante para el perfil de bytecode).
- **Namespace del manifiesto de `:benchmark`: `res/android`, no `res-auto`**
  (descubierto durante la Task 2, confirmado contra un build real). El plan
  original tenía `xmlns:android="http://schemas.android.com/apk/res-auto"`
  — correcto para atributos custom en XML de recursos, nunca para el
  prefijo `android:` de un manifiesto. Con la URI incorrecta, este
  manifiesto "gana" el binding del prefijo `android` al fusionarse con los
  manifiestos de androidx.benchmark/androidx.test, que sí usan la URI real
  — invisible hasta que se arma una variante que combina ambos, momento en
  que AAPT falla con "missing attribute 'android:name'" en casi todo el
  árbol.
- **Verificación con `verifyAll`, no con `build`**: `androidx.baselineprofile`
  autogenera variantes companion no-debug (`benchmarkRelease`,
  `nonMinifiedRelease`, y una autoreferencial `benchmarkBenchmark` porque
  `:benchmark` ya tiene su propio build type llamado `benchmark`) que un
  `build` genérico intenta armar todas, agotando el heap default de 2GB de
  Gradle. `verifyAll` (el gate real del proyecto) no las toca.
- **No se integra a `verifyAll`/`verifyCi`**: ambos son gates pensados para
  correr rápido sin dispositivo (detekt, lint, unit tests, cobertura).
  Macrobenchmark necesita un dispositivo/emulador conectado y tarda minutos
  por corrida — se documenta como comando manual, no como parte del CI
  rápido existente.
- **Un solo flujo perfilado por ahora**: arranque en frío + navegar a
  "Asistente IA" (el único feature real hoy, ver `feature.aiassistant`). No
  se perfila "Nuevo producto" ni "Almacenamiento seguro" porque son
  pantallas placeholder sin lógica real que valga la pena capturar en el
  perfil.

## Estructura del módulo

```
settings.gradle.kts        -> include(":benchmark")
benchmark/build.gradle.kts -> com.android.test + kotlin.android + baselineprofile
app/build.gradle.kts       -> + build type "benchmark", + plugin baselineprofile,
                               + dependencia baselineProfile(project(":benchmark"))
```

### `benchmark/build.gradle.kts`

```kotlin
plugins {
    id("com.android.test")
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.template.moduloone.benchmark"
    compileSdk { version = release(37) }

    defaultConfig {
        minSdk = 24
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Este proyecto no tiene farm de dispositivos fisicos: todo macrobenchmark
        // corre en emulador. Sin esto, androidx.benchmark falla duro con
        // "ERRORS (not suppressed): EMULATOR" en cada corrida.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
    }

    targetProjectPath = ":app"

    flavorDimensions += "environment"
    productFlavors {
        create("prod") { dimension = "environment" }
    }

    buildTypes {
        // Mismo nombre "benchmark" que el build type de :app (abajo) a propósito:
        // el plugin androidx.baselineprofile empareja variantes de :benchmark con
        // las de :app por nombre de build type; matchingFallbacks es el respaldo.
        // Esta build type es la del propio APK de instrumentación (sí puede ser
        // debuggable); la que debe ser no-debuggable/profileable es la de :app.
        create("benchmark") {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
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

**Actualizado durante la implementación**: la hipótesis original de este spec
era aplicar `kotlin-android` explícitamente en `:benchmark` por no depender
de una suposición no verificada sobre `com.android.test`. En la práctica,
AGP 9.3.1 falla al aplicarlo ("no longer required for Kotlin support since
AGP 9.0") — el soporte Kotlin integrado de AGP 9 sí cubre también los
módulos `com.android.test`, igual que `:app`. Tampoco funciona el alias
versionado `libs.plugins.android.test`: AGP 9.3.1 ya carga `com.android.test`
internamente, y aplicar el alias encima falla con "plugin is already on the
classpath with an unknown version". La solución confirmada es `id("com.android.test")`
sin versión y sin ningún plugin de Kotlin — mismo patrón que `:app`.

### `app/build.gradle.kts` — cambios

```kotlin
plugins {
    // ...existentes...
    alias(libs.plugins.baselineprofile)
}

android {
    buildTypes {
        release { /* ...existente... */ }
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            isProfileable = true
        }
    }
}

dependencies {
    // ...existentes...
    baselineProfile(project(":benchmark"))
}
```

## Tests en `:benchmark`

### `BaselineProfileGenerator.kt`

```kotlin
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(
        packageName = "com.template.moduloone",
    ) {
        pressHome()
        startActivityAndWait()
        // Espera el home y navega al unico flujo real hoy.
        device.findObject(By.text("Asistente IA")).click()
        device.waitForIdle()
    }
}
```

Corre con `gradlew.bat :app:generateProdReleaseBaselineProfile` (nombre real
confirmado en la Task 3 — vive en `:app`, no en `:benchmark`; el plugin
tambien expone `generateProdBaselineProfile` como agregado, pero este es el
que apunta especificamente a la variante `prodRelease`). El resultado se
escribe en
`app/src/prodRelease/generated/baselineProfiles/baseline-prof.txt` y se
empaqueta automáticamente en builds `prodRelease` futuros.

### `StartupBenchmark.kt`

```kotlin
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @Test
    fun startupNoCompilation() = benchmark(CompilationMode.None())

    @Test
    fun startupWithBaselineProfile() =
        benchmark(CompilationMode.Partial(baselineProfileMode = BaselineProfileMode.Require))

    private fun benchmark(compilationMode: CompilationMode) = rule.measureRepeated(
        packageName = "com.template.moduloone",
        metrics = listOf(StartupTimingMetric()),
        iterations = 5,
        startupMode = StartupMode.COLD,
        compilationMode = compilationMode,
    ) {
        pressHome()
        startActivityAndWait()
    }
}
```

Corre con `gradlew.bat :benchmark:connectedProdBenchmarkBenchmarkAndroidTest`
(nombre real confirmado en la Task 4 — el plugin genera 4 tasks
`connected<Flavor><BuildType><BuildType>AndroidTest` distintos por como
`androidx.baselineprofile` cruza sus propios build types generados con el
build type `benchmark` que ya existia en `:benchmark`) — requiere
un dispositivo/emulador conectado; en emulador da resultados más ruidosos
que en hardware real pero sigue siendo útil para validar que el pipeline
funciona. La suspensión de errores `EMULATOR` (ver snippet de
`benchmark/build.gradle.kts` arriba) está activada a propósito, así que
todas las métricas de este proyecto son medidas de emulador, no validadas
contra hardware físico.

## Documentación

- Actualizar el párrafo de `CLAUDE.md` bajo "Build configuration" que
  hoy dice "Macrobenchmark / Baseline Profiles are not set up" para
  reflejar el nuevo módulo, sus comandos y que el catálogo ya no tiene
  entradas "reservadas para el futuro" en esta área.

## Testing / verificación de este propio trabajo

- `gradlew.bat :benchmark:tasks` compila y resuelve la configuracion del
  modulo sin errores (no hay una tarea `compileBenchmarkKotlin` real — las
  tareas de compilacion son flavor-qualified, p. ej. `compileProdBenchmarkKotlin`).
- `gradlew.bat :app:assembleProdBenchmark` genera el APK del build type
  nuevo.
- `gradlew.bat :app:generateProdReleaseBaselineProfile` (con un emulador
  corriendo) produce el archivo de perfil.
- `gradlew.bat :benchmark:connectedProdBenchmarkBenchmarkAndroidTest` corre
  las dos clases de test y reporta métricas sin crashear.
- `gradlew.bat detekt verifyAll` (no `detekt build`: `androidx.baselineprofile`
  autogenera variantes companion no-debug adicionales por cada flavor —
  incluyendo una autoreferencial `benchmarkBenchmark`, porque `:benchmark`
  tiene su propio build type llamado `benchmark` — que un `build` genérico
  intenta armar todas, agotando el heap default de 2GB de Gradle;
  `verifyAll` solo toca las variantes `*Debug` preexistentes y no se ve
  afectado) sigue en verde — el módulo nuevo no debe romper nada existente.

## Fuera de alcance

- Gradle Managed Devices para correr esto en CI sin emulador manual (se
  documenta como posible mejora futura, no se configura ahora).
- Perfilar "Nuevo producto" / "Almacenamiento seguro" (placeholders sin
  lógica real, ver "Decisiones ya tomadas").
- Wiring automático de `verifyAll`/`verifyCi` (decisión explícita, ver
  arriba).
- Baseline Profiles específicos por flavor `dev`/`staging` (solo `prod`).
