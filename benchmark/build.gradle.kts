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
        // Este proyecto no tiene farm de dispositivos fisicos: todo macrobenchmark
        // corre en emulador. Sin esto, androidx.benchmark falla duro con
        // "ERRORS (not suppressed): EMULATOR" en cada corrida.
        testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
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
