import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

// Release signing: keystore.properties (not in git) with storeFile, storePassword, keyAlias, keyPassword.
val signing = Properties().apply { rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "top.maxims.couchdrums"
    // Google Play wants 36. The ARM server's aapt2 reads only 34: build there with -Psdk=34.
    val sdk = (findProperty("sdk") as String? ?: "36").toInt()
    compileSdk = sdk
    buildToolsVersion = "36.1.0"
    defaultConfig {
        applicationId = "top.maxims.couchdrums"
        minSdk = 28
        targetSdk = sdk
        versionCode = 1
        versionName = "0.1"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    if (signing.isNotEmpty()) signingConfigs.create("release") {
        storeFile = file(signing.getProperty("storeFile")); storePassword = signing.getProperty("storePassword")
        keyAlias = signing.getProperty("keyAlias"); keyPassword = signing.getProperty("keyPassword")
    }
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        signingConfig = signingConfigs.findByName("release")
    }
    buildFeatures.compose = true
    androidResources.noCompress += listOf("task", "ogg")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions.jvmTarget = "17"
    testOptions.unitTests { isIncludeAndroidResources = true; all { it.testLogging.showStandardStreams = true; it.maxHeapSize = "2g" } }
    lint { checkReleaseBuilds = false; checkOnly += listOf("NewApi", "InlinedApi", "MissingPermission", "UnsafeOptInUsageError"); abortOnError = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.13.1")
    for (x in listOf("camera2", "lifecycle", "view")) implementation("androidx.camera:camera-$x:1.4.2")
    // only the body tracker on the processor: no language models, no graphics delegate, no statistics
    implementation("com.google.mediapipe:tasks-vision:1.5.0") {
        exclude("com.google.ai.edge.litertlm"); exclude("com.google.ai.edge.litert", "litert-gpu"); exclude("com.google.android.datatransport")
        exclude("com.google.ai.edge.litert", "litert-api"); exclude("com.google.android.play")
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
