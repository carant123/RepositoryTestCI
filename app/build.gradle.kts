import java.io.FileInputStream
import java.util.Properties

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

// Ausente en CI/otras maquinas: assembleRelease sigue compilando, solo queda sin firmar.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        load(FileInputStream(keystorePropertiesFile))
    }
}

// Ausente en CI/otras maquinas / sin proyecto de Firebase creado todavia: el build
// sigue compilando igual, solo queda sin Crashlytics activo (ver CRASHLYTICS_CONFIGURED
// mas abajo y su uso en ModuloOneApplication).
val googleServicesFile = file("google-services.json")
if (googleServicesFile.exists()) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

android {
    namespace = "com.template.moduloone"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.template.moduloone"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("boolean", "CRASHLYTICS_CONFIGURED", "${googleServicesFile.exists()}")
    }

    // Una sola dimension (environment): dev / staging / prod.
    // BASE_URL vive por flavor, no en defaultConfig.
    flavorDimensions += "environment"

    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField("String", "BASE_URL", "\"https://dev.example.com/api/\"")
        }
        create("staging") {
            dimension = "environment"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            buildConfigField("String", "BASE_URL", "\"https://staging.example.com/api/\"")
        }
        create("prod") {
            dimension = "environment"
            buildConfigField("String", "BASE_URL", "\"https://example.com/api/\"")
        }
    }

    // Restriccion de la API key por SHA-1 en el proveedor: gradlew.bat signingReport
    // da el SHA-1 de cada variant (debug y, con este signingConfig, tambien release).
    // Pasos si el proveedor es Google (Maps/Places/Firebase/etc):
    //   1. console.cloud.google.com -> proyecto correcto -> APIs & Services -> Credentials.
    //   2. Click en la key -> Application restrictions -> Android apps.
    //   3. Add package name + fingerprint: com.template.moduloone + el SHA-1
    //      (una entrada por variant: debug y release).
    //   4. Save (tarda unos minutos en propagar).
    // Si el proveedor no es Google: la restriccion por SHA-1 es especifica de Google
    // APIs (via header X-Android-Cert); otros proveedores usan IP allowlist o no
    // ofrecen restriccion Android nativa.
    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

detekt {
    // Delta sobre el ruleset por defecto, no un ruleset completo.
    buildUponDefaultConfig = true
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
}

kover {
    // Piso inicial (fines de aprendizaje / demo DevOps): la cobertura actual
    // del proyecto ronda el 30% de lineas. Se fija por debajo, en 25%, para
    // que koverVerify falle solo ante una regresion real, no por ruido.
    reports {
        verify {
            rule {
                minBound(25)
            }
        }
    }
}

// Task personalizada (fines de aprendizaje / demo DevOps): gate rapido para PRs.
// Solo valida la variante dev, para dar feedback en pocos minutos.
tasks.register("verifyCi") {
    group = "verification"
    description = "Corre detekt, lint, tests y cobertura solo en dev (gate rapido de PR)"
    dependsOn(
        "detekt",
        "lintDevDebug",
        "testDevDebugUnitTest",
        "koverVerifyDevDebug",
    )
}

// Task personalizada (fines de aprendizaje / demo DevOps): un solo comando que
// encadena analisis estatico (Detekt + Android Lint completo), los unit tests
// y el reporte de cobertura (Kover) de las tres variantes de environment.
// Gate exhaustivo para merges a main / releases, donde el tiempo no es critico.
tasks.register("verifyAll") {
    group = "verification"
    description = "Corre detekt, lint, unit tests y cobertura de dev/staging/prod en un solo comando"
    dependsOn(
        "detekt",
        "lintDevDebug",
        "lintStagingDebug",
        "lintProdDebug",
        "testDevDebugUnitTest",
        "testStagingDebugUnitTest",
        "testProdDebugUnitTest",
        "koverHtmlReportDevDebug",
        "koverHtmlReportStagingDebug",
        "koverHtmlReportProdDebug",
        "koverVerifyDevDebug",
        "koverVerifyStagingDebug",
        "koverVerifyProdDebug",
    )
}

// Task personalizada (fines de aprendizaje / demo DevOps): genera CHANGELOG.md
// a partir del historial de git. providers.exec { } difiere la ejecucion real
// hasta doLast, lo que mantiene la task compatible con configuration cache.
tasks.register("generateChangelog") {
    group = "documentation"
    description = "Genera CHANGELOG.md con los ultimos 50 commits del repositorio"
    val changelogFile = rootProject.layout.projectDirectory.file("CHANGELOG.md")
    val gitLog = providers.exec {
        workingDir = rootDir
        commandLine("git", "log", "--pretty=format:- %s (%h)", "-n", "50")
    }.standardOutput.asText
    doLast {
        val header = "# Changelog\n\nGenerado automaticamente con \$gradlew.bat generateChangelog.\n\n"
        changelogFile.asFile.writeText(header + gitLog.get() + "\n")
    }
}

