plugins {
    id("com.android.application")
}

android {
    namespace = "com.arring"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.arring"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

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
