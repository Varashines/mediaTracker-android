import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.paparazzi)
}

/**
 * The version, in one place.
 *
 * `versionName` is the thing a person reads and `versionCode` is the thing Android compares, and
 * the only safe relationship between them is one derived from the other. It was a hand-written
 * `1` while `versionName` said `1.0.0`, which means every build you sideloaded was "version 1" —
 * indistinguishable on the device, and an upload Play would reject once a second release existed.
 *
 * Scheme: major * 10000 + minor * 100 + patch, so 1.0.0 → 10000, 1.0.1 → 10001, 1.2.0 → 10200.
 * It must only ever increase; a downgrade is not installable over the previous build.
 */
val appVersionName = "1.3.14"
val appVersionCode = run {
    val parts = appVersionName.split(".").map { it.toIntOrNull() ?: 0 }
    require(parts.size >= 3) { "versionName must be major.minor.patch, was $appVersionName" }
    parts[0] * 10_000 + parts[1] * 100 + parts[2]
}

android {
    namespace = "com.vara.mediatracker"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.vara.mediatracker"
        minSdk = 26
        targetSdk = 36

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        versionName = appVersionName
        versionCode = appVersionCode
    }

    signingConfigs {
        create("release") {
            val propsFile = rootProject.file("keystore.properties")
            if (propsFile.exists()) {
                val props = Properties()
                propsFile.inputStream().use { stream -> props.load(stream) }
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        debug {
            // A separate id keeps a debug install (and any connected test, which
            // uninstalls on teardown) away from the real library and credentials.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

baselineProfile {
    // Keep the generated profile in the source set, so it is reviewable in a diff and survives a
    // clean build instead of being regenerated from nothing.
    saveInSrc = true
}

ksp {
    // Exported Room schemas are committed so schema changes are reviewable in diffs
    // and can be turned into explicit Migration objects instead of wiping data.
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

kotlin {
    compilerOptions {
        allWarningsAsErrors = true
        // Material 3 Expressive components (LoadingIndicator, ToggleButton, SplitButton,
        // MotionScheme) are gated behind this opt-in; enabling it module-wide keeps the
        // call sites free of repeated @OptIn annotations.
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"        )
    }
}

configurations.all {
    resolutionStrategy {
        // Coil 3.6.x asks for kotlin-stdlib 2.4.x, and this project's compiler is 2.2.x, which reads
        // metadata up to 2.3. The stdlib is the thing that has to agree with the compiler, so it is
        // pinned to the Kotlin version actually in use rather than whatever a dependency prefers.
        force("org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // Installs the baseline profile in the APK. Required below API 31, where nothing else will.
    implementation(libs.androidx.profileinstaller)

    // Cold start: shows the launcher icon instead of a blank window while Compose boots.
    implementation(libs.androidx.core.splashscreen)

    // Room Database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Glance widgets
    implementation(libs.androidx.glance.appwidget)
    debugImplementation(libs.androidx.glance.preview)

    // Coil Images
    implementation(libs.coil.compose)
    // Coil 3 keeps the network layer out of the core artifact; without this nothing loads.
    implementation(libs.coil.network.okhttp)

    // Networking
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.ui.tooling)

    // Local JVM unit tests (fast, no device required)
    testImplementation(libs.junit)
    testImplementation(libs.paparazzi)
    testImplementation(libs.kotlinx.coroutines.test)

    // Instrumented tests (Room in-memory DB). Kept compiled, but never run locally:
    // the app destroys its data directory on uninstall and the release APK uses a
    // different signing key. See README "Testing" before invoking any connected task.
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
