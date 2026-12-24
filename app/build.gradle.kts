import java.util.Properties

plugins {
    id("com.android.application")
}

val keystoreFile = rootProject.file("keystore.properties")

android {
    namespace = "com.arring"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.arring"
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    if (keystoreFile.exists()) {
        val keystore = Properties().apply { keystoreFile.inputStream().use { load(it) } }
        signingConfigs.create("release") {
            storeFile = file(keystore.getProperty("storeFile"))
            storePassword = keystore.getProperty("password")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("password")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    sourceSets.getByName("main").assets.directories.add("../licenses")

    androidResources {
        noCompress += "task"
    }
}

dependencies {
    implementation("androidx.activity:activity:1.13.1")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("com.google.mediapipe:tasks-vision:1.5.0")
}
