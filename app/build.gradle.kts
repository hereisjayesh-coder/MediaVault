import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

// Release signing: reads a local, gitignored keystore.properties (see
// keystore.properties.example for the shape) so the real keystore path/passwords/alias never
// touch source control. Absent on a fresh checkout or a CI runner without secrets provisioned —
// `assembleRelease` still succeeds in that case, just unsigned, exactly as it always has.
// Existing local signing files can also be used from a separate checkout.
// These optional properties are paths only; passwords stay in the local properties file.
val keystorePropertiesFile = rootProject.file(
    providers.gradleProperty("mediavaultSigningConfig").orElse("keystore.properties").get()
)
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.mediavault.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.mediavault.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "0.2.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Every download's extraction (yt-dlp/Instaloader) runs through Chaquopy's embedded
        // Python runtime in :core:extractor-ytdlp, which only ships native libs for arm64-v8a
        // and x86_64 (see that module's own ndk.abiFilters and its comment for why). Without
        // this matching restriction here, the merged APK still carries FFmpegKit's armeabi-v7a/
        // x86 libs (FFmpegKit alone doesn't need 64-bit), so the app would install and *appear*
        // fine on a 32-bit-only device — then hard-crash the instant Python is invoked, i.e. the
        // very first "Analyze Link" tap. Filtering here too makes an unsupported-ABI device
        // ineligible to install at all (a clean, honest failure at the Play Store/package-manager
        // level) instead of a silent one at first use, and drops ~107 MB of native libraries that
        // could never actually run on this app's own supported devices.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = providers.gradleProperty("mediavaultSigningStore").orNull
                    ?.let { rootProject.file(it) }
                    ?: keystorePropertiesFile.parentFile.resolve(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Side-by-side feature testing: never replace the user's signed release or data.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-audio-test"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // Chaquopy's Python runtime must not be compressed inside the APK.
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(project(":core:database"))
    implementation(project(":core:extractor-ytdlp"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)
    implementation(libs.androidx.media3.datasource)

    implementation(libs.ffmpeg.kit)

    // Local, offline QR-code encoding only (Support the Project's UPI QR code) — no scanning,
    // no camera permission, no network calls. Pure-JVM artifact, no transitive Android deps.
    implementation(libs.zxing.core)

    // App Lock: BiometricPrompt requires a FragmentActivity; EncryptedSharedPreferences is the
    // Keystore-backed store for the PIN verifier (never a plain DataStore/SharedPreferences key).
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.process)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
