# Macrobenchmark + Baseline Profile — Diseño

Fecha: 2026-08-23
Estado: aprobado, pendiente de plan de implementación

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

- **Build type `benchmark` en `:app`**: `initWith(release)`, no debuggable,
  "profileable". Necesario porque medir sobre `debug` da tiempos falsos
  (overhead del instrumentador de Compose/ART) y AGP no deja perfilar un
  `release` normal sin este flag.
- **Flavor objetivo: solo `prod`**. `:benchmark` declara únicamente ese
  flavor (misma dimensión `environment`) — no necesita replicar `dev`/
  `staging`, ya que el código medido es el mismo entre flavors (solo cambia
  `BASE_URL`/`applicationIdSuffix`, irrelevante para el perfil de bytecode).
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
    alias(libs.plugins.android.test)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.template.moduloone.benchmark"
    compileSdk { version = release(37) }

    defaultConfig {
        minSdk = 24
        targetSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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

`kotlin-android` sí se aplica aquí (a diferencia de `:app`): la nota de
`CLAUDE.md` sobre el soporte Kotlin integrado de AGP 9 es específica del
módulo `:app` ya validado; `:benchmark` es un módulo nuevo y usa el plugin
estándar para no depender de una suposición no verificada sobre
`com.android.test`. Si en la implementación se confirma que el soporte
integrado también cubre este tipo de módulo, se cae el alias sin drama.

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

Corre con `gradlew.bat :app:generateProdBenchmarkBaselineProfile` (nombre
exacto de tarea a confirmar en implementación; el plugin lo deriva de la
variante). El resultado se escribe en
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

Corre con `gradlew.bat :benchmark:connectedBenchmarkAndroidTest` — requiere
un dispositivo/emulador conectado; en emulador da resultados más ruidosos
que en hardware real pero sigue siendo útil para validar que el pipeline
funciona.

## Documentación

- Actualizar el párrafo de `CLAUDE.md` bajo "Build configuration" que
  hoy dice "Macrobenchmark / Baseline Profiles are not set up" para
  reflejar el nuevo módulo, sus comandos y que el catálogo ya no tiene
  entradas "reservadas para el futuro" en esta área.

## Testing / verificación de este propio trabajo

- `gradlew.bat :benchmark:compileBenchmarkKotlin` (o equivalente) compila
  sin errores.
- `gradlew.bat :app:assembleProdBenchmark` genera el APK del build type
  nuevo.
- `gradlew.bat :app:generateProdBenchmarkBaselineProfile` (con un emulador
  corriendo) produce el archivo de perfil.
- `gradlew.bat :benchmark:connectedBenchmarkAndroidTest` corre las dos
  clases de test y reporta métricas sin crashear.
- `gradlew.bat detekt build` (el gate ya usado en esta sesión) sigue en
  verde — el módulo nuevo no debe romper nada existente.

## Fuera de alcance

- Gradle Managed Devices para correr esto en CI sin emulador manual (se
  documenta como posible mejora futura, no se configura ahora).
- Perfilar "Nuevo producto" / "Almacenamiento seguro" (placeholders sin
  lógica real, ver "Decisiones ya tomadas").
- Wiring automático de `verifyAll`/`verifyCi` (decisión explícita, ver
  arriba).
- Baseline Profiles específicos por flavor `dev`/`staging` (solo `prod`).
