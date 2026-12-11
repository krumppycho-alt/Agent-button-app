plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.krumppy.agentbutton"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.krumppy.agentbutton"
        minSdk = 26
        targetSdk = 34
        // 클라우드 빌드 번호로 버전을 올려서, 앱 안 업데이트가 새 버전을 알아보게 한다
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0
        versionCode = 100 + run
        versionName = "0.5.$run"
    }

    // 모든 빌드를 같은 키로 서명해야 덮어 설치(업데이트)가 된다
    signingConfigs {
        create("shared") {
            storeFile = file("agentbutton.keystore")
            storePassword = "agentbutton"
            keyAlias = "agentbutton"
            keyPassword = "agentbutton"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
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