// Task personalizada (fines de aprendizaje / demo DevOps): borra APKs/AABs
// viejos de build/outputs para no acumular artefactos en una maquina de CI.
tasks.register("cleanOldBuilds") {
    group = "build"
    description = "Borra APKs/AABs en build/outputs con mas de 7 dias de antiguedad"
    val outputsDir = layout.buildDirectory.dir("outputs")
    val retentionDays = 7L
    doLast {
        val dir = outputsDir.get().asFile
        if (!dir.exists()) {
            println("build/outputs no existe todavia, nada que limpiar.")
            return@doLast
        }
        val cutoffMillis = System.currentTimeMillis() - retentionDays * 24 * 60 * 60 * 1000
        val staleFiles = dir.walkTopDown()
            .filter { it.isFile && it.extension in setOf("apk", "aab") }
            .filter { it.lastModified() < cutoffMillis }
            .toList()
        staleFiles.forEach { file ->
            println("Borrando build antiguo: ${file.relativeTo(dir)}")
            file.delete()
        }
        println("${staleFiles.size} archivo(s) borrado(s) (retencion: $retentionDays dias)")
    }
}

// Task personalizada (fines de aprendizaje / demo DevOps): versionado automatico
// a partir de git. versionCode = numero de commits (siempre creciente, estable
// entre maquinas); versionName = ultimo tag si existe, o el SHA corto si no hay
// tags todavia. Solo reporta/escribe el resultado: no reescribe defaultConfig,
// porque eso necesitaria resolverse en tiempo de configuracion, no de ejecucion.
tasks.register("generateVersionInfo") {
    group = "versioning"
    description = "Calcula versionCode/versionName desde git y los escribe en version.properties"
    val versionFile = rootProject.layout.projectDirectory.file("version.properties")
    val commitCount = providers.exec {
        workingDir = rootDir
        commandLine("git", "rev-list", "--count", "HEAD")
    }.standardOutput.asText
    val describe = providers.exec {
        workingDir = rootDir
        commandLine("git", "describe", "--tags", "--always", "--dirty")
        isIgnoreExitValue = true
    }.standardOutput.asText
    doLast {
        val versionCode = commitCount.get().trim()
        val versionName = describe.get().trim()
        val content = "versionCode=$versionCode\nversionName=$versionName\n"
        versionFile.asFile.writeText(content)
        println("versionCode=$versionCode")
        println("versionName=$versionName")
    }
}

ksp {
    // Esquemas de Room versionados en el repo (necesario para migraciones y tests).
    arg("room.schemaLocation", "$projectDir/schemas")
}

protobuf {
    protoc {
        artifact = libs.protobuf.protoc.get().toString()
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                register("java") { option("lite") }
                register("kotlin") { option("lite") }
            }
        }
    }
}

secrets {
    // Real (gitignored). Cae a placeholders si no existe, asi el proyecto
    // compila en cualquier maquina sin la key real.
    propertiesFileName = "secrets.properties"
    defaultPropertiesFileName = "local.defaults.properties"
}

dependencies {

    // ---------------------------- Arquitectura base ---------------------------
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // -------------------------------- Compose ---------------------------------
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.windowsizeclass)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // ------------------------ Inyeccion de dependencias -----------------------
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.javax.inject)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    // ------------------------------ WorkManager -------------------------------
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)

    // ------------------------ Persistencia y serializacion --------------------
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.protobuf.javalite)
    implementation(libs.protobuf.kotlin.lite)

    // ----------------------------- Red / asincronia ---------------------------
    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.converter.kotlinx.serialization)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.collections.immutable)

    // ------------------------------ Diagnostico -------------------------------
    debugImplementation(libs.chucker)
    releaseImplementation(libs.chucker.no.op)
    debugImplementation(libs.leakcanary.android)

    // ------------------------- Macrobenchmark / Baseline Profile -------------
    // NetworkModule (main) referencia ChuckerInterceptor; initWith("release") NO
    // copia configuraciones de dependencias (solo propiedades del BuildType), asi
    // que "benchmark" necesita su propio wiring del artefacto no-op para compilar.
    "benchmarkImplementation"(libs.chucker.no.op)
    baselineProfile(project(":benchmark"))

    // Compila siempre; sin google-services.json queda inerte (ver CRASHLYTICS_CONFIGURED).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)

    // ---------------- MediaPipe LLM Inference (Gemma 3 1B) --------------------
    implementation(libs.mediapipe.tasks.genai)

    // ------------------------ Baseline Profiles (lado app) --------------------
    implementation(libs.androidx.profileinstaller)

    // ------------------------------ Detekt engine -----------------------------
    detektPlugins(libs.detekt.rules.ktlint.wrapper)
    detektPlugins(libs.compose.rules.detekt)

    // -------------------------------- Testing ---------------------------------
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.okhttp.mockwebserver)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(libs.mockk.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
