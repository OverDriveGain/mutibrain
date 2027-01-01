import java.text.SimpleDateFormat
import java.util.Date
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: keystore + passwords live OUTSIDE git (keystore.properties
// next to this file, written by the build host from the vault). Without it the
// release build still assembles, just unsigned.
val signing = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.manarz.myagent"
    compileSdk = 36

    defaultConfig {
        // Same identity as the iOS app (bundle id com.manarz.myagent).
        applicationId = "com.manarz.myagent"
        minSdk = 29          // MediaProjection foreground-service + AudioPlaybackCapture era
        targetSdk = 36
        versionCode = 10
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // stamped at build time, shown in the home header (iOS MyMuBuildDate)
        buildConfigField("String", "BUILD_DATE",
            "\"" + SimpleDateFormat("MM-dd HH:mm").format(Date()) + "\"")
    }

    signingConfigs {
        if (signing.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        // the debug app installs NEXT TO the release one (own id + test hooks)
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "MyAgent dev"
        }
        release {
            manifestPlaceholders["appLabel"] = "MyAgent"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.webkit:webkit:1.13.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Music: the native player (iOS SubsonicPlayer/AVPlayer) — lock screen,
    // background and Bluetooth controls come with the MediaSession.
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-session:1.6.1")
    // Album / artist covers in the Music tab (iOS AsyncImage).
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Push (FCM). Inert without app/google-services.json (see bottom).
    implementation("com.google.firebase:firebase-messaging:24.1.1")
    // QR login (scan) — CameraX + ML Kit's bundled barcode model (no Play
    // services needed), same stack as the MyMu Android app. ZXing for the
    // vendored MyMu QR-access sheet (encode).
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("androidx.camera:camera-mlkit-vision:1.4.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}
