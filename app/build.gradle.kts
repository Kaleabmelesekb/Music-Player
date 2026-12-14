plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.sonara.player"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.sonara.player"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    // A release build is signed with the project's own key when CI provides one (SONARA_KEYSTORE and friends),
    // and with the debug key otherwise so it still installs.
    signingConfigs {
        create("release") {
            val path = System.getenv("SONARA_KEYSTORE")
            if (path != null && file(path).exists()) {
                storeFile = file(path)
                storePassword = System.getenv("SONARA_KEY_PASS")
                keyAlias = "sonara"
                keyPassword = System.getenv("SONARA_KEY_PASS")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val own = signingConfigs.getByName("release")
            signingConfig = if (own.storeFile != null) own else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources.excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST", "META-INF/versions/**")
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Installs the precompiled hot paths that Compose and the other libraries ship, so the app starts and scrolls faster.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // An old Fragment pulled in by the Cast libraries breaks the activity-result pickers in a release build.
    implementation("androidx.fragment:fragment:1.8.5")
    implementation("androidx.media3:media3-exoplayer:1.7.1")
    implementation("androidx.media3:media3-session:1.7.1")
    implementation("androidx.media3:media3-common:1.7.1")
    implementation("androidx.media3:media3-ui:1.7.1")
    // Cutting a clip out of a video.
    implementation("androidx.media3:media3-transformer:1.7.1")
    // Streams from a link (HLS and DASH are the common ones).
    implementation("androidx.media3:media3-exoplayer-hls:1.7.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.7.1")
    implementation("androidx.media3:media3-exoplayer-midi:1.7.1")
    // The VLC engine, for the files the built-in player has no reader for (LGPL).
    implementation("org.videolan.android:libvlc-all:3.6.5")
    // FFmpeg software decoders: audio the phone lacks (AC3, E-AC3, DTS, TrueHD...) and video (H.264, HEVC incl. 10-bit,
    // VP8, VP9, AV1) for files the phone's own decoder cannot handle.
    implementation("io.github.anilbeesetti:nextlib-media3ext:1.7.1-0.9.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
    // Writes tags (title, artist, album, genre...) into the audio files.
    implementation("net.jthink:jaudiotagger:3.0.1")

    // Network sources: Windows shares, FTP, SFTP, WebDAV and media servers.
    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10")
    implementation("commons-net:commons-net:3.11.1")
    implementation("com.github.mwiede:jsch:0.2.21")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.12.0")

    // Casting to a Chromecast or a TV: the phone serves the file over Wi-Fi.
    implementation("com.google.android.gms:play-services-cast-framework:21.5.0")
    implementation("org.nanohttpd:nanohttpd:2.3.1")

    testImplementation("junit:junit:4.13.2")
    // The Android SDK ships only stubs for org.json, so unit tests bring the real one.
    testImplementation("org.json:json:20240303")
}
