plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.bestphoto.cleaner"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bestphoto.cleaner"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "1.8.9"
        vectorDrawables {
            useSupportLibrary = true
        }
        // 경량화: 64비트 ARM(arm64-v8a) 네이티브 라이브러리만 포함해 APK 크기를 줄인다
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // 🪶 v1.8.6 경량화 — R8 코드 축소·난독화 + 미사용 리소스 제거
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 덮어쓰기 업데이트 호환: v1.8.5(debug 빌드)와 같은 debug keystore 로 서명한다
            // (빌드 시 -Duser.home=/workspace → /workspace/.android/debug.keystore, CN=Android Debug, SHA-256 c5cb25c8…76f8d4)
            signingConfig = signingConfigs.getByName("debug")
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
        // 🏷 v1.8.8 — 화면 상단 버전 배지가 BuildConfig.VERSION_NAME(빌드 설정의 versionName)을 그대로 읽는다 (하드코딩 금지)
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // 네트워크 권한 0개(완전 오프라인) — Coil 이 따라온 okhttp 의 공개 접미사 목록(41KB)은 쓰이지 않는다
            excludes += "okhttp3/internal/publicsuffix/*"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)

    implementation(libs.coil.compose)
    implementation(libs.mlkit.face.detection)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.exifinterface)
}
