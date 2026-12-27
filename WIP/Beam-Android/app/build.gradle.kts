import java.util.Properties

plugins {
    id("com.android.application")
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

/** Copies Beam's page into the app from EXP/Beam.
    Only the files on this list: the private folder with the relay login can never end up in the app. */
abstract class SyncWeb : DefaultTask() {
    @get:Internal abstract val beam: DirectoryProperty
    @get:Input abstract val names: ListProperty<String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.RELATIVE) abstract val pages: ConfigurableFileCollection
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val own: DirectoryProperty
    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction
    fun run() {
        val to = out.get().asFile
        names.get().forEach { n -> beam.get().file(n).asFile.copyTo(to.resolve("web/$n"), overwrite = true) }
        own.get().asFile.let { o -> o.walk().filter { it.isFile }.forEach { it.copyTo(to.resolve("web/_app/" + it.relativeTo(o).invariantSeparatorsPath), overwrite = true) } }
        val page = to.resolve("web/index.html")
        var s = page.readText().replace("\r\n", "\n")
        s = s.lines().filterNot { "fonts.googleapis.com" in it || "fonts.gstatic.com" in it }.joinToString("\n") // the font comes with the app
        s = Regex("(\\.(?:css|js))\\?v=\\d+").replace(s, "$1")
        val css = "<link rel=\"stylesheet\" href=\"style.css\">"
        val js = "<script src=\"app.js\"></script>"
        check(css in s && js in s) { "index.html changed: update SyncWeb" }
        s = s.replace(css, "$css\n  <link rel=\"stylesheet\" href=\"_app/fonts.css\">\n  <link rel=\"stylesheet\" href=\"_app/native.css\">")
        s = s.replace(js, "<script src=\"_app/info.js\"></script>\n<script src=\"_app/phone.js\"></script>\n<script src=\"_app/native.js\"></script>\n$js")
        page.writeText(s)
    }
}

val webFiles = listOf(
    "index.html", "style.css", "social.js", "msgs.js", "gif.js", "timer.js", "link.js", "voice.js", "sound.js", "party.js", "snap.js", "zoom.js", "levels.js", "screens.js", "app.js", "worklets/beam-audio.js",
    "vendor/peerjs.min.js", "vendor/qrcode.js", "vendor/noise/LICENSE", "vendor/noise/gtcrn.js", "vendor/noise/gtcrn.wasm",
    "vendor/noise/rnnoise.js", "vendor/noise/rnnoise.wasm", "vendor/noise/rnnoise_simd.wasm"
)
val syncWeb = tasks.register<SyncWeb>("syncWeb") {
    val src = rootProject.layout.projectDirectory.dir("../../EXP/Beam")
    beam.set(src)
    names.set(webFiles)
    pages.from(webFiles.map { src.file(it) })
    own.set(layout.projectDirectory.dir("webapp"))
}
androidComponents {
    onVariants { v -> v.sources.assets?.addGeneratedSourceDirectory(syncWeb) { it.out } }
}

android {
    namespace = "cvapps.beam"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "cvapps.beam"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "1.5"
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
        debug {
            ndk { abiFilters += listOf("x86_64", "arm64-v8a") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isNotEmpty()) signingConfig = signingConfigs.getByName("release")
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
        // The release build, for the emulator
        create("check") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            ndk { abiFilters.clear(); abiFilters += "x86_64" }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { buildConfig = true }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    androidResources {
        noCompress += "wasm"
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!*~" // the usual list also drops folders like _app
    }
    packaging {
        jniLibs.useLegacyPackaging = true // a much smaller file to send around
        resources.excludes += listOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/*.version", "kotlin/**", "**/*.proto", "DebugProbesKt.bin")
    }
}

dependencies {
    implementation("androidx.activity:activity-ktx:1.12.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.webkit:webkit:1.14.0")
    // Google's WebRTC, built by the webrtc-sdk project
    implementation("io.github.webrtc-sdk:android:150.7871.10")
}
