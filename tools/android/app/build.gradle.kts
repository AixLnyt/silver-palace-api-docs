plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.sp.gachaexport"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.sp.gachaexport"
        minSdk = 24
        targetSdk = 34
        // 每次建置遞增，才能直接覆蓋安裝
        val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionCode = run
        versionName = "0.1.$run"
    }

    // 固定除錯簽章，讓每次建置的 APK 都能直接覆蓋安裝（此金鑰為公開，僅用於除錯版）
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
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
