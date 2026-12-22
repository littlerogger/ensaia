import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.stemlab"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.stemlab"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "0.5.8"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    // The release key comes from local.properties (not in git). Every published APK must use the same key,
    // or phones cannot update and would have to uninstall (losing their songs).
    val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
    val keystore = local.getProperty("ensaia.keystore")
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = local.getProperty("ensaia.keystore.password")
            keyAlias = local.getProperty("ensaia.key.alias")
            keyPassword = local.getProperty("ensaia.key.password")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    androidResources { noCompress += "onnx" }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all { it.maxHeapSize = "1g"; it.testLogging { events("passed", "failed", "skipped") } }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.4")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    // Tests run on the computer, so they need the computer's ONNX Runtime and the real org.json.
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.22.0")
    testImplementation("org.json:json:20240303")
}
