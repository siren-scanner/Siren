import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    // The vector map's engine is an optional download (VectorLib), except in the F-Droid build,
    // which sets siren.bundleVectorMap=true: F-Droid doesn't allow apps to download code.
    // siren.emulator=true: a test build for the (Intel) Android emulator, engine included.
    val emulatorBuild = providers.gradleProperty("siren.emulator").orNull == "true"
    val bundleVectorMap = emulatorBuild || providers.gradleProperty("siren.bundleVectorMap").orNull == "true"
    ndkVersion = "28.0.13004108"
    externalNativeBuild { ndkBuild { path = file("src/main/jni/Android.mk") } }
    packaging { jniLibs { if (!bundleVectorMap) excludes += "**/libmaplibre.so" else useLegacyPackaging = true } }
    namespace = "app.sirenscout"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.sirenscout"
        minSdk = 26
        // The vector map's native code: only the chips Android phones use, to keep the app small.
        // ndk-build for the built-in RTL-SDR driver (libusb + librtlsdr, app/src/main/jni).
        externalNativeBuild { ndkBuild { arguments += listOf("-j8") } }
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") + (if (emulatorBuild) listOf("x86_64") else emptyList()) }
        targetSdk = 35
        versionCode = 133
        versionName = "1.1.31"
    }

    // Private settings for the maintainer's own builds, kept out of the shared code: the self-update
    // server for Siren / Siren Test lives in local.properties (siren.updateUrl, siren.updateFallbackUrl).
    val local = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }
    /** A local.properties URL as a BuildConfig string, with [suffix] added; "" when not set. */
    fun localUrl(key: String, suffix: String = "") =
        "\"" + (local.getProperty(key)?.trim()?.trimEnd('/')?.takeIf { it.isNotEmpty() }?.let { it + suffix } ?: "") + "\""
    // Where people send suggestions and find the code (gradle.properties: siren.repoUrl).
    val repoUrl = (project.findProperty("siren.repoUrl") as String?).orEmpty()
    val author = (project.findProperty("siren.author") as String?).orEmpty()

    // The release key lives outside the project (~/.android) so it never gets shared with the code.
    val keystoreProps = File(System.getProperty("user.home"), ".android/sirenscout-keystore.properties")
    signingConfigs {
        if (keystoreProps.exists()) {
            create("release") {
                val p = Properties().apply { keystoreProps.inputStream().use(::load) }
                storeFile = File(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Debug builds install alongside as their own app, and can show made-up demo data (DemoMode).
        debug {
            applicationIdSuffix = ".demo"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // Four apps that install side by side, each with its own data and car-display port:
    //  - "Siren" (stable) and "Siren Test" (new features first) update themselves from the
    //    maintainer's own server and use Google Play services and on-device AI;
    //  - "foss" is the open-source edition built by F-Droid: no Google libraries, no self-updates;
    //  - "gemini" is a public prototype on GitHub: the open-source edition's settings plus the
    //    maintainer's Google extras (on-device Gemini Nano AI, location prompt). Not for F-Droid.
    flavorDimensions += "channel"
    defaultConfig {
        // Only the public (foss) edition links to the project page for suggestions; the
        // maintainer's own builds have no feedback buttons.
        buildConfigField("String", "REPO_URL", "\"\"")
        buildConfigField("String", "AUTHOR", "\"$author\"")
        // The open-source edition only talks to open services (no hexdb.io lookups).
        buildConfigField("boolean", "PUBLIC_EDITION", "false")
        buildConfigField("boolean", "VECTOR_BUNDLED", bundleVectorMap.toString())
        // GitHub releases this edition updates from: "" = the main (Latest) releases, else tags ending "-<channel>".
        buildConfigField("String", "RELEASE_CHANNEL", "\"\"")
    }
    productFlavors {
        create("stable") {
            dimension = "channel"
            resValue("string", "app_name", "Siren")
            buildConfigField("String", "UPDATE_URL", localUrl("siren.updateUrl"))
            buildConfigField("String", "UPDATE_FALLBACK_URL", localUrl("siren.updateFallbackUrl"))
            buildConfigField("int", "CAR_PORT", "8080")
            buildConfigField("boolean", "TEST_BUILD", "false")
        }
        create("beta") {
            dimension = "channel"
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-test"
            resValue("string", "app_name", "Siren Test")
            buildConfigField("String", "UPDATE_URL", localUrl("siren.updateUrl", "/beta"))
            buildConfigField("String", "UPDATE_FALLBACK_URL", localUrl("siren.updateFallbackUrl", "/beta"))
            buildConfigField("int", "CAR_PORT", "8081")
            buildConfigField("boolean", "TEST_BUILD", "true")
        }
        create("gemini") {
            dimension = "channel"
            applicationIdSuffix = ".gemini"
            resValue("string", "app_name", "Siren Gemini")
            buildConfigField("String", "UPDATE_URL", "\"\"")
            buildConfigField("String", "UPDATE_FALLBACK_URL", "\"\"")
            buildConfigField("String", "REPO_URL", "\"$repoUrl\"")
            buildConfigField("boolean", "PUBLIC_EDITION", "true")
            buildConfigField("String", "RELEASE_CHANNEL", "\"gemini\"")
            buildConfigField("int", "CAR_PORT", "8083")
            buildConfigField("boolean", "TEST_BUILD", "false")
        }
        create("foss") {
            dimension = "channel"
            applicationIdSuffix = ".foss"
            resValue("string", "app_name", "Siren")
            buildConfigField("String", "UPDATE_URL", "\"\"")
            buildConfigField("String", "UPDATE_FALLBACK_URL", "\"\"")
            buildConfigField("String", "REPO_URL", "\"$repoUrl\"")
            buildConfigField("boolean", "PUBLIC_EDITION", "true")
            buildConfigField("int", "CAR_PORT", "8082")
            buildConfigField("boolean", "TEST_BUILD", "false")
        }
    }
    sourceSets {
        // Google Play services and ML Kit code, shared by the two self-updating apps.
        getByName("stable").java.srcDir("src/google/java")
        getByName("beta").java.srcDir("src/google/java")
        getByName("gemini").java.srcDir("src/google/java") // public, but none of the private res/assets below
        // The maintainer's own network settings (update server address), if present; not shared.
        getByName("stable").res.srcDir(rootProject.file("private/res"))
        getByName("beta").res.srcDir(rootProject.file("private/res"))
        // Their release notes, which describe the maintainer's own setup. The open-source edition
        // has its own (src/foss/assets).
        getByName("stable").assets.srcDir(rootProject.file("private/assets"))
        getByName("beta").assets.srcDir(rootProject.file("private/assets"))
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

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    // The vector map (BSD-2-Clause, no Google services), drawing OpenFreeMap's OpenStreetMap tiles.
    implementation("org.maplibre.gl:android-sdk:13.8.0")
    // QR codes for joining a search (Apache-2.0, pure Java, no Google services).
    implementation("com.google.zxing:core:3.5.3")
    // Google libraries: only in Siren and Siren Test, never in the open-source (foss) edition.
    "stableImplementation"("com.google.android.gms:play-services-location:21.3.0")
    "betaImplementation"("com.google.android.gms:play-services-location:21.3.0")
    "geminiImplementation"("com.google.android.gms:play-services-location:21.3.0")
    // On-device Gemini Nano (still a beta library).
    "stableImplementation"("com.google.mlkit:genai-prompt:1.0.0-beta4")
    "betaImplementation"("com.google.mlkit:genai-prompt:1.0.0-beta4")
    "geminiImplementation"("com.google.mlkit:genai-prompt:1.0.0-beta4")
    // Play services pulls in an old Fragment that mishandles activity results; pin a fixed one.
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    testImplementation("junit:junit:4.13.2")
    // Real org.json for unit tests (the Android stub just throws).
    testImplementation("org.json:json:20240303")
}
