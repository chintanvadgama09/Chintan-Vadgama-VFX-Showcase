import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// OneDrive locks files while it syncs them, which breaks Gradle. Build output goes to the user folder instead.
if (rootDir.path.contains("OneDrive")) layout.buildDirectory.set(File(System.getProperty("user.home"), ".startrack-build/app"))

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "cvapps.startrack"
    compileSdk = 36
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "cvapps.startrack"
        minSdk = 26
        targetSdk = 36
        // Both go up with every version. The name is in the settings, in the APK's file name, and is what the app compares with the releases on GitHub.
        versionCode = 10
        versionName = "2.1.0"
        androidResources.localeFilters += listOf("en")
    }

    signingConfigs {
        create("release") {
            if (keystoreProps.isNotEmpty()) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            // Phones only. The x86 copies of the text reader are for the emulator and would double the download.
            // -Pemulator adds x86_64, to try the shrunk build on an emulator.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") + if (project.hasProperty("emulator")) listOf("x86_64") else emptyList() }
        }
        debug { ndk { abiFilters += listOf("x86_64", "arm64-v8a") } }
    }
    // The shrunk emulator build also gets the test screens of the debug build, because shrinking is what broke things before.
    if (project.hasProperty("emulator")) sourceSets.getByName("release") { kotlin.directories.add("src/debug/java"); manifest.srcFile("src/debug/AndroidManifest.xml") }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
    androidResources { noCompress += "tsv" }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    packaging {
        resources.excludes += listOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/*.version", "kotlin/**", "**/*.proto", "DebugProbesKt.bin")
    }
}

dependencies {
    // Compose without Material: every component is drawn by the app's own design system.
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    // Camera, and Google's on-device readers. Both models are inside the APK: scanning works offline and is free.
    implementation("androidx.camera:camera-camera2:1.5.1")
    implementation("androidx.camera:camera-lifecycle:1.5.1")
    implementation("androidx.camera:camera-view:1.5.1")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    // Google sign-in and live sync, on Firebase's free plan. The app never touches them until you sign in.
    implementation(platform("com.google.firebase:firebase-bom:34.6.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")

    // Android's own store for what watches and health apps measure. Reading it is free, stays on the phone, and only happens once you connect it.
    implementation("androidx.health.connect:connect-client:1.1.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
