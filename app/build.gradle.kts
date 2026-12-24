plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.ybmir2"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ybmir2"
        minSdk = 23
        targetSdk = 35
        versionCode = 4
        versionName = "0.0.4"
        ndk {
            abiFilters += setOf("arm64-v8a", "armeabi-v7a")
        }
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("../platform/android/AndroidManifest.xml")
            java.srcDir("../platform/android/src/main/kotlin")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(files("libs/ybmir2.aar"))
}
