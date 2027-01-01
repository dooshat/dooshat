plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.gms.google-services")
}

android {
    buildFeatures {
        buildConfig = true
    }
    namespace = "com.dooshat.social"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dooshat.social"
        minSdk = 23
        targetSdk = 35
        versionCode = 253
        versionName = "1.2.43"
        val meteredKey = System.getenv("METERED_TURN_API_KEY") ?: ""
        buildConfigField("String", "METERED_TURN_API_KEY", "\"$meteredKey\"")
    }

    signingConfigs {
        create("release") {
            val storeFilePath = System.getenv("DOOSHAT_KEYSTORE_FILE")
            if (!storeFilePath.isNullOrBlank()) {
                storeFile = file(storeFilePath)
            }
            storePassword = System.getenv("DOOSHAT_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("DOOSHAT_KEY_ALIAS")
            keyPassword = System.getenv("DOOSHAT_KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.media3:media3-transformer:1.9.0")
    implementation("androidx.media3:media3-exoplayer:1.9.0")
    implementation("androidx.media3:media3-ui:1.9.0")
    implementation("io.github.webrtc-sdk:android:150.7871.10")
    implementation("io.livekit:livekit-android:2.32.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
}
