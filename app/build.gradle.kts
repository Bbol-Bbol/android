import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// 카카오 네이티브 앱 키는 git에 올리지 않고 각자 local.properties에 넣음 (README "실행하기" 참고)
val kakaoNativeAppKey: String = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}.getProperty("KAKAO_NATIVE_APP_KEY", "")

android {
    namespace = "com.bbolbbol.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // 카카오 디벨로퍼스에 등록할 패키지명
        applicationId = "com.bbolbbol.app"
        minSdk = 26
        // 37로 올리면 Android 17에서 내 PC 서버(10.0.2.2, 192.168.x.x) 접속이 막힘.
        // 올리려면 ACCESS_LOCAL_NETWORK 권한을 선언하고 실행 중에 허용받아야 함
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoNativeAppKey\"")
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kakao.map)
    implementation(libs.play.services.location)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
