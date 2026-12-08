import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release key lives outside git (android/keystore.properties + android/keystore/).
// Without it, release builds are left unsigned and debug builds still work.
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val hasReleaseKey = keystoreProperties.getProperty("storeFile") != null

android {
    namespace = "com.amantran.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.amantran.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "0.12.0"
    }

    signingConfigs {
        if (hasReleaseKey) {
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
            isMinifyEnabled = false
            // Phones use ARM chips; leaving out the emulator (x86) copies of the translator saves ~35 MB.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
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
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // Compress the translator's native code inside the APK so the download is smaller.
        jniLibs.useLegacyPackaging = true
    }

    // The name-spelling model is read whole into memory; storing it uncompressed makes that quick.
    androidResources {
        noCompress += "onnx"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.googlecode.libphonenumber:libphonenumber:9.0.44")
    // Free on-phone translation of messages (languages download once). Not used for names.
    implementation("com.google.mlkit:translate:17.0.3")
    // Runs IndicXlit, which spells guests' names in Gujarati and Hindi (MIT; see tools/indicxlit).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    // The same runtime for the computer, so unit tests run the real model.
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
}

// Unit tests run on the computer: use the desktop runtime there, not the phone one (same classes).
configurations.matching { it.name.endsWith("UnitTestRuntimeClasspath") }.configureEach {
    exclude(group = "com.microsoft.onnxruntime", module = "onnxruntime-android")
}
