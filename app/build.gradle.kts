plugins {
    id("com.android.application")
}

android {
    namespace = "com.edgevolume.slider"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.edgevolume.slider"
        minSdk = 26          // TYPE_APPLICATION_OVERLAY requires API 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// No external libraries needed — the app uses only the Android framework.
