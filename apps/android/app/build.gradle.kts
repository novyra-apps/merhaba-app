import java.util.Properties

plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "com.liqa.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.marhaba.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 59
        versionName = "0.9.18"

        // Real value comes from a Google Cloud OAuth 2.0 web client ID.
        // Until then the sign-in button reports a config error instead of crashing.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"178428755630-qb6iqbg5bfl44e4ac0b3g92h8nej0ipj.apps.googleusercontent.com\"")
        // Merhaba server base URL (https://...). Empty until a backend exists: the app then keeps the old flow.
        buildConfigField("String", "MERHABA_API_URL", "\"https://merhaba-server.onrender.com\"")
        // Firebase (project merhaba-568d8, free Spark plan). The API key lives in app/firebase.properties (gitignored) or FIREBASE_API_KEY.
        // Without it push stays off and the app works as before. App and project ids are not secret.
        val fbProps = Properties().also { p -> file("firebase.properties").takeIf { it.exists() }?.inputStream()?.use { p.load(it) } }
        val fbKey = System.getenv("FIREBASE_API_KEY") ?: fbProps.getProperty("FIREBASE_API_KEY") ?: ""
        buildConfigField("String", "FIREBASE_API_KEY", "\"$fbKey\"")
        buildConfigField("String", "FIREBASE_APP_ID", "\"1:178428755630:android:2fbf8843a01940f07cf73f\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"merhaba-568d8\"")
        buildConfigField("String", "FIREBASE_SENDER_ID", "\"178428755630\"")
        buildConfigField("String", "DEFAULT_SIGNALING_URL", "\"wss://merhaba-server.onrender.com/ws\"")
        // Screenshots are blocked inside a call in every shipping build. The qa build turns that off
        // so testers can send a screenshot of what they saw; it is not BuildConfig.DEBUG, because the
        // debug build carries a different signing key and Google sign-in refuses it.
        buildConfigField("boolean", "ALLOW_SCREENSHOTS", "false")
    }

    // Compress the native libs inside the APK. ML Kit's translate engine adds a 16 MB .so and
    // WebRTC another 11 MB; stored uncompressed they push the APK past the 25 MB the delivery
    // route accepts. They are extracted at install, so the download is smaller and the app on
    // the device ends up the same size.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    // Stable signing key. Never committed: point LIQA_KS at the PKCS12 file and
    // LIQA_KS_PASS_FILE at a file holding its password (see SIGNING.md).
    // Without them the build falls back to Android's auto-generated debug key.
    val liqaKs = System.getenv("LIQA_KS")
    val liqaKsPassFile = System.getenv("LIQA_KS_PASS_FILE")
    if (liqaKs != null && liqaKsPassFile != null) {
        signingConfigs {
            create("liqa") {
                storeFile = file(liqaKs)
                storeType = "PKCS12"
                storePassword = File(liqaKsPassFile).readText().trim()
                keyAlias = "liqa"
                keyPassword = File(liqaKsPassFile).readText().trim()
            }
        }
    }
    buildTypes {
        getByName("debug") { manifestPlaceholders["cleartext"] = "true" }
        if (liqaKs != null && liqaKsPassFile != null) {
            debug { signingConfig = signingConfigs.getByName("liqa") }
        }
        // Side-by-side test build: separate package so it installs next to an
        // older Liqa signed with a different key. Needs its own Android OAuth
        // client (package com.liqa.app.pilot + same SHA-1) for Google sign-in.
        create("pilot") {
            initWith(getByName("debug"))
            manifestPlaceholders["cleartext"] = "true"
            applicationIdSuffix = ".pilot"
            versionNameSuffix = "-pilot"
            matchingFallbacks += listOf("debug")
            if (liqaKs != null && liqaKsPassFile != null) {
                signingConfig = signingConfigs.getByName("liqa")
            }
        }
        // Test build: the release code and the release key, with screenshots allowed.
        create("qa") {
            initWith(getByName("release"))
            manifestPlaceholders["cleartext"] = "false"
            versionNameSuffix = "-qa"
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "ALLOW_SCREENSHOTS", "true")
            if (liqaKs != null && liqaKsPassFile != null) {
                signingConfig = signingConfigs.getByName("liqa")
            }
        }
        release {
            manifestPlaceholders["cleartext"] = "false"
            isMinifyEnabled = false
            isShrinkResources = false
            // A release APK is only signed when LIQA_KS and LIQA_KS_PASS_FILE are set; without
            // them the build falls back to unsigned rather than to the debug key.
            if (liqaKs != null && liqaKsPassFile != null) {
                signingConfig = signingConfigs.getByName("liqa")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE", "META-INF/LICENSE.txt",
                "META-INF/license.txt", "META-INF/NOTICE", "META-INF/NOTICE.txt", "META-INF/notice.txt",
                "META-INF/ASL2.0", "META-INF/*.kotlin_module")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.02.02"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.work:work-runtime:2.9.0")

    implementation("io.getstream:stream-webrtc-android:1.3.10")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Translation runs on the phone: no server, no cost, and the message text never leaves it.
    implementation("com.google.mlkit:translate:17.0.3")
    // Which language a Latin-script message is in (Turkish or English). Ships inside the app, no download.
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    // Google sign-in goes through Credential Manager: GoogleSignIn/AuthorizationClient is the legacy
    // path and is what the phone died on (SDK 37, GMS 26.49).
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20231013")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation(platform("androidx.compose:compose-bom:2024.02.02"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    implementation("com.google.firebase:firebase-messaging:23.4.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
