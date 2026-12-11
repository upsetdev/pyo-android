import java.util.Properties

// AGP 9 compiles Kotlin itself, so there's no separate Kotlin Android plugin.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// The Play upload key. keystore.properties and the key file stay out of git.
val uploadKey = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use { load(it) } }
}

android {
    namespace = "dev.pyo.app"
    // Compose BOM 2026.11.01 needs Android API 37.1.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    // Reads the symbols out of the native libraries AndroidX brings. Pinned,
    // and one of the versions GitHub's runners carry.
    ndkVersion = "27.3.13750724"

    defaultConfig {
        // The Play Store id (decided 2026-12-05). It can't change after the first upload.
        applicationId = "dev.pyo.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 3
        versionName = "0.1.0"
    }

    signingConfigs {
        if (uploadKey != null) {
            create("upload") {
                storeFile = rootProject.file(uploadKey.getProperty("storeFile"))
                storePassword = uploadKey.getProperty("storePassword")
                keyAlias = uploadKey.getProperty("keyAlias")
                keyPassword = uploadKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the upload key when keystore.properties is there.
            // Without it, with the debug key: a testing build that installs
            // over a debug build.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
            // Puts the native libraries' symbol tables in the bundle, so Play
            // can name the functions in a native crash.
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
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
}

// Play rejects a bundle signed with the debug key, so don't build one.
val hasUploadKey = uploadKey != null
tasks.matching { it.name == "bundleRelease" }.configureEach {
    doFirst {
        check(hasUploadKey) { "bundleRelease needs the upload key. Add keystore.properties (see README, Release)." }
    }
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.browser)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.work.runtime)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
