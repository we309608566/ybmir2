plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val releaseKeystore = rootProject.file("mir2-release.jks")
val releaseStorePassword = providers.environmentVariable("MIR2_RELEASE_STORE_PASSWORD").orNull
val releaseKeyPassword = providers.environmentVariable("MIR2_RELEASE_KEY_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("MIR2_RELEASE_KEY_ALIAS").orNull ?: "mir2-release"
val hasReleaseSigning = releaseKeystore.isFile && releaseStorePassword != null && releaseKeyPassword != null

android {
    namespace = "com.mir2"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.mir2"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.0.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
}
